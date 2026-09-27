package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.hooks.ref.Ref
import org.dreamfinity.dsgl.core.hooks.ref.RefObject
import kotlin.ExperimentalStdlibApi
import kotlin.reflect.typeOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class ComponentHookRuntimeTests {
    @Test
    fun `root hook path is stable and reinitialized after disappearance`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            assertTrue(count.created)
            assertEquals("count", count.path.toString())
            count.entry.value = 7
        }

        render(runtime, owner) {
            val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            assertFalse(count.created)
            assertEquals(7, count.entry.value)
        }

        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.State, "other") { 1 }
        }

        render(runtime, owner) {
            val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            assertTrue(count.created)
            assertEquals(0, count.entry.value)
        }
    }

    @Test
    fun `library frames are positional without a key, keyed with one, and carry the framework flag`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            withLibraryComponentInstance("plain") { }
            withLibraryComponentInstance("plain") { }
            withLibraryComponentInstance("dnd", key = "x", framework = true) { }
        }

        val components = runtime.inspectComponentTree().components
        val paths = components.map { it.path }
        assertTrue(paths.any { it.endsWith("plain[#0]") } && paths.any { it.endsWith("plain[#1]") }, "$paths")
        assertTrue(components.single { it.path.endsWith("dnd[key=x]") }.framework, "the flag is forwarded")
        assertFalse(components.single { it.path.endsWith("plain[#0]") }.framework)
    }

    @Test
    fun `a library frame whose block throws is closed, and the render ends cleanly`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            assertFailsWith<IllegalStateException> { withLibraryComponentInstance("boom") { error("boom") } }
            withLibraryComponentInstance("after") { }
        }

        val paths =
            runtime
                .inspectComponentTree()
                .components
                .map { it.path }
        val after = paths.single { it.endsWith("after[#0]") }
        assertFalse(after.contains("boom"), "the thrown frame was left before the next one opened: $paths")
    }

    @Test
    fun `component identity persists by key and resets on remount`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            withComponentInstance("counter", key = "alpha") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 10 }
                assertTrue(value.created)
                value.entry.value = 42
            }
        }

        render(runtime, owner) {
            withComponentInstance("counter", key = "alpha") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 10 }
                assertFalse(value.created)
                assertEquals(42, value.entry.value)
            }
        }

        render(runtime, owner) {
            withComponentInstance("counter", key = "beta") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 10 }
                assertTrue(value.created)
                assertEquals(10, value.entry.value)
            }
        }
    }

    @Test
    fun `component disappearance removes context and later reappearance starts fresh`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            withComponentInstance("panel") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 1 }
                value.entry.value = 9
            }
        }

        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.State, "sentinel") { 0 }
        }

        render(runtime, owner) {
            withComponentInstance("panel") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 1 }
                assertTrue(value.created)
                assertEquals(1, value.entry.value)
            }
        }
    }

    @Test
    fun `component tree lists siblings in current render order, not creation order`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            listOf("a", "b", "c").forEach { id -> withComponentInstance("row", key = id) { } }
        }
        assertEquals(
            listOf("root", "row[key=a]", "row[key=b]", "row[key=c]"),
            runtime
                .inspectComponentTree()
                .components
                .map { it.path },
        )

        // Same three components, reordered. Their contexts are reused, so a map keyed by identity still holds them in
        // creation order - the snapshot must not.
        render(runtime, owner) {
            listOf("c", "a", "b").forEach { id -> withComponentInstance("row", key = id) { } }
        }
        assertEquals(
            listOf("root", "row[key=c]", "row[key=a]", "row[key=b]"),
            runtime
                .inspectComponentTree()
                .components
                .map { it.path },
            "Components tab must follow the render, not the order the contexts were first created",
        )
    }

    @Test
    fun `component tree drops a sibling that stopped rendering and places a new one in render order`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            listOf("a", "b").forEach { id -> withComponentInstance("row", key = id) { } }
        }

        render(runtime, owner) {
            listOf("z", "a").forEach { id -> withComponentInstance("row", key = id) { } }
        }
        // A render's cleanup lands when it is committed, as the host does right after rendering.
        runtime.commitPostRenderEffects()
        assertEquals(
            listOf("root", "row[key=z]", "row[key=a]"),
            runtime
                .inspectComponentTree()
                .components
                .map { it.path },
            "A component that stopped rendering must disappear, and a new one must sort by where it rendered",
        )
    }

    @Test
    fun `custom hook delegated scope contributes named nested path`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            withCustomHookScope("counter") {
                val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
                val step = resolveNamedEntry(HookEntryKind.State, "step") { 1 }
                assertEquals("counter.count", count.path.toString())
                assertEquals("counter.step", step.path.toString())
            }
        }
    }

    @Test
    fun `duplicate hook path in same scope fails loudly`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            val error =
                assertFailsWith<HookUsageException> {
                    resolveNamedEntry(HookEntryKind.State, "count") { 0 }
                }
            assertTrue(error.message?.contains("Duplicate hook path") == true)
        }
    }

    @Test
    fun `inferred fallback does not silence duplicate hook path inside one component body`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            val error =
                assertFailsWith<HookUsageException> {
                    resolveDuplicateHookPathProbe()
                }
            assertEquals(error.message?.contains("Duplicate hook path"), true)
        }
    }

    @Test
    fun `explicit component scope takes precedence over inferred fallback`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            withComponentInstance("explicitScope", key = "alpha") {
                val first = resolveStateHookFromHelper("count")
                assertTrue(first.created)
                first.entry.value = 5

                val error =
                    assertFailsWith<HookUsageException> {
                        resolveStateHookFromHelper("count")
                    }
                assertEquals(error.message?.contains("Duplicate hook path"), true)
            }
        }

        render(runtime, owner) {
            withComponentInstance("explicitScope", key = "alpha") {
                val value = resolveStateHookFromHelper("count")
                assertFalse(value.created)
                assertEquals(5, value.entry.value)
            }
        }
    }

    @Test
    fun `kind mismatch for same path fails loudly`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.Ref, "shared") { null }
        }

        render(runtime, owner) {
            val error =
                assertFailsWith<HookUsageException> {
                    resolveNamedEntry(HookEntryKind.State, "shared") { 0 }
                }
            assertTrue(error.message?.contains("Hook kind mismatch") == true)
        }
    }

    @Test
    fun `synthetic unnamed keys are stable within scope and collisions are guarded`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        lateinit var firstA: String
        lateinit var secondA: String
        lateinit var firstB: String
        lateinit var secondB: String

        render(runtime, owner) {
            withCustomHookScope("counter") {
                firstA = resolveUnnamedEntry(HookEntryKind.Custom, "useEffect") { Unit }.path.toString()
                secondA = resolveUnnamedEntry(HookEntryKind.Custom, "useEffect") { Unit }.path.toString()
            }
        }

        render(runtime, owner) {
            withCustomHookScope("counter") {
                firstB = resolveUnnamedEntry(HookEntryKind.Custom, "useEffect") { Unit }.path.toString()
                secondB = resolveUnnamedEntry(HookEntryKind.Custom, "useEffect") { Unit }.path.toString()
            }
        }

        assertEquals("counter.useEffect#0", firstA)
        assertEquals("counter.useEffect#1", secondA)
        assertEquals(firstA, firstB)
        assertEquals(secondA, secondB)

        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.State, "useEffect#0") { 0 }
            val error =
                assertFailsWith<HookUsageException> {
                    resolveUnnamedEntry(HookEntryKind.Custom, "useEffect") { Unit }
                }
            assertTrue(error.message?.contains("Synthetic hook key collision") == true)
        }
    }

    @Test
    fun `invalid custom hook scope nesting fails loudly`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        val outsideRender =
            assertFailsWith<HookUsageException> {
                runtime.enterCustomHookScope("counter")
            }
        assertTrue(outsideRender.message?.contains("outside active component render") == true)

        render(runtime, owner) {
            val noScope =
                assertFailsWith<HookUsageException> {
                    leaveCustomHookScope()
                }
            assertTrue(noScope.message?.contains("no active custom hook scope") == true)
        }
    }

    @OptIn(ExperimentalStdlibApi::class)
    @Test
    fun `same path state int then string fails with signature mismatch in normal runtime`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            val value =
                resolveNamedTypedEntry(
                    kind = HookEntryKind.State,
                    delegateName = "counter",
                    signature = HookSignatures.state(typeOf<Int>()),
                    expectedRawType = CounterHolder::class.java,
                ) {
                    CounterHolder(0)
                }
            value.value.count = 7
        }

        val error =
            assertFailsWith<HookUsageException> {
                render(runtime, owner) {
                    resolveNamedTypedEntry(
                        kind = HookEntryKind.State,
                        delegateName = "counter",
                        signature = HookSignatures.state(typeOf<String>()),
                        expectedRawType = CounterHolder::class.java,
                    ) {
                        CounterHolder(0)
                    }
                }
            }

        assertTrue(error.message?.contains("Hook signature mismatch") == true)
        assertTrue(error.message?.contains("counter") == true)
    }

    @OptIn(ExperimentalStdlibApi::class)
    @Test
    fun `same path ref A then ref B fails with signature mismatch in normal runtime`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            resolveNamedTypedEntry(
                kind = HookEntryKind.Ref,
                delegateName = "inputRef",
                signature = HookSignatures.ref(typeOf<AlphaRefTarget>()),
                expectedRawType = Ref::class.java,
            ) {
                RefObject<AlphaRefTarget>()
            }
        }

        val error =
            assertFailsWith<HookUsageException> {
                render(runtime, owner) {
                    resolveNamedTypedEntry(
                        kind = HookEntryKind.Ref,
                        delegateName = "inputRef",
                        signature = HookSignatures.ref(typeOf<BetaRefTarget>()),
                        expectedRawType = Ref::class.java,
                    ) {
                        RefObject<BetaRefTarget>()
                    }
                }
            }

        assertTrue(error.message?.contains("Hook signature mismatch") == true)
        assertTrue(error.message?.contains("inputRef") == true)
        assertTrue(error.message?.contains("AlphaRefTarget") == true)
        assertTrue(error.message?.contains("BetaRefTarget") == true)
    }

    @OptIn(ExperimentalStdlibApi::class)
    @Test
    fun `conditional same name incompatible branch reuse fails loudly in normal runtime`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        var useStringBranch = false

        render(runtime, owner) {
            if (useStringBranch) {
                resolveNamedTypedEntry(
                    kind = HookEntryKind.State,
                    delegateName = "branchValue",
                    signature = HookSignatures.state(typeOf<String>()),
                    expectedRawType = BranchHolder::class.java,
                ) {
                    BranchHolder("s")
                }
            } else {
                resolveNamedTypedEntry(
                    kind = HookEntryKind.State,
                    delegateName = "branchValue",
                    signature = HookSignatures.state(typeOf<Int>()),
                    expectedRawType = BranchHolder::class.java,
                ) {
                    BranchHolder(1)
                }
            }
        }

        useStringBranch = true
        val error =
            assertFailsWith<HookUsageException> {
                render(runtime, owner) {
                    if (useStringBranch) {
                        resolveNamedTypedEntry(
                            kind = HookEntryKind.State,
                            delegateName = "branchValue",
                            signature = HookSignatures.state(typeOf<String>()),
                            expectedRawType = BranchHolder::class.java,
                        ) {
                            BranchHolder("s")
                        }
                    } else {
                        resolveNamedTypedEntry(
                            kind = HookEntryKind.State,
                            delegateName = "branchValue",
                            signature = HookSignatures.state(typeOf<Int>()),
                            expectedRawType = BranchHolder::class.java,
                        ) {
                            BranchHolder(1)
                        }
                    }
                }
            }

        assertTrue(error.message?.contains("Hook signature mismatch") == true)
        assertTrue(error.message?.contains("branchValue") == true)
    }

    @OptIn(ExperimentalStdlibApi::class)
    @Test
    fun `hot reload mismatch remounts component state instead of crashing`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()

        render(runtime, owner) {
            val value =
                resolveNamedTypedEntry(
                    kind = HookEntryKind.State,
                    delegateName = "counter",
                    signature = HookSignatures.state(typeOf<Int>()),
                    expectedRawType = CounterHolder::class.java,
                ) {
                    CounterHolder(0)
                }
            value.value.count = 42
        }

        val attempts =
            renderWithHotReloadRecovery(runtime, owner) {
                val value =
                    resolveNamedTypedEntry(
                        kind = HookEntryKind.State,
                        delegateName = "counter",
                        signature = HookSignatures.state(typeOf<String>()),
                        expectedRawType = StringHolder::class.java,
                    ) {
                        StringHolder("fresh")
                    }
                assertTrue(value.created)
                assertEquals("fresh", value.value.value)
            }

        assertEquals(2, attempts)
    }

    @Test
    fun `state does not leak across different owners`() {
        val runtime = ComponentHookRuntime()
        val firstOwner = Any()
        val secondOwner = Any()

        render(runtime, firstOwner) {
            val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            count.entry.value = 5
        }

        render(runtime, secondOwner) {
            val count = resolveNamedEntry(HookEntryKind.State, "count") { 0 }
            assertTrue(count.created)
            assertEquals(0, count.entry.value)
        }
    }

    private inline fun render(
        runtime: ComponentHookRuntime,
        owner: Any,
        mode: HookRenderSessionMode = HookRenderSessionMode.Normal,
        block: ComponentHookRuntime.() -> Unit,
    ) {
        runtime.beginRender(owner, mode)
        try {
            runtime.block()
        } finally {
            runtime.endRender()
        }
    }

    private inline fun renderWithHotReloadRecovery(
        runtime: ComponentHookRuntime,
        owner: Any,
        maxAttempts: Int = 8,
        block: ComponentHookRuntime.() -> Unit,
    ): Int {
        var attempt = 0
        var lastWarning: HookHotReloadRemountException? = null
        while (attempt < maxAttempts) {
            attempt += 1
            try {
                render(runtime, owner, HookRenderSessionMode.HotReload, block)
                return attempt
            } catch (warning: HookHotReloadRemountException) {
                lastWarning = warning
                assertTrue(warning.message?.contains("Hot-reload remount/reset") == true)
            }
        }
        fail("Expected hot-reload remount recovery to succeed, but exceeded attempts. last=${lastWarning?.message}")
    }

    private data class CounterHolder(
        var count: Int,
    )

    private data class StringHolder(
        var value: String,
    )

    private data class BranchHolder(
        var value: Any,
    )

    private class AlphaRefTarget

    private class BetaRefTarget

    private fun ComponentHookRuntime.resolveDuplicateHookPathProbe() {
        resolveNamedEntry(HookEntryKind.State, "count") { 0 }
        resolveNamedEntry(HookEntryKind.State, "count") { 0 }
    }

    private fun ComponentHookRuntime.resolveStateHookFromHelper(name: String): ResolvedHookEntry =
        resolveNamedEntry(HookEntryKind.State, name) {
            0
        }
}
