package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A render the host discards - it threw, or a later step of the frame failed - must not drop the hook state it did not
 * reach, and must not keep what it created.
 *
 * When the render itself threw, the host keeps showing its previous tree, so the components on screen are the ones the
 * previous committed render produced. Their state has to survive with them: dropping what the failed pass never
 * reached would reset those components on the next good render, and leave their running effects writing into state
 * nothing reads any more. What the failed pass created belongs to no tree on screen, so it is dropped again.
 */
class DiscardedRenderHookStateTests {
    @BeforeTest
    fun reset() {
        pendingPageCount = null
        seenPageCount = -1
        pageEffectRuns = 0
        pageEffectCleanups = 0
    }

    @Test
    fun `a discarded render leaves the state of components it never reached`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner) {
            withComponentInstance("first") { resolveNamedEntry(HookEntryKind.State, "value") { 0 }.entry.value = 1 }
            withComponentInstance("second") { resolveNamedEntry(HookEntryKind.State, "value") { 0 }.entry.value = 2 }
        }

        discarded(runtime, owner) {
            withComponentInstance("first") { resolveNamedEntry(HookEntryKind.State, "value") { 0 } }
            throw RenderFailure()
        }

        committed(runtime, owner) {
            withComponentInstance("first") { resolveNamedEntry(HookEntryKind.State, "value") { 0 } }
            withComponentInstance("second") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 0 }
                assertFalse(value.created, "the component the failed pass never reached kept its state")
                assertEquals(2, value.entry.value)
            }
        }
    }

    @Test
    fun `a discarded render leaves the hooks a component had not reached yet`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner) {
            withComponentInstance("form") {
                resolveNamedEntry(HookEntryKind.State, "name") { "" }.entry.value = "Ada"
                resolveNamedEntry(HookEntryKind.State, "age") { 0 }.entry.value = 36
            }
        }

        discarded(runtime, owner) {
            withComponentInstance("form") {
                resolveNamedEntry(HookEntryKind.State, "name") { "" }
                throw RenderFailure()
            }
        }

        committed(runtime, owner) {
            withComponentInstance("form") {
                assertEquals("Ada", resolveNamedEntry(HookEntryKind.State, "name") { "" }.entry.value)
                val age = resolveNamedEntry(HookEntryKind.State, "age") { 0 }
                assertFalse(age.created, "the hook after the throw point kept its state")
                assertEquals(36, age.entry.value)
            }
        }
    }

    @Test
    fun `a discarded render leaves a running effect attached to the state it writes`() {
        // A timer an effect started keeps the state cell it captured. Were that cell dropped while the effect stays
        // committed - not re-run, never cleaned up - the timer would write into state nothing reads any more.
        val runtime = ComponentHookRuntime()
        val owner = Any()
        var runs = 0
        var cleanups = 0
        var capturedCell: Any? = null
        val clock: ComponentHookRuntime.() -> Unit = {
            withComponentInstance("clock") {
                val time = resolveNamedEntry(HookEntryKind.State, "time") { 0 }
                registerEffectOnDependencyChange(listOf(Unit)) { registerCleanup ->
                    runs += 1
                    capturedCell = time.entry
                    registerCleanup { cleanups += 1 }
                }
            }
        }
        committed(runtime, owner, block = clock)

        discarded(runtime, owner) { throw RenderFailure() }

        committed(runtime, owner) {
            clock()
            withComponentInstance("probe") { }
        }
        committed(runtime, owner) {
            withComponentInstance("clock") {
                assertSame(capturedCell, resolveNamedEntry(HookEntryKind.State, "time") { 0 }.entry)
                registerEffectOnDependencyChange(listOf(Unit)) { }
            }
        }
        assertEquals(1, runs, "the effect is still the one that ran first")
        assertEquals(0, cleanups)
    }

    @Test
    fun `a committed render that drops a component still evicts it and runs its effect cleanup`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        var cleanups = 0
        committed(runtime, owner) {
            withComponentInstance("clock") {
                resolveNamedEntry(HookEntryKind.State, "time") { 0 }.entry.value = 5
                registerEffectOnDependencyChange(listOf(Unit)) { registerCleanup -> registerCleanup { cleanups += 1 } }
            }
        }

        committed(runtime, owner) { resolveNamedEntry(HookEntryKind.State, "sentinel") { 0 } }
        assertEquals(1, cleanups, "the dropped component's effect was cleaned up on commit")

        committed(runtime, owner) {
            withComponentInstance("clock") {
                assertTrue(resolveNamedEntry(HookEntryKind.State, "time") { 0 }.created, "and it comes back fresh")
            }
        }
    }

    @Test
    fun `a render neither committed nor discarded still cleans up before the next render`() {
        // Hosts are expected to commit or discard; one that does neither still must not grow its hook state forever.
        val runtime = ComponentHookRuntime()
        val owner = Any()
        ended(runtime, owner) { withComponentInstance("panel") { resolveNamedEntry(HookEntryKind.State, "value") { 0 } } }
        ended(runtime, owner) { resolveNamedEntry(HookEntryKind.State, "sentinel") { 0 } }

        ended(runtime, owner) {
            withComponentInstance("panel") { assertTrue(resolveNamedEntry(HookEntryKind.State, "value") { 0 }.created) }
        }
    }

    @Test
    fun `a discarded render drops the components and hooks it created`() {
        // What a discarded pass created belongs to no tree on screen. Kept, a render that keeps failing while new
        // components keep appearing would pile them up until something finally commits.
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner) {
            withComponentInstance("kept") { resolveNamedEntry(HookEntryKind.State, "value") { 0 }.entry.value = 3 }
        }

        repeat(FAILING_FRAMES) { frame ->
            discarded(runtime, owner) {
                withComponentInstance("kept") {
                    resolveNamedEntry(HookEntryKind.State, "value") { 0 }
                    resolveNamedEntry(HookEntryKind.State, "extra$frame") { 0 }
                }
                withComponentInstance("row", key = frame) { resolveNamedEntry(HookEntryKind.State, "value") { 0 } }
                throw RenderFailure()
            }
        }

        val components = runtime.inspectComponentTree().components
        assertEquals(2, components.size, "only the root and the kept component, got ${components.map { it.label }}")
        assertEquals(
            listOf("value"),
            components
                .single { it.label == "kept" }
                .hooks
                .map { it.name },
        )
        committed(runtime, owner) {
            withComponentInstance("kept") {
                val value = resolveNamedEntry(HookEntryKind.State, "value") { 0 }
                assertFalse(value.created)
                assertEquals(3, value.entry.value)
            }
        }
    }

    @Test
    fun `the component tree keeps the committed order through a discarded render`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner) { listOf("a", "b", "c").forEach { id -> withComponentInstance("row", key = id) { } } }

        discarded(runtime, owner) {
            withComponentInstance("row", key = "a") { }
            throw RenderFailure()
        }

        assertEquals(
            listOf("root", "row[key=a]", "row[key=b]", "row[key=c]"),
            runtime
                .inspectComponentTree()
                .components
                .map { it.path },
            "the tree on screen is still the committed one",
        )
    }

    @Test
    fun `a hot-reload render the host discards still remounts a component whose hooks changed`() {
        // The hot-reload render failed before reaching the changed component, and the renders after it run in normal
        // mode. They must still remount on the stale hook rather than fail on it every frame.
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner) {
            withComponentInstance("changed") { resolveNamedEntry(HookEntryKind.State, "counter") { 0 } }
        }
        discarded(runtime, owner, HookRenderSessionMode.HotReload) { throw RenderFailure() }

        assertFailsWith<HookHotReloadRemountException> {
            ended(runtime, owner) {
                withComponentInstance("changed") { resolveNamedEntry(HookEntryKind.Memo, "counter") { "" } }
            }
        }
        runtime.discardPostRenderEffects()

        committed(runtime, owner) {
            withComponentInstance("changed") {
                assertTrue(resolveNamedEntry(HookEntryKind.Memo, "counter") { "" }.created, "remounted fresh")
            }
        }
    }

    @Test
    fun `once a render is committed, a hook mismatch is an error again`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        committed(runtime, owner, HookRenderSessionMode.HotReload) {
            withComponentInstance("changed") { resolveNamedEntry(HookEntryKind.State, "counter") { 0 } }
        }

        assertFailsWith<HookUsageException> {
            ended(runtime, owner) {
                withComponentInstance("changed") { resolveNamedEntry(HookEntryKind.Memo, "counter") { "" } }
            }
        }
    }

    @Test
    fun `a window keeps its components' state through a render the host discards`() {
        val window = FailingWindow()
        renderLikeHost(window)
        pendingPageCount = 7
        renderLikeHost(window)
        assertEquals(7, seenPageCount)

        window.failBeforePage = true
        assertFalse(renderLikeHost(window), "seed: the render failed and was discarded")

        window.failBeforePage = false
        renderLikeHost(window)
        assertEquals(7, seenPageCount, "the page kept its state")
        assertEquals(1, pageEffectRuns, "its effect did not run again")
        assertEquals(0, pageEffectCleanups, "nor was it cleaned up")
    }

    /** The screen host's sequence: end in `finally`, then commit on success and discard on failure. */
    private fun renderLikeHost(window: DsglWindow): Boolean {
        window.beginRenderBuild()
        val succeeded =
            try {
                try {
                    window.render()
                } finally {
                    window.endRenderBuild()
                }
                true
            } catch (_: RenderFailure) {
                false
            }
        if (succeeded) window.commitRenderBuild() else window.discardRenderBuild()
        return succeeded
    }

    private inline fun committed(
        runtime: ComponentHookRuntime,
        owner: Any,
        mode: HookRenderSessionMode = HookRenderSessionMode.Normal,
        block: ComponentHookRuntime.() -> Unit,
    ) {
        ended(runtime, owner, mode, block)
        runtime.commitPostRenderEffects()
    }

    private inline fun discarded(
        runtime: ComponentHookRuntime,
        owner: Any,
        mode: HookRenderSessionMode = HookRenderSessionMode.Normal,
        block: ComponentHookRuntime.() -> Unit,
    ) {
        try {
            ended(runtime, owner, mode, block)
        } catch (_: RenderFailure) {
            // The failure this pass stands for; the host logs it and keeps its previous tree.
        }
        runtime.discardPostRenderEffects()
    }

    private inline fun ended(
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

    private class RenderFailure : RuntimeException("render failed")

    private companion object {
        const val FAILING_FRAMES: Int = 20
    }

    private class FailingWindow : DsglWindow() {
        var failBeforePage = false

        override fun render(): DomTree =
            ui {
                div({ key = "tests.discarded.header" })
                if (failBeforePage) throw RenderFailure()
                page()
            }
    }
}

private var pendingPageCount: Int? = null
private var seenPageCount: Int = -1
private var pageEffectRuns: Int = 0
private var pageEffectCleanups: Int = 0

@UiComponent
private fun UiScope.page() {
    var count by useState(0)
    pendingPageCount?.let {
        count = it
        pendingPageCount = null
    }
    seenPageCount = count
    useEffect(Unit) {
        pageEffectRuns += 1
        onDispose { pageEffectCleanups += 1 }
    }
    div({ key = "tests.discarded.page" })
}
