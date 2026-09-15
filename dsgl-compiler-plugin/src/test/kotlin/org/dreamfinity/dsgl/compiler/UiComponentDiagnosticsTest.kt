package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.cli.common.ExitCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UiComponentDiagnosticsTest {
    @Test
    fun `a component without a UiScope receiver fails at its declaration`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent fun broken() { }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "must be an extension function of org.dreamfinity.dsgl.core.dsl.UiScope")
            assertTrue(
                result.errorLocations
                    .first()
                    .startsWith("Snippet.kt:3:"),
                "Got ${result.errorLocations}",
            )
        }
    }

    @Test
    fun `a component with another receiver type fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent fun String.wrong() { }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "must be an extension function of org.dreamfinity.dsgl.core.dsl.UiScope")
        }
    }

    @Test
    fun `a component without a body fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    abstract class Base {
                        @UiComponent abstract fun UiScope.abstractComponent()
                    }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "has no body")
        }
    }

    @Test
    fun `an anonymous component fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    val anonymous = @UiComponent fun UiScope.() { }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "requires a named function")
        }
    }

    @Test
    fun `a tailrec component fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent tailrec fun UiScope.countdown(n: Int) {
                        if (n > 0) countdown(n - 1)
                    }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "must not be tailrec")
        }
    }

    @Test
    fun `a suspend component fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent suspend fun UiScope.later() { }
                    """,
                ),
            ),
        ) { result ->
            assertFailedWith(result, "must not be suspend")
        }
    }

    @Test
    fun `a missing bridge with annotated components fails once per module`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent fun UiScope.first() { }
                    @UiComponent fun UiScope.second() { }
                    """,
                ),
            ),
            stubs = Stubs.WITHOUT_BRIDGE,
        ) { result ->
            assertFailedWith(result, "runtime bridge could not be resolved")
            assertTrue(
                result.errors
                    .single()
                    .contains("enterComponent candidates: 0"),
                "Got ${result.errors}",
            )
        }
    }

    @Test
    fun `an ambiguous bridge with annotated components fails`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent fun UiScope.comp() { }
                    """,
                ),
            ),
            stubs = Stubs.AMBIGUOUS_BRIDGE,
        ) { result ->
            assertFailedWith(result, "enterComponent candidates: 2")
        }
    }

    @Test
    fun `a missing bridge without annotated components compiles`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    fun UiScope.plain() { }
                    """,
                ),
            ),
            stubs = Stubs.WITHOUT_BRIDGE,
        ) { result ->
            assertEquals(ExitCode.OK, result.exitCode, "Got ${result.messages}")
        }
    }

    private fun assertFailedWith(result: CompileResult, messageFragment: String) {
        assertEquals(ExitCode.COMPILATION_ERROR, result.exitCode, "Expected a compilation error; got ${result.messages}")
        assertTrue(
            result.errors.any { it.contains(messageFragment) },
            "Expected an error containing '$messageFragment'; got ${result.errors}",
        )
    }
}
