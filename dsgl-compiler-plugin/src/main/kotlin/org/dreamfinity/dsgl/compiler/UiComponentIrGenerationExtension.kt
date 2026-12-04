package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.builders.irNull
import org.jetbrains.kotlin.ir.builders.irString
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrExpressionBody
import org.jetbrains.kotlin.ir.expressions.impl.IrBlockImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrTryImpl
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isNullable
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.isSubtypeOfClass
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

/**
 * Rewrites the body of every `@UiComponent`-annotated `fun UiScope.…()` extension to run inside a component frame —
 * `enterComponent(name, propsKey); try { <body> } finally { leaveComponent() }` — so the function registers a
 * define-site component in the DSGL devtools tree. Block bodies and expression bodies of any return type are wrapped;
 * misuse (no `UiScope` receiver, no body, anonymous function) is a compile error. IR-only: it changes no signatures.
 */
class UiComponentIrGenerationExtension(
    private val messageCollector: MessageCollector,
) : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        val transformer =
            UiComponentIrTransformer(
                pluginContext = pluginContext,
                bridge = UiComponentBridge(pluginContext),
                diagnostics = UiComponentDiagnostics(messageCollector),
            )
        moduleFragment.transformChildrenVoid(transformer)
    }
}

private class UiComponentIrTransformer(
    private val pluginContext: IrPluginContext,
    private val bridge: UiComponentBridge,
    private val diagnostics: UiComponentDiagnostics,
) : IrElementTransformerVoid() {
    override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement {
        // Fake overrides and class-delegated members of member-extension components carry the annotation but are
        // synthesized (no body / a forwarding body); only the real declaration is wrapped. Wrapping happens before the
        // recursion so local component functions inside the body are visited.
        if (declaration.hasAnnotation(UI_COMPONENT_FQ_NAME) && !declaration.isSynthesizedOverride()) {
            val receiver = eligibleReceiverOf(declaration)
            val resolvedBridge = bridge.resolved
            if (receiver != null && resolvedBridge != null) {
                wrapBody(declaration, receiver, resolvedBridge)
            }
        }
        return super.visitSimpleFunction(declaration)
    }

    // Reports every misuse as a compile error; returns the UiScope receiver only when the body can be wrapped.
    private fun eligibleReceiverOf(function: IrSimpleFunction): IrValueParameter? {
        val receiver = function.parameters.firstOrNull { it.kind == IrParameterKind.ExtensionReceiver }
        return when {
            function.name.isSpecial -> {
                diagnostics.anonymous(function)
                null
            }

            receiver == null || receiver.type.classFqName != UI_SCOPE_FQ_NAME -> {
                diagnostics.noReceiver(function)
                null
            }

            function.body == null -> {
                diagnostics.noBody(function)
                null
            }

            function.isTailrec -> {
                diagnostics.tailrec(function)
                null
            }

            function.isSuspend -> {
                diagnostics.suspend(function)
                null
            }

            bridge.resolved == null -> {
                diagnostics.bridgeUnresolved(function, bridge)
                null
            }

            else -> receiver
        }
    }

    private fun wrapBody(function: IrSimpleFunction, receiver: IrValueParameter, resolved: ResolvedUiComponentBridge) {
        val builder = DeclarationIrBuilder(pluginContext, function.symbol, function.startOffset, function.endOffset)
        val propsKey = propsKeyExpressionOf(builder, function, resolved)
        val enterCall = enterCall(builder, function, receiver, resolved, propsKey)
        val leaveCall = leaveCall(builder, receiver, resolved)
        when (val body = function.body) {
            is IrBlockBody -> wrapBlockBody(body, function, enterCall, leaveCall)
            is IrExpressionBody -> wrapExpressionBody(body, function, enterCall, leaveCall)
            else -> diagnostics.unsupportedBody(function)
        }
    }

    // Statement position: the wrapper block/try are typed Unit for every return type — an `IrReturn` inside the try
    // is a jump that still runs the finally, and the block's own value is discarded.
    private fun wrapBlockBody(
        body: IrBlockBody,
        function: IrSimpleFunction,
        enterCall: IrExpression,
        leaveCall: IrExpression,
    ) {
        val unitType = pluginContext.irBuiltIns.unitType
        val originalStatements = body.statements.toList()
        val guardedBody =
            IrTryImpl(
                function.startOffset,
                function.endOffset,
                unitType,
                IrBlockImpl(function.startOffset, function.endOffset, unitType, null, originalStatements),
                emptyList(),
                leaveCall,
            )
        body.statements.clear()
        body.statements += enterCall
        body.statements += guardedBody
    }

    // Value position: the try *is* the function's value, so it and the enclosing block carry the return type.
    private fun wrapExpressionBody(
        body: IrExpressionBody,
        function: IrSimpleFunction,
        enterCall: IrExpression,
        leaveCall: IrExpression,
    ) {
        val type = function.returnType
        val guardedValue =
            IrTryImpl(function.startOffset, function.endOffset, type, body.expression, emptyList(), leaveCall)
        body.expression =
            IrBlockImpl(function.startOffset, function.endOffset, type, null, listOf(enterCall, guardedValue))
    }

    private fun enterCall(
        builder: DeclarationIrBuilder,
        function: IrSimpleFunction,
        receiver: IrValueParameter,
        resolved: ResolvedUiComponentBridge,
        propsKey: IrExpression?,
    ): IrExpression =
        builder.irCall(resolved.enter).apply {
            arguments[0] = builder.irGet(receiver)
            arguments[1] = builder.irString(function.name.asString())
            arguments[2] = propsKey ?: builder.irNull()
        }

    private fun leaveCall(
        builder: DeclarationIrBuilder,
        receiver: IrValueParameter,
        resolved: ResolvedUiComponentBridge,
    ): IrExpression = builder.irCall(resolved.leave).apply { arguments[0] = builder.irGet(receiver) }

    // A constructed props object carries the sibling key React-style: the first non-nullable `ComponentProps`
    // parameter's `key` is passed to the runtime (configuration lambdas build their props inside the body, too late).
    private fun propsKeyExpressionOf(
        builder: DeclarationIrBuilder,
        function: IrSimpleFunction,
        resolved: ResolvedUiComponentBridge,
    ): IrExpression? {
        val propsParameter =
            function.parameters.firstOrNull { parameter ->
                parameter.kind == IrParameterKind.Regular &&
                    !parameter.type.isNullable() &&
                    parameter.type.isSubtypeOfClass(resolved.componentPropsClass)
            } ?: return null
        return builder.irCall(resolved.componentPropsKeyGetter).apply { arguments[0] = builder.irGet(propsParameter) }
    }
}

private fun IrSimpleFunction.isSynthesizedOverride(): Boolean =
    isFakeOverride || origin == IrDeclarationOrigin.DELEGATED_MEMBER
