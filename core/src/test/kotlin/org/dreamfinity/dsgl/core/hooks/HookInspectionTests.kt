package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.hooks.ref.RefObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HookInspectionTests {
    @Test
    fun `inspectComponentTree captures the root and named child components with hook cells`() {
        val runtime = ComponentHookRuntime()
        val owner = Any()
        render(runtime, owner) {
            resolveNamedEntry(HookEntryKind.State, "rootState") { 1 }
            withComponentInstance("counter", key = "a") {
                resolveNamedEntry(HookEntryKind.State, "count") { 7 }
            }
        }

        val tree = runtime.inspectComponentTree()
        val root = tree.components.first { it.depth == 0 }
        val counter = tree.components.first { it.depth == 1 }

        assertEquals("root", root.path)
        assertNull(root.parentPath)
        assertEquals("root", counter.parentPath)
        assertEquals(1, counter.hooks.size)
        val cell = counter.hooks.first()
        assertEquals("count", cell.name)
        assertEquals("7", cell.valuePreview)
        assertEquals("state", cell.kind)
        assertTrue(cell.typeLabel.contains("State"))
    }

    @Test
    fun `unwrapHookValue peels state, memo, and ref cells but leaves plain values`() {
        assertEquals(7, unwrapHookValue(HookStateCell(7) {}))
        assertEquals(5, unwrapHookValue(MemoHookCell(emptyList(), 5)))
        assertEquals(9, unwrapHookValue(RefObject(9)))
        assertEquals("raw", unwrapHookValue("raw"))
    }

    @Test
    fun `prettyComponentName cleans inferred names and keeps authored ones`() {
        assertEquals("OverviewSection", prettyComponentName("inferred_OverviewSectionKt_overviewSection"))
        assertEquals("ModalPortal", prettyComponentName("inferred_ModalDslKt_modalPortal"))
        assertEquals("Counter", prettyComponentName("Counter"))
    }

    @Test
    fun `prettyComponentLabel appends an explicit key but drops the positional index`() {
        assertEquals("Counter", prettyComponentLabel("Counter", "Counter[#0]"))
        assertEquals("Counter[alpha]", prettyComponentLabel("Counter", "Counter[key=alpha]"))
    }

    @Test
    fun `formatHookValue quotes strings, labels null, and caps long values`() {
        assertEquals("null", formatHookValue(null))
        assertEquals("\"hi\"", formatHookValue("hi"))
        assertEquals("42", formatHookValue(42))
        val capped = formatHookValue("x".repeat(200))
        assertTrue(capped.length <= 80)
        assertTrue(capped.endsWith("..."))
    }

    @Test
    fun `orderComponentsDepthFirst places every parent before its children`() {
        val root = ComponentSnapshot("root", null, "root", 0, emptyList())
        val child = ComponentSnapshot("root.A", "root", "A", 1, emptyList())
        val grandchild = ComponentSnapshot("root.A.B", "root.A", "B", 2, emptyList())
        val ordered = orderComponentsDepthFirst(listOf(grandchild, child, root)).map { it.path }
        assertEquals(listOf("root", "root.A", "root.A.B"), ordered)
    }

    @Test
    fun `orderComponentsDepthFirst keeps a component whose parent is missing`() {
        val orphan = ComponentSnapshot("ghost", "missing", "ghost", 1, emptyList())
        assertEquals(listOf("ghost"), orderComponentsDepthFirst(listOf(orphan)).map { it.path })
    }

    private inline fun render(runtime: ComponentHookRuntime, owner: Any, block: ComponentHookRuntime.() -> Unit) {
        runtime.beginRender(owner, HookRenderSessionMode.Normal)
        try {
            runtime.block()
        } finally {
            runtime.endRender()
        }
    }
}
