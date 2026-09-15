package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.cli.common.ExitCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class UiComponentTransformTest {
    @Test
    fun `block body of a Unit component is wrapped in enter and leave`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    fun UiScope.comp() {
                        trace += "body"
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("comp", scope)
            assertEquals(listOf("enter:comp:null", "body", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `block body of a non-Unit component passes its value through`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    fun UiScope.answer(): Int {
                        trace += "body"
                        return 42
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            assertEquals(42, result.invokeTopLevel("answer", scope))
            assertEquals(listOf("enter:answer:null", "body", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `expression body component is wrapped and returns its value`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    fun UiScope.expr(): String = "v".also { trace += "body" }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            assertEquals("v", result.invokeTopLevel("expr", scope))
            assertEquals(listOf("enter:expr:null", "body", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `leave runs when the component body throws`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    fun UiScope.boom() {
                        trace += "body"
                        throw IllegalStateException("boom")
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            assertFailsWith<IllegalStateException> { result.invokeTopLevel("boom", scope) }
            assertEquals(listOf("enter:boom:null", "body", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `local component functions are transformed inside their enclosing component`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    fun UiScope.outer() {
                        @UiComponent
                        fun UiScope.inner() {
                            trace += "inner"
                        }
                        inner()
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("outer", scope)
            assertEquals(
                listOf("enter:outer:null", "enter:inner:null", "inner", "leave", "leave"),
                result.traceOf(scope),
            )
        }
    }

    @Test
    fun `unannotated functions are not touched`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    fun UiScope.plain() {
                        trace += "plain"
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("plain", scope)
            assertEquals(listOf("plain"), result.traceOf(scope))
        }
    }

    @Test
    fun `member extension components are transformed once and fake overrides are ignored`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    open class Host {
                        @UiComponent
                        fun UiScope.member() {
                            trace += "member"
                        }

                        fun run(scope: UiScope) {
                            scope.member()
                        }
                    }

                    class Sub : Host()
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            val sub =
                result
                    .loadClass("Sub")
                    .getDeclaredConstructor()
                    .newInstance()
            sub.javaClass
                .getMethod("run", scope.javaClass)
                .invoke(sub, scope)
            assertEquals(listOf("enter:member:null", "member", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `inline components are wrapped at their inlined call site`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    @UiComponent
                    inline fun UiScope.inl(block: () -> Unit) {
                        block()
                    }

                    fun UiScope.callInl() {
                        inl { trace += "b" }
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("callInl", scope)
            assertEquals(listOf("enter:inl:null", "b", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `class delegation does not wrap the delegated member a second time`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    interface Host {
                        @UiComponent
                        fun UiScope.member() {
                            trace += "member"
                        }
                    }

                    class Impl : Host

                    class Delegating(host: Host) : Host by host

                    fun UiScope.drive() {
                        with(Delegating(Impl())) { member() }
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("drive", scope)
            assertEquals(listOf("enter:member:null", "member", "leave"), result.traceOf(scope))
        }
    }

    @Test
    fun `a ComponentProps parameter supplies the key and nullable props are ignored`() {
        CompilerRig.compiled(
            listOf(
                snippet(
                    """
                    class CardProps(key: Any? = null) : ComponentProps(key)

                    @UiComponent
                    fun UiScope.card(props: CardProps) {
                        trace += "card"
                    }

                    @UiComponent
                    fun UiScope.maybe(props: CardProps?) {
                        trace += "maybe"
                    }

                    fun UiScope.drive() {
                        card(CardProps("k1"))
                        card(CardProps())
                        maybe(CardProps("k2"))
                    }
                    """,
                ),
            ),
        ) { result ->
            assertCompiled(result)
            val scope = result.newScope()
            result.invokeTopLevel("drive", scope)
            assertEquals(
                listOf(
                    "enter:card:k1",
                    "card",
                    "leave",
                    "enter:card:null",
                    "card",
                    "leave",
                    "enter:maybe:null",
                    "maybe",
                    "leave",
                ),
                result.traceOf(scope),
            )
        }
    }

    private fun assertCompiled(result: CompileResult) {
        assertEquals(ExitCode.OK, result.exitCode, "Compilation failed: ${result.messages.joinToString("\n")}")
    }
}
