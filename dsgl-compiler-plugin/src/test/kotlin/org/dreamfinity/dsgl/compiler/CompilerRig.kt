package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.common.messages.MessageCollectorImpl
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.jetbrains.kotlin.config.Services
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.net.URLClassLoader
import java.nio.file.Files

internal class SourceFile(
    val name: String,
    val content: String,
)

/** One in-process compilation: its exit code, every compiler message, and a loader over the produced classes. */
internal class CompileResult(
    val exitCode: ExitCode,
    val messages: List<MessageCollectorImpl.Message>,
    private val outputDir: File,
) {
    private val classLoader: URLClassLoader by lazy {
        URLClassLoader(arrayOf(outputDir.toURI().toURL()), CompileResult::class.java.classLoader)
    }

    val errors: List<String>
        get() = messages.filter { it.severity.isError }.map { it.message }

    /** `<file>:<line>:<column>` per error, in report order. */
    val errorLocations: List<String>
        get() =
            messages
                .filter { it.severity.isError }
                .mapNotNull { message -> message.location?.let { "${File(it.path).name}:${it.line}:${it.column}" } }

    fun loadClass(name: String): Class<*> = classLoader.loadClass(name)

    /** A fresh stub `UiScope` from the compiled snippet, whose `trace` records every bridge call. */
    fun newScope(): Any = loadClass(SCOPE_CLASS).getDeclaredConstructor().newInstance()

    fun traceOf(scope: Any): List<String> =
        (
            scope.javaClass
                .getMethod("getTrace")
                .invoke(scope) as List<*>
        ).map { it.toString() }

    /** Invokes a top-level function of `Snippet.kt`, unwrapping reflection's exception wrapper. */
    fun invokeTopLevel(functionName: String, vararg arguments: Any?): Any? {
        val method = loadClass("SnippetKt").methods.first { it.name == functionName }
        return try {
            method.invoke(null, *arguments)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    fun cleanup() {
        classLoader.close()
        outputDir.deleteRecursively()
    }

    private companion object {
        const val SCOPE_CLASS = "org.dreamfinity.dsgl.core.dsl.UiScope"
    }
}

/**
 * Drives `K2JVMCompiler` in-process with this plugin on its plugin classpath. Snippets compile against a stub
 * `org.dreamfinity.dsgl.core.dsl` package (see [Stubs]) rather than `:core`, so the transform is tested in isolation
 * and bridge-resolution failures can be expressed; the `:core` tests cover the real bridge.
 */
internal object CompilerRig {
    fun <T> compiled(sources: List<SourceFile>, stubs: String = Stubs.DEFAULT, use: (CompileResult) -> T): T {
        val result = compile(sources, stubs)
        return try {
            use(result)
        } finally {
            result.cleanup()
        }
    }

    fun compile(sources: List<SourceFile>, stubs: String = Stubs.DEFAULT): CompileResult {
        // Resolve the classpath pieces before creating anything on disk, so a resolution failure leaks nothing.
        val stdlib = stdlibJar()
        val plugin = pluginClasspath()
        val sourceDir = Files.createTempDirectory("dsgl-plugin-src").toFile()
        val outputDir = Files.createTempDirectory("dsgl-plugin-out").toFile()
        try {
            File(sourceDir, "Stubs.kt").writeText(stubs)
            sources.forEach { File(sourceDir, it.name).writeText(it.content) }

            val collector = MessageCollectorImpl()
            val compiler = K2JVMCompiler()
            val arguments =
                compiler.createArguments().apply {
                    freeArgs = listOf(sourceDir.absolutePath)
                    destination = outputDir.absolutePath
                    classpath = stdlib.absolutePath
                    noStdlib = true
                    noReflect = true
                    jvmTarget = "1.8"
                    moduleName = "snippet"
                    pluginClasspaths = plugin.map { it.absolutePath }.toTypedArray()
                    // Post-lowering IR validation (tree consistency, unbound symbols, offsets) as a hard error.
                    verifyIr = "error"
                }
            val exitCode = compiler.exec(collector, Services.EMPTY, arguments)
            return CompileResult(exitCode, collector.messages.toList(), outputDir)
        } catch (e: Throwable) {
            outputDir.deleteRecursively()
            throw e
        } finally {
            sourceDir.deleteRecursively()
        }
    }

    private fun stdlibJar(): File =
        File(
            Unit::class.java.protectionDomain.codeSource.location
                .toURI(),
        )

    // The CLI discovers registrars through META-INF/services on the plugin classpath, and Gradle keeps classes and
    // resources in separate directories, so both are passed.
    private fun pluginClasspath(): List<File> {
        val classesDir =
            File(
                UiComponentCompilerRegistrar::class.java.protectionDomain.codeSource.location
                    .toURI(),
            )
        val resourceRoots =
            CompilerRig::class.java.classLoader
                .getResources(SERVICE_FILE)
                .toList()
                .filter { it.protocol == "file" }
                .map {
                    File(it.toURI())
                        .parentFile.parentFile.parentFile
                }
        return (listOf(classesDir) + resourceRoots).distinct()
    }

    private const val SERVICE_FILE = "META-INF/services/org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar"
}

/** Stand-ins for the `:core` DSL declarations the plugin resolves by name — keep the shapes in sync with core. */
internal object Stubs {
    val DEFAULT: String =
        """
        package org.dreamfinity.dsgl.core.dsl

        @Target(AnnotationTarget.FUNCTION)
        @Retention(AnnotationRetention.BINARY)
        annotation class UiComponent

        open class ComponentProps(var key: Any? = null)

        class UiScope {
            val trace = ArrayList<String>()
        }

        fun UiScope.enterComponent(name: String, key: Any? = null) {
            trace += "enter:" + name + ":" + key
        }

        fun UiScope.leaveComponent() {
            trace += "leave"
        }
        """.trimIndent()

    val WITHOUT_BRIDGE: String =
        """
        package org.dreamfinity.dsgl.core.dsl

        @Target(AnnotationTarget.FUNCTION)
        @Retention(AnnotationRetention.BINARY)
        annotation class UiComponent

        open class ComponentProps(var key: Any? = null)

        class UiScope {
            val trace = ArrayList<String>()
        }
        """.trimIndent()

    val AMBIGUOUS_BRIDGE: String =
        DEFAULT +
            """

            fun UiScope.enterComponent(name: CharSequence, key: Any? = null) {
                trace += "ambiguous"
            }
            """.trimIndent()
}

/** A `Snippet.kt` in the default package that imports the stub DSL; its first body line is file line 3. */
internal fun snippet(body: String): SourceFile = SourceFile("Snippet.kt", "import org.dreamfinity.dsgl.core.dsl.*\n\n" + body.trimIndent())
