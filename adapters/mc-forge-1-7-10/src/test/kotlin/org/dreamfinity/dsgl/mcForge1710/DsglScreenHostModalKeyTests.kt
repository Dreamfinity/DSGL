package org.dreamfinity.dsgl.mcForge1710

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.input
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.lwjgl.input.Keyboard
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A modal's keys through the screen's own surface dispatch, in input-priority order, down to the page's window.
 *
 * The modal tests in `:core` drive the Application portal's key steps by hand; this pins what those steps are for at
 * the screen: a key typed with nothing focused under a modal never reaches the window's `onKeyTyped`, and the first
 * Escape in a modal input blurs it without closing the modal - or the screen, whose close would need Minecraft here.
 */
class DsglScreenHostModalKeyTests {
    private var tree: DomTree = ui { }
    private var hides: Int = 0
    private var typed: Int = 0
    private val window =
        object : DsglWindow() {
            override fun render(): DomTree = tree

            override fun onKeyTyped(typedChar: Char, keyCode: Int) {
                typed += 1
            }
        }
    private val host = object : DsglScreenHost(window) {}

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        host.window = window
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        EventBus.run {
            tree.clearRefs()
            tree.root.clearListenersDeep()
        }
        host.debugApplicationPortalHostForTests().clearRefs()
    }

    @Test
    fun `a key typed under a modal with nothing focused never reaches the window`() {
        show(listOf(formModal()))
        assertNull(FocusManager.focusedNode(), "seed: the modal focused nothing")

        val result = host.debugDomainKeyDownForTests(Keyboard.KEY_A, 'a')

        assertEquals(HIGHER_SURFACE, result, "the Application portal takes it")
        assertEquals(0, typed, "so the page's window never sees it")
    }

    @Test
    fun `the first escape in a modal input blurs it, and only the next one closes the modal`() {
        show(listOf(formModal()))
        FocusManager.requestFocus(portalNode(MODAL_INPUT))

        assertEquals(HIGHER_SURFACE, host.debugDomainKeyDownForTests(Keyboard.KEY_ESCAPE, NO_CHAR))
        assertNull(FocusManager.focusedNode(), "the input is blurred")
        assertEquals(0, hides, "the modal stays open, and the screen was not asked to close")

        assertEquals(HIGHER_SURFACE, host.debugDomainKeyDownForTests(Keyboard.KEY_ESCAPE, NO_CHAR))
        assertEquals(1, hides)
        assertEquals(0, typed)
    }

    @Test
    fun `with no modal open a typed key reaches the window`() {
        show(emptyList())

        assertEquals("ApplicationRootHandled", host.debugDomainKeyDownForTests(Keyboard.KEY_A, 'a'))
        assertEquals(1, typed)
    }

    private fun formModal(): ModalSpec =
        ModalSpec(key = "form", onHide = { hides += 1 }) { _ ->
            input(InputType.Text(value = ""), { key = MODAL_INPUT })
        }

    private fun show(modals: List<ModalSpec>) {
        tree =
            ui {
                modalPortal(modals = modals, key = PORTAL) {
                    input(InputType.Text(value = ""), { key = "$PORTAL.page.input" })
                }
            }
        host.debugBindTreeForTests(tree)
        tree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.debugApplicationPortalHostForTests().render(ctx, VIEWPORT_W, VIEWPORT_H)
    }

    private fun portalNode(key: String): DOMNode {
        val root = host.debugApplicationPortalHostForTests().inspectableRoot
        return findNode(root, key) ?: error("portal node $key missing")
    }

    private fun findNode(node: DOMNode, key: String): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val VIEWPORT_W: Int = 320
        const val VIEWPORT_H: Int = 180
        const val PORTAL: String = "tests.host.modal.keys"
        const val MODAL_INPUT: String = "tests.host.modal.keys.input"
        const val HIGHER_SURFACE: String = "HigherSurfaceConsumed"
        const val NO_CHAR: Char = '\u0000'
    }
}
