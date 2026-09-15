package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.MessageCollectorAccess
import org.jetbrains.kotlin.config.messageCollector

/**
 * Entry point discovered by the Kotlin compiler via
 * `META-INF/services/org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar`. Registers the IR
 * transform that wraps `@UiComponent` functions in a component frame. K2-only (IR backend).
 *
 * Opts in to [MessageCollectorAccess]: the registrar is the one place a plugin can obtain the CLI message
 * collector its IR extension reports `@UiComponent` misuse through (`IrPluginContext.messageCollector` is
 * deprecated).
 */
@OptIn(ExperimentalCompilerApi::class, MessageCollectorAccess::class)
class UiComponentCompilerRegistrar : CompilerPluginRegistrar() {
    override val pluginId: String = "org.dreamfinity.dsgl.ui-component"

    override val supportsK2: Boolean = true

    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        IrGenerationExtension.registerExtension(UiComponentIrGenerationExtension(configuration.messageCollector))
    }
}
