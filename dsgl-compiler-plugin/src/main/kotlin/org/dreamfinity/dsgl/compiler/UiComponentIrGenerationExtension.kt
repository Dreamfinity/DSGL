package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.builders.irCall
import org.jetbrains.kotlin.ir.builders.irGet
import org.jetbrains.kotlin.ir.builders.irNull
import org.jetbrains.kotlin.ir.builders.irString
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.IrBlockBody
import org.jetbrains.kotlin.ir.expressions.impl.IrBlockImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrTryImpl
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isUnit
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

/**
 * Rewrites the body of every `@UiComponent`-annotated `fun UiScope.…()` extension to run inside a component
 * frame — `enterComponent(name); try { <body> } finally { leaveComponent() }` — so the function registers a
 * define-site component in the DSGL devtools tree. IR-only: it changes no signatures, only the body.
 */
class UiComponentIrGenerationExtension : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        val transformer = UiComponentIrTransformer(pluginContext)
        if (transformer.isReady) {
            moduleFragment.transformChildrenVoid(transformer)
        }
    }
}

private class UiComponentIrTransformer(
    private val pluginContext: IrPluginContext,
) : IrElementTransformerVoid() {
    private val enterFn: IrSimpleFunctionSymbol? =
        pluginContext.referenceFunctions(CallableId(DSL_PACKAGE, ENTER_NAME)).singleOrNull()
    private val leaveFn: IrSimpleFunctionSymbol? =
        pluginContext.referenceFunctions(CallableId(DSL_PACKAGE, LEAVE_NAME)).singleOrNull()

    val isReady: Boolean get() = enterFn != null && leaveFn != null

    override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement {
        if (isEligible(declaration)) {
            wrapBody(declaration)
        }
        return super.visitSimpleFunction(declaration)
    }

    // Only Unit-returning block bodies are wrapped: forcing the wrapping block/try to Unit is only sound when
    // the function itself returns Unit, and DSL components always do. Non-Unit or expression-body functions are
    // skipped (a future slice adds a compile diagnostic instead of silently skipping).
    private fun isEligible(function: IrSimpleFunction): Boolean {
        if (!function.hasAnnotation(UI_COMPONENT_FQ_NAME)) return false
        val receiver = extensionReceiverOf(function) ?: return false
        if (receiver.type.classFqName != UI_SCOPE_FQ_NAME) return false
        if (!function.returnType.isUnit()) return false
        return function.body is IrBlockBody
    }

    private fun wrapBody(function: IrSimpleFunction) {
        val enter = enterFn ?: return
        val leave = leaveFn ?: return
        val body = function.body as? IrBlockBody ?: return
        val receiverParam = extensionReceiverOf(function) ?: return
        val keyParam = keyParamOf(function)
        val componentName = componentNameOf(function)
        val builder = DeclarationIrBuilder(pluginContext, function.symbol)
        val originalStatements = body.statements.toList()
        val unitType = pluginContext.irBuiltIns.unitType
        builder.apply {
            val enterCall =
                irCall(enter).apply {
                    arguments[0] = irGet(receiverParam)
                    arguments[1] = irString(componentName)
                    arguments[2] = if (keyParam != null) irGet(keyParam) else irNull()
                }
            val tryResult =
                IrBlockImpl(function.startOffset, function.endOffset, unitType, null, originalStatements)
            val leaveCall = irCall(leave).apply { arguments[0] = irGet(receiverParam) }
            val tryExpr =
                IrTryImpl(function.startOffset, function.endOffset, unitType, tryResult, emptyList(), leaveCall)
            body.statements.clear()
            body.statements.add(enterCall)
            body.statements.add(tryExpr)
        }
    }

    private fun extensionReceiverOf(function: IrSimpleFunction): IrValueParameter? =
        function.parameters.firstOrNull { it.kind == IrParameterKind.ExtensionReceiver }

    // A value parameter literally named `key` supplies the component's stable sibling identity (React-style),
    // matching the DSL's existing `key` idiom on nodes. Absent -> null -> positional identity.
    private fun keyParamOf(function: IrSimpleFunction): IrValueParameter? =
        function.parameters.firstOrNull { it.kind == IrParameterKind.Regular && it.name.asString() == KEY_PARAM_NAME }

    private fun componentNameOf(function: IrSimpleFunction): String = function.name.asString()
}

private val DSL_PACKAGE = FqName("org.dreamfinity.dsgl.core.dsl")
private val UI_SCOPE_FQ_NAME = FqName("org.dreamfinity.dsgl.core.dsl.UiScope")
private val UI_COMPONENT_FQ_NAME = FqName("org.dreamfinity.dsgl.core.dsl.UiComponent")
private val ENTER_NAME = Name.identifier("enterComponent")
private val LEAVE_NAME = Name.identifier("leaveComponent")
private const val KEY_PARAM_NAME = "key"
