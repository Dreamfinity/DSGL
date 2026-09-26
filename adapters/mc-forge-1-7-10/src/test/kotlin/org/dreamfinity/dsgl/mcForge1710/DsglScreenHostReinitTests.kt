package org.dreamfinity.dsgl.mcForge1710

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.hooks.useEffect
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Minecraft re-initialises the current screen on every window resize and fullscreen toggle, by calling `initGui` again.
 * That used to open the screen afresh each time: a new window with none of the old state, the inspector closed and
 * its edits cleared - and the old window never disposed, its effects left running.
 *
 * Only the Minecraft-free part of `initGui` is driven here; the platform services it also installs need a running game.
 */
class DsglScreenHostReinitTests {
    private val windows = mutableListOf<ProbeWindow>()
    private val host = object : DsglScreenHost({ ProbeWindow().also { windows += it } }) {}

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `a re-init resumes the open window instead of building a new one`() {
        host.debugOpenOrResumeScreenForTests()
        val opened = windows.single()

        host.debugOpenOrResumeScreenForTests()
        host.debugOpenOrResumeScreenForTests()

        assertSame(opened, host.window, "a resize keeps the window")
        assertEquals(1, windows.size, "and builds no other")
        assertEquals(1, opened.opens, "nor opens it again")
    }

    @Test
    fun `a re-init keeps hook state`() {
        host.debugOpenOrResumeScreenForTests()
        rebuild()
        windows
            .single()
            .setCount
            ?.invoke(5)
        rebuild()

        host.debugOpenOrResumeScreenForTests()
        rebuild()

        assertEquals(5, windows.single().renderedCount, "the counter keeps its value across the resize")
    }

    @Test
    fun `a re-init keeps the inspector open with its edits`() {
        host.debugOpenOrResumeScreenForTests()
        val inspector = host.debugInspectorForTests()
        inspector.toggle()
        StyleEngine.setInspectorOverrideLiteral(EDIT_TARGET, StyleProperty.MARGIN, "3px").getOrThrow()

        host.debugOpenOrResumeScreenForTests()

        assertTrue(inspector.active, "the inspector stays open")
        assertNotNull(StyleEngine.inspectorOverrideFor(EDIT_TARGET, StyleProperty.MARGIN), "and its edit stays applied")
    }

    @Test
    fun `a re-init neither restarts the window's effects nor strands any`() {
        host.debugOpenOrResumeScreenForTests()
        rebuild()

        host.debugOpenOrResumeScreenForTests()
        rebuild()

        assertEquals(1, windows.sumOf { it.effectRuns - it.effectCleanups }, "one effect is live: the open window's")
        assertEquals(1, windows.sumOf { it.effectRuns }, "and it ran once")
    }

    @Test
    fun `closing ends the screen, and the next init opens a fresh one`() {
        host.debugOpenOrResumeScreenForTests()
        rebuild()
        val first = windows.single()
        val firstRoot = host.debugRetainedRootForTests()

        host.onGuiClosed()
        // Left by something between the close and the reopen; only an open resets these, a resume would keep them.
        val inspector = host.debugInspectorForTests()
        inspector.toggle()
        StyleEngine.setInspectorOverrideLiteral(EDIT_TARGET, StyleProperty.MARGIN, "3px").getOrThrow()
        host.debugOpenOrResumeScreenForTests()
        rebuild()

        assertEquals(1, first.effectCleanups, "closing disposed the first window's effects")
        assertNotSame(first, host.window, "reopening builds a new window")
        assertEquals(1, (host.window as ProbeWindow).opens)
        assertNotSame(firstRoot, host.debugRetainedRootForTests(), "and a new retained tree")
        assertFalse(inspector.active, "with the inspector closed")
        assertNull(StyleEngine.inspectorOverrideFor(EDIT_TARGET, StyleProperty.MARGIN), "and its edits cleared")
    }

    private fun rebuild() {
        host.debugSetNeedsRenderForTests(true)
        // The host swallows a failed rebuild; a test passing on one that failed would prove nothing.
        assertTrue(host.debugRebuildIfNeededForTests(), "the rebuild succeeded")
    }

    private class ProbeWindow : DsglWindow() {
        var opens: Int = 0
        var renderedCount: Int = -1
        var setCount: ((Int) -> Unit)? = null
        var effectRuns: Int = 0
        var effectCleanups: Int = 0

        override fun onOpen() {
            opens += 1
        }

        override fun render(): DomTree =
            ui {
                var count by useState(0)
                renderedCount = count
                setCount = { count = it }
                useEffect(Unit) {
                    effectRuns += 1
                    onDispose { effectCleanups += 1 }
                }
                div({ key = "reinit.root" })
            }
    }

    private companion object {
        const val EDIT_TARGET: String = "tests.reinit.target"
    }
}
