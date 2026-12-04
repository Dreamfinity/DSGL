package org.dreamfinity.dsgl.core.dnd

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dnd.internal.DefaultDndEngine
import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.HookUsageException
import org.dreamfinity.dsgl.core.hooks.useState
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A drag-and-drop hook's component frame sits under the nearest declared component - the `@UiComponent` above the
 * call, or the root - never under a frame that stack-walk inference synthesised for an unannotated helper.
 *
 * Inference pushes such a frame lazily, when the helper's first hook resolves, and leaves it on the stack after the
 * helper returns. A frame parented there would change identity - and lose its state and re-run its effects - whenever
 * an earlier helper starts or stops calling a hook. This file is outside the `hooks` and `dsl` packages, which the
 * stack walk skips, so its helpers are inferred like an application's.
 */
class DndHookFrameParentingTests {
    private val windows = mutableListOf<ProbeWindow>()

    @AfterTest
    fun cleanup() {
        windows.forEach(DsglWindow::disposeHookRuntime)
    }

    @Test
    fun `drag-and-drop frames keep their parent, state and subscription when an earlier helper toggles a hook`() {
        val window =
            probe { flag ->
                maybeCounter(flag)
                sortableRow()
            }
        val baseline = monitorTokens()
        window.renderCommitted()
        val first = window.dndRows()
        val tokens = monitorTokens() - baseline
        assertEquals(6, first.size, "seed: the binding, two draggables, two droppables and the monitor: $first")
        assertEquals(1, tokens.size, "seed: one subscription")

        listOf(false, true).forEachIndexed { index, flag ->
            window.flag = flag
            window.renderCommitted()
            val rows = window.dndRows()
            val root = window.rootPath()
            assertTrue(rows.all { it.parentPath == root }, "all under the root, flag=$flag: $rows")
            assertEquals(first.map { it.instanceId }, rows.map { it.instanceId }, "the same frames, flag=$flag")
            assertTrue(rows.all { it.renderCount == index + 2L }, "the same contexts, kept since render 1: $rows")
            assertTrue(rows.all { it.framework }, "still DSGL frames: $rows")
            assertEquals(tokens, monitorTokens() - baseline, "the monitor did not resubscribe, flag=$flag")
        }
    }

    @Test
    fun `a drag-and-drop hook inside an unannotated helper sits under the root, beside the helper's frame`() {
        val window = probe { bracketingHelper() }
        window.renderCommitted()
        window.renderCommitted()

        val root = window.rootPath()
        val rows = window.dndRows()
        assertEquals(2, rows.size, "seed: the draggable and the monitor: $rows")
        assertTrue(rows.all { it.parentPath == root }, "not under the helper's inferred frame: $rows")
        val inferred = window.components().filter { it.inferred }
        assertEquals(1, inferred.size, "one inferred frame for the helper: $inferred")
        assertEquals(
            setOf("before", "after"),
            inferred
                .single()
                .hooks
                .map { it.name }
                .toSet(),
            "around the hook call",
        )
    }

    @Test
    fun `a drag-and-drop hook inside an unannotated helper of a declared component sits under that component`() {
        val window = probe { bracketingHost() }
        window.renderCommitted()

        val host = window.components().single { it.label == "bracketingHost" }
        val rows = window.dndRows()
        assertTrue(rows.isNotEmpty() && rows.all { it.parentPath == host.path }, "under the declared host: $rows")
        assertTrue(window.components().none { it.inferred }, "inference does not run inside a declared component")
    }

    @Test
    fun `keyless monitors stay in order under the root while an earlier helper toggles a hook`() {
        val window =
            probe { flag ->
                maybeCounter(flag)
                monitorHelper()
                useDragDropMonitor(DragDropMonitorCallbacks())
            }
        val baseline = monitorTokens()
        window.renderCommitted()
        val first = window.dndRows()
        val tokens = monitorTokens() - baseline
        assertEquals(2, tokens.size, "seed: two subscriptions")

        listOf(false, true).forEach { flag ->
            window.flag = flag
            window.renderCommitted()
            val rows = window.dndRows()
            assertTrue(rows.all { it.parentPath == window.rootPath() }, "under the root, flag=$flag: $rows")
            assertEquals(first.map { it.path }, rows.map { it.path }, "the same positions, flag=$flag")
            assertEquals(tokens, monitorTokens() - baseline, "neither monitor resubscribed, flag=$flag")
        }
    }

