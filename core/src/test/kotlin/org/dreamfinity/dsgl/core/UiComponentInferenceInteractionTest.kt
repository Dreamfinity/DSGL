package org.dreamfinity.dsgl.core

import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.key
import org.dreamfinity.dsgl.core.dsl.statefulSample
import org.dreamfinity.dsgl.core.hooks.useState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `@UiComponent` frames meeting stack-trace *inferred* frames. Inference only exists under a `DsglWindow.render()`
 * boundary, and an unannotated hook-using helper leaves its inferred frame on the stack after returning (it is
 * reconciled lazily, at the next hook resolution). Generated component entry and `key {}` must not be fooled by
 * such stale frames: the keyed component keeps its key and its real parent.
 *
 * Lives outside the `core.dsl` package on purpose: inference treats `org.dreamfinity.dsgl.core.dsl.*` as framework
 * frames, so a window declared there would never get inferred frames at all.
 */
class UiComponentInferenceInteractionTest {
    @Test
    fun `a keyed component keeps its key and parent after an unannotated hook helper inside the block`() {
        val window = KeyedWithHelpersWindow()
        window.order = listOf("a", "b")
        window.bumps += "b"

        renderWindow(window)
        assertEquals(mapOf("a" to 0, "b" to 1), window.observed)
        assertKeyedUnderRoot(window)

        window.order = listOf("b", "a")
        renderWindow(window)
        assertEquals(mapOf("a" to 0, "b" to 1), window.observed, "State must follow the key across the reorder")
        assertKeyedUnderRoot(window)
    }

    @Test
    fun `a keyed component keeps its key and parent after an unannotated hook helper before the block`() {
        val window = KeyedWithHelpersWindow()
        window.helperBeforeBlock = true
        window.order = listOf("a", "b")
        window.bumps += "a"

        renderWindow(window)
        assertEquals(mapOf("a" to 1, "b" to 0), window.observed)
        assertKeyedUnderRoot(window)

        window.order = listOf("b", "a")
        renderWindow(window)
        assertEquals(mapOf("a" to 1, "b" to 0), window.observed, "State must follow the key across the reorder")
        assertKeyedUnderRoot(window)
    }

    private fun assertKeyedUnderRoot(window: KeyedWithHelpersWindow) {
        val components =
            window
                .hookRuntime()
                .inspectComponentTree()
                .components
        val keyed = components.filter { it.label.startsWith("statefulSample") }
        assertEquals(2, keyed.size, "Expected both keyed components; got ${components.map { it.path }}")
        keyed.forEach { component ->
            assertTrue(component.path.contains("[key="), "Expected a keyed identity; got ${component.path}")
            assertEquals("root", component.parentPath, "A stale inferred frame became the parent: ${component.path}")
        }
    }

    private fun renderWindow(window: DsglWindow) {
        window.beginRenderBuild()
        try {
            window.render()
        } finally {
            window.endRenderBuild()
        }
        window.commitRenderBuild()
    }

    private class KeyedWithHelpersWindow : DsglWindow() {
        var order: List<String> = emptyList()
        var helperBeforeBlock: Boolean = false
        val bumps: MutableSet<String> = linkedSetOf()
        val observed: LinkedHashMap<String, Int> = linkedMapOf()

        override fun render(): DomTree {
            observed.clear()
            return ui {
                if (helperBeforeBlock) {
                    hookHelper()
                }
                order.forEach { id ->
                    key(id) {
                        hookHelper()
                        statefulSample(id, bumps, observed)
                    }
                }
            }
        }

        // Unannotated and hook-using: gets a stack-trace-inferred frame that lingers after it returns.
        private fun UiScope.hookHelper() {
            var visits by useState(0)
            visits += 1
            if (visits < 0) {
                error("unreachable")
            }
        }
    }
}
