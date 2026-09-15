package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrProperty
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.util.parentClassOrNull
import org.jetbrains.kotlin.name.CallableId

/** The `:core` runtime declarations generated code calls, once every one of them resolved unambiguously. */
internal class ResolvedUiComponentBridge(
    val enter: IrSimpleFunctionSymbol,
    val leave: IrSimpleFunctionSymbol,
    val componentPropsClass: IrClassSymbol,
    val componentPropsKeyGetter: IrSimpleFunctionSymbol,
)

/**
 * Resolves the runtime bridge by exact shape (a `UiScope` extension receiver, no other receivers, a fixed regular
 * parameter count), so an added overload in `:core` can never make the transform silently pick nothing.
 */
internal class UiComponentBridge(
    pluginContext: IrPluginContext,
) {
    private val enterCandidates: List<IrSimpleFunctionSymbol> =
        pluginContext
            .referenceFunctions(CallableId(DSL_PACKAGE, ENTER_NAME))
            .filter { it.hasBridgeShape(regularParameterCount = ENTER_REGULAR_PARAMETERS) }
    private val leaveCandidates: List<IrSimpleFunctionSymbol> =
        pluginContext
            .referenceFunctions(CallableId(DSL_PACKAGE, LEAVE_NAME))
            .filter { it.hasBridgeShape(regularParameterCount = 0) }
    private val componentPropsClass: IrClassSymbol? = pluginContext.referenceClass(COMPONENT_PROPS_CLASS_ID)
    private val componentPropsKeyGetter: IrSimpleFunctionSymbol? =
        pluginContext
            .referenceProperties(CallableId(COMPONENT_PROPS_CLASS_ID, KEY_PROPERTY_NAME))
            .map { it.owner }
            .singleOrNull { isDeclaredOnComponentProps(it) }
            ?.getter
            ?.symbol

    val resolved: ResolvedUiComponentBridge? = resolve()

    fun describeUnresolved(): String =
        "enterComponent candidates: ${enterCandidates.size}, leaveComponent candidates: ${leaveCandidates.size}, " +
            "ComponentProps.key resolved: ${componentPropsKeyGetter != null}"

    private fun isDeclaredOnComponentProps(property: IrProperty): Boolean =
        property.parentClassOrNull?.symbol == componentPropsClass

    private fun resolve(): ResolvedUiComponentBridge? {
        val enter = enterCandidates.singleOrNull()
        val leave = leaveCandidates.singleOrNull()
        val propsClass = componentPropsClass
        val keyGetter = componentPropsKeyGetter
        return when {
            enter == null || leave == null -> null
            propsClass == null || keyGetter == null -> null
            else -> ResolvedUiComponentBridge(enter, leave, propsClass, keyGetter)
        }
    }
}

private fun IrSimpleFunctionSymbol.hasBridgeShape(regularParameterCount: Int): Boolean {
    val parameters = owner.parameters
    val receiver = parameters.singleOrNull { it.kind == IrParameterKind.ExtensionReceiver }
    val receiverIsUiScope = receiver?.type?.classFqName == UI_SCOPE_FQ_NAME
    val onlyExtensionReceiver =
        parameters.none { it.kind == IrParameterKind.DispatchReceiver || it.kind == IrParameterKind.Context }
    return receiverIsUiScope &&
        onlyExtensionReceiver &&
        parameters.count { it.kind == IrParameterKind.Regular } == regularParameterCount
}