    @Test
    fun `a drag-and-drop frame that fails to open leaves the helper's own frame in place`() {
        val failures = mutableListOf<Throwable>()
        val window = probe { duplicateHelper(failures) }
        window.renderCommitted()

        val failure = failures.single()
        assertTrue(failure is HookUsageException, "seed: a duplicate node key fails: $failure")
        assertTrue(
            failure.message
                .orEmpty()
                .contains("Duplicate component identity"),
            failure.message,
        )
        val inferred = window.components().filter { it.inferred }
        assertEquals(1, inferred.size, "the helper kept one frame: $inferred")
        assertEquals(
            setOf("before", "after"),
            inferred
                .single()
                .hooks
                .map { it.name }
                .toSet(),
        )
    }

    @Test
    fun `a frame that fails to open inside another library frame leaves the helper's own frame in place`() {
        // The outer frame lifts the helper's inferred frame; the failed inner open must not take the outer's lift.
        val failures = mutableListOf<Throwable>()
        val window = probe { nestedDuplicateHelper(failures) }
        window.renderCommitted()

        assertTrue(failures.single() is HookUsageException, "seed: a duplicate node key fails: $failures")
        val inferred = window.components().filter { it.inferred }
        assertEquals(1, inferred.size, "the helper kept one frame: $inferred")
        assertEquals(
            setOf("before", "after"),
            inferred
                .single()
                .hooks
                .map { it.name }
                .toSet(),
        )
    }

    private fun probe(body: UiScope.(flag: Boolean) -> Unit): ProbeWindow = ProbeWindow(body).also { windows += it }

    private class ProbeWindow(
        private val body: UiScope.(flag: Boolean) -> Unit,
    ) : DsglWindow() {
        var flag: Boolean = true

        override fun render(): DomTree = ui { body(flag) }

        fun components(): List<ComponentSnapshot> = hookRuntime().inspectComponentTree().components

        fun rootPath(): String = components().single { it.parentPath == null }.path

        fun dndRows(): List<ComponentSnapshot> = components().filter { component -> DND_FRAMES.any { component.label.startsWith(it) } }

        fun renderCommitted() {
            beginRenderBuild()
            var rendered = false
            try {
                render()
                rendered = true
            } finally {
                endRenderBuild()
                if (rendered) commitRenderBuild() else discardRenderBuild()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun monitorTokens(): Set<Long> {
        val field = DefaultDndEngine::class.java.getDeclaredField("monitorListeners")
        field.isAccessible = true
        return (field.get(DefaultDndEngine) as LinkedHashMap<Long, DndMonitorListener>).keys.toSet()
    }

    private companion object {
        val DND_FRAMES: List<String> = listOf("useSortableBinding", "useDraggable", "useDroppable", "useDragDropMonitor")
    }
}

/** Calls a hook only when [on]: inference gives it a frame on those renders only, and leaves it on the stack. */
private fun UiScope.maybeCounter(on: Boolean) {
    if (!on) return
    val count by useState(0)
    check(count == 0)
}

private fun UiScope.sortableRow() {
    useSortable(id = "row", containerId = "lane", items = listOf("row"))
    useDraggable(id = "drag", nodeKey = "drag")
    useDroppable(id = "drop", nodeKey = "drop")
    useDragDropMonitor(DragDropMonitorCallbacks())
}

private fun UiScope.monitorHelper() {
    useDragDropMonitor(DragDropMonitorCallbacks())
}

/** Hooks before and after the drag-and-drop calls, so the helper's inferred frame is live around them. */
private fun UiScope.bracketingHelper() {
    val before by useState(0)
    useDraggable(id = "live", nodeKey = "live")
    useDragDropMonitor(DragDropMonitorCallbacks())
    val after by useState(0)
    check(before == after)
}

@UiComponent
private fun UiScope.bracketingHost() {
    bracketingHelper()
}

private fun UiScope.duplicateHelper(failures: MutableList<Throwable>) {
    val before by useState(0)
    useDraggable(id = "dup-a", nodeKey = "dup")
    runCatching { useDraggable(id = "dup-b", nodeKey = "dup") }.exceptionOrNull()?.let(failures::add)
    val after by useState(0)
    check(before == after)
}

private fun UiScope.nestedDuplicateHelper(failures: MutableList<Throwable>) {
    val before by useState(0)
    requireHookOwner().hookRuntime().withLibraryComponentInstance("outer", key = "outer") {
        useDraggable(id = "nested-a", nodeKey = "nested")
        runCatching { useDraggable(id = "nested-b", nodeKey = "nested") }.exceptionOrNull()?.let(failures::add)
    }
    val after by useState(0)
    check(before == after)
}
