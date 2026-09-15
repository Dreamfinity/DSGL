package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.cli.common.messages.CompilerMessageLocation
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSourceLocation
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.util.fileOrNull

/**
 * Compile errors for `@UiComponent` misuse. Reporting an error through the CLI [MessageCollector] fails the
 * compilation on its own, so nothing annotated is ever silently skipped.
 */
internal class UiComponentDiagnostics(
    private val messageCollector: MessageCollector,
) {
    private var bridgeErrorReported = false

    fun noReceiver(function: IrSimpleFunction) {
        error(
            function,
            "[dsgl] @UiComponent function '${function.name}' must be an extension function of $UI_SCOPE_FQ_NAME; " +
                "there is no UiScope receiver to open a component frame on.",
        )
    }

    fun noBody(function: IrSimpleFunction) {
        error(
            function,
            "[dsgl] @UiComponent function '${function.name}' has no body; abstract, expect and external functions " +
                "cannot be wrapped in a component frame.",
        )
    }

    fun tailrec(function: IrSimpleFunction) {
        error(
            function,
            "[dsgl] @UiComponent function '${function.name}' is tailrec; the component frame would take the " +
                "recursive call out of tail position. Components must not be tailrec.",
        )
    }

    fun suspend(function: IrSimpleFunction) {
        error(
            function,
            "[dsgl] @UiComponent function '${function.name}' is suspend; a component frame cannot outlive the " +
                "synchronous render it was opened in. Components must not be suspend.",
        )
    }

    fun anonymous(function: IrSimpleFunction) {
        error(function, "[dsgl] @UiComponent requires a named function; anonymous functions have no component name.")
    }

    fun unsupportedBody(function: IrSimpleFunction) {
        error(
            function,
            "[dsgl] @UiComponent function '${function.name}' has an unsupported body kind " +
                "(${function.body?.let { it::class.simpleName }}).",
        )
    }

    // The bridge is a module-wide condition, so it is reported once, at the first annotated function.
    fun bridgeUnresolved(function: IrSimpleFunction, bridge: UiComponentBridge) {
        if (bridgeErrorReported) return
        bridgeErrorReported = true
        error(
            function,
            "[dsgl] @UiComponent is used in this module but the DSGL runtime bridge could not be resolved " +
                "(${bridge.describeUnresolved()}). Put org.dreamfinity:dsgl-core with a matching version on the " +
                "compile classpath.",
        )
    }

    private fun error(declaration: IrDeclaration, message: String) {
        messageCollector.report(CompilerMessageSeverity.ERROR, message, locationOf(declaration))
    }

    private fun locationOf(declaration: IrDeclaration): CompilerMessageSourceLocation? {
        val entry = declaration.fileOrNull?.fileEntry ?: return null
        val offset = declaration.startOffset
        return if (offset < 0) {
            CompilerMessageLocation.create(entry.name)
        } else {
            // IrFileEntry line/column numbers are 0-based; compiler messages are 1-based.
            CompilerMessageLocation.create(
                entry.name,
                entry.getLineNumber(offset) + 1,
                entry.getColumnNumber(offset) + 1,
                null,
            )
        }
    }
}
