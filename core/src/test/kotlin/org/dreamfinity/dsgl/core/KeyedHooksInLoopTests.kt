package org.dreamfinity.dsgl.core

import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.hooks.useEffect
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Keyed hooks called in a loop. Inside a declared component each key keeps its slot whatever the order; inside an
 * unannotated helper they do not, because DSGL tells repeated calls of a helper apart by the hook call site, and a
 * loop hits the same call site on every pass. Outside the `hooks` package on purpose: that package is skipped when the
 * call stack is walked, so tests there never see an inferred component.
 */
class KeyedHooksInLoopTests {
    private val windows = mutableListOf<LoopWindow>()

    @AfterTest
    fun cleanup() {
        windows.forEach { it.disposeHookRuntime() }
    }

    @Test
    fun `keyed effects in a loop inside a declared component keep their slots when the list reorders`() {
        val window = LoopWindow(annotated = true).also { windows += it }
        window.renderCommitted(listOf("a", "b"))

        window.renderCommitted(listOf("b", "a"))
        window.renderCommitted(listOf("b"))

        assertEquals(listOf("subscribe:a", "subscribe:b", "unsubscribe:a"), window.events)
    }

    @Test
    fun `keyed effects in a loop inside an unannotated helper move when the list reorders`() {
        // The documented limitation: each pass opens a new inferred component, so a reorder moves the keys between
        // them. Annotating the helper, as above, is the fix.
        val window = LoopWindow(annotated = false).also { windows += it }
        window.renderCommitted(listOf("a", "b"))

        window.renderCommitted(listOf("b", "a"))

        assertTrue("unsubscribe:a" in window.events, "the reorder cleaned an effect up: ${window.events}")
    }

    private class LoopWindow(
        private val annotated: Boolean,
    ) : DsglWindow() {
        val events: MutableList<String> = arrayListOf()
        private var topics: List<String> = emptyList()

        override fun render(): DomTree =
            ui {
                if (annotated) declaredSubscriptions(topics, events) else inferredSubscriptions(topics, events)
                div({ key = "keyed-loop.root" })
            }

        fun renderCommitted(next: List<String>) {
            topics = next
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
}

@UiComponent
private fun UiScope.declaredSubscriptions(topics: List<String>, events: MutableList<String>) {
    subscribeAll(topics, events)
}

private fun UiScope.inferredSubscriptions(topics: List<String>, events: MutableList<String>) {
    subscribeAll(topics, events)
}

private fun UiScope.subscribeAll(topics: List<String>, events: MutableList<String>) {
    for (topic in topics) {
        useEffect(topic, key = "sub:$topic") {
            events += "subscribe:$topic"
            onDispose { events += "unsubscribe:$topic" }
        }
    }
}
