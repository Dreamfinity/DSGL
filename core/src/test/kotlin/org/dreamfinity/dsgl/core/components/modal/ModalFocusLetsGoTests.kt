package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.input
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.DomainPortalServices
import org.dreamfinity.dsgl.core.portal.ScreenDomainId
import org.dreamfinity.dsgl.core.portal.handlePortalKeyDownAfterDom
import org.dreamfinity.dsgl.core.portal.handlePortalKeyDownBeforeDom
import org.dreamfinity.dsgl.core.portal.syncPortalFrame
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.select.SelectEntry
import org.dreamfinity.dsgl.core.select.SelectOpenRequest
import org.dreamfinity.dsgl.core.select.selectModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A modal lets focus go: it never pulls focus into itself, Escape blurs a focused input in it before it reaches the
 * modal, and a press outside an input leaves nothing focused.
 *
 * The maintainer's report (2026-09-26): with a static modal holding two inputs, the first was focused on open, Escape
 * did not blur it, and clicking outside it - or clicking the second input and then outside - focused the first again.
 * Keys are dispatched in the screen's order for the Application portal: before the DOM, the DOM, after the DOM, and
 * only then the page.
 */
class ModalFocusLetsGoTests {
    private val trees = mutableListOf<DomTree>()
    private val portalHost = ApplicationPortalHost()
    private val portalKeys = linkedSetOf<String>()
    private val hides = mutableListOf<String>()
    private lateinit var tree: DomTree

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        tree = page(PORTAL to emptyList())
        frame()
    }

    @AfterTest
    fun cleanup() {
        DomainPortalServices.closeAllSelects()
        FocusManager.clearFocus()
        EventBus.run {
            trees.forEach { built ->
                built.clearRefs()
                built.root.clearListenersDeep()
            }
        }
        portalHost.clearRefs()
        portalKeys.forEach(ModalPortalSessionStore::forgetPortal)
    }

    @Test
    fun `opening a modal with inputs focuses nothing in it`() {
        show(PORTAL to listOf(form("static", backdrop = BackdropMode.Static, keyboard = false)))
        frame()
        frame()

        assertNull(FocusManager.focusedNode(), "the user picks the input; the modal does not")
    }

    @Test
    fun `a focused input in the modal keeps focus over frames`() {
        show(PORTAL to listOf(form("keep")))
        FocusManager.requestFocus(modalNode("keep.second"))

        frame()
        frame()

        assertSame(modalNode("keep.second"), FocusManager.focusedNode())
    }

    @Test
    fun `clicking the dialog outside an input leaves nothing focused`() {
        // The report: clicking Second, then outside it, blurred Second and focused First again.
        show(PORTAL to listOf(form("body", backdrop = BackdropMode.Static, keyboard = false)))
        val second = modalNode("body.second").bounds
        click(second.x + second.width / 2, second.y + second.height / 2)
        assertSame(modalNode("body.second"), FocusManager.focusedNode(), "seed: a press on Second focuses it")

        val label = modalNode("body.label").bounds
        click(label.x + label.width / 2, label.y + label.height / 2)
        frame()
        frame()

        assertNull(FocusManager.focusedNode(), "the first input is not focused again")
    }

    @Test
    fun `a backdrop press blurs the focused input`() {
        show(PORTAL to listOf(form("backdrop", backdrop = BackdropMode.Static, keyboard = false)))
        FocusManager.requestFocus(modalNode("backdrop.first"))

        click(VIEWPORT_W - 2, VIEWPORT_H - 2)
        frame()

        assertNull(FocusManager.focusedNode())
    }

    @Test
    fun `a backdrop press blurs the focused input of a modal that does not trap focus`() {
        show(PORTAL to listOf(form("loose", backdrop = BackdropMode.Static, keyboard = false, trapFocus = false)))
        FocusManager.requestFocus(modalNode("loose.first"))

        click(VIEWPORT_W - 2, VIEWPORT_H - 2)
        frame()

        assertNull(FocusManager.focusedNode())
    }

    @Test
    fun `escape blurs the focused input first, and only the next escape closes the modal`() {
        show(PORTAL to listOf(form("esc")))
        FocusManager.requestFocus(modalNode("esc.first"))

        assertTrue(press(KeyCodes.ESCAPE), "the Escape is consumed, so the screen stays open")
        frame()
        assertNull(FocusManager.focusedNode(), "the first Escape leaves the input")
        assertEquals(emptyList(), hides, "and leaves the modal open")

        assertTrue(press(KeyCodes.ESCAPE))
        assertEquals(listOf("esc"), hides, "the next Escape closes it")
    }

    @Test
    fun `escape with nothing focused is swallowed by a static modal`() {
        show(PORTAL to listOf(form("static", backdrop = BackdropMode.Static, keyboard = false)))

        assertTrue(press(KeyCodes.ESCAPE), "consumed: the screen must not close under a modal")
        assertEquals(emptyList(), hides)
    }

    @Test
    fun `an input that cancels escape keeps focus and the modal`() {
        show(PORTAL to listOf(form("cancel", cancelEscape = true)))
        val first = modalNode("cancel.first")
        FocusManager.requestFocus(first)

        assertTrue(press(KeyCodes.ESCAPE))
        frame()

        assertSame(first, FocusManager.focusedNode())
        assertEquals(emptyList(), hides)
    }

    @Test
    fun `escape with focus on the page closes a modal that does not trap focus`() {
        show(PORTAL to listOf(form("open", trapFocus = false)))
        FocusManager.requestFocus(pageNode(PORTAL))

        assertTrue(press(KeyCodes.ESCAPE))

        assertEquals(listOf("open"), hides, "only focus inside the dialog holds the Escape back")
    }

    @Test
    fun `a page field focused over a modal that does not trap focus keeps focus`() {
        show(PORTAL to listOf(form("loose", trapFocus = false)))
        val page = pageNode(PORTAL)
        FocusManager.requestFocus(page)

        frame()
        frame()

        assertSame(page, FocusManager.focusedNode())
    }

    @Test
    fun `focus left on the page behind a trapping modal is cleared, not moved into it`() {
        show(PORTAL to listOf(form("trap")))
        FocusManager.requestFocus(pageNode(PORTAL))

        frame()

        assertNull(FocusManager.focusedNode())
    }

    @Test
    fun `a key typed at the page behind a trapping modal is cancelled and the page loses focus`() {
        show(PORTAL to listOf(form("trap")))
        FocusManager.requestFocus(pageNode(PORTAL))

        val pageEvent = pressThroughPage(KeyCodes.A, 'a')

        assertTrue(pageEvent?.cancelled == true, "the window and the screen do not act on the key")
        assertNull(FocusManager.focusedNode(), "and focus is cleared, not moved into the modal")
    }

    @Test
    fun `a key typed at the page behind a modal that does not trap focus is cancelled, and the page keeps focus`() {
        show(PORTAL to listOf(form("loose", trapFocus = false)))
        val page = pageNode(PORTAL)
        FocusManager.requestFocus(page)

        val pageEvent = pressThroughPage(KeyCodes.A, 'a')

        assertTrue(pageEvent?.cancelled == true)
        assertSame(page, FocusManager.focusedNode(), "only a trapping modal clears the page's focus")
    }

    @Test
    fun `a key typed with nothing focused under a modal never reaches the page`() {
        show(PORTAL to listOf(form("inert")))

        assertTrue(press(KeyCodes.A, 'a'), "the portal swallows it, so the page's key handler never runs")
    }

    @Test
    fun `a select popup open over a modal still takes its keys with nothing focused`() {
        // The stray-key swallow runs after the popups; before them, it would take the select's keys.
        show(PORTAL to listOf(form("popup")))
        var selected: String? = null
        DomainPortalServices.openSelect(selectRequest { selected = it })
        portalHost.syncPortalFrame(ctx, VIEWPORT_W, VIEWPORT_H, 1f, 0, 0)
        assertNull(FocusManager.focusedNode(), "seed: nothing focused")

        assertTrue(press(0, 'b'))
        assertTrue(press(KeyCodes.ENTER, '\n'))

        assertEquals("b", selected)
    }

    @Test
    fun `a key typed with nothing focused and no modal open is left to the page`() {
        assertFalse(press(KeyCodes.A, 'a'))
    }

    @Test
    fun `the upper of two modal portals keeps its focus, and covers the lower one's`() {
        // PORTAL registered first, so OTHER is painted above it.
        show(PORTAL to listOf(form("a")), OTHER to listOf(form("b")))
        val upper = modalNode("b.first")
        FocusManager.requestFocus(upper)
        frame()
        frame()
        assertSame(upper, FocusManager.focusedNode(), "the upper portal's input keeps focus")

        FocusManager.requestFocus(modalNode("a.first"))
        frame()

        assertNull(FocusManager.focusedNode(), "the lower portal's input is covered by the upper modal")
    }

    @Test
    fun `opening a modal in a lower portal leaves an input focused in an upper portal's modal alone`() {
        // Only the portal host knows which portal is painted above; the page tree's own commit must not guess.
        show(PORTAL to emptyList(), OTHER to listOf(form("b")))
        val upper = modalNode("b.first")
        FocusManager.requestFocus(upper)

        show(PORTAL to listOf(form("a")), OTHER to listOf(form("b")))

        assertSame(upper, FocusManager.focusedNode())
    }

    @Test
    fun `opening a modal in an upper portal blurs an input focused in a lower portal's modal`() {
        show(PORTAL to listOf(form("a")), OTHER to emptyList())
        FocusManager.requestFocus(modalNode("a.first"))

        show(PORTAL to listOf(form("a")), OTHER to listOf(form("b", trapFocus = false)))

        assertNull(FocusManager.focusedNode(), "the input behind the new modal loses focus, even under a non-trapping one")
    }

    @Test
    fun `escape in one of two portals' inputs closes neither modal`() {
        show(PORTAL to listOf(form("a")), OTHER to listOf(form("b")))
        FocusManager.requestFocus(modalNode("b.first"))

        assertTrue(press(KeyCodes.ESCAPE))

        assertEquals(emptyList(), hides)
        assertNull(FocusManager.focusedNode())
    }

    @Test
    fun `opening a modal over a focused lower modal input blurs it, and closing restores it`() {
        val lower = form("lower")
        show(PORTAL to listOf(lower))
        val lowerInput = modalNode("lower.first")
        FocusManager.requestFocus(lowerInput)

        show(PORTAL to listOf(lower, form("upper", trapFocus = false)))
        assertNull(FocusManager.focusedNode(), "the lower modal's input is behind the new one")

        show(PORTAL to listOf(lower))
        assertSame(modalNode("lower.first"), FocusManager.focusedNode(), "and gets focus back when it closes")
    }

    private fun form(
        key: String,
        backdrop: BackdropMode = BackdropMode.True,
        keyboard: Boolean = true,
        trapFocus: Boolean = true,
        cancelEscape: Boolean = false,
    ): ModalSpec =
        ModalSpec(
            key = key,
            backdrop = backdrop,
            keyboard = keyboard,
            trapFocus = trapFocus,
            onHide = { hides += key },
        ) { _ ->
            text("Fill in both", { this.key = "$key.label" })
            input(InputType.Text(value = ""), {
                this.key = "$key.first"
                if (cancelEscape) onKeyDown = { event -> if (event.keyCode == KeyCodes.ESCAPE) event.cancelled = true }
            })
            input(InputType.Text(value = ""), { this.key = "$key.second" })
        }

    /** A page with one modal portal per pair, each holding a page input of its own. */
    private fun page(vararg portals: Pair<String, List<ModalSpec>>): DomTree =
        ui {
            portals.forEach { (portalKey, specs) ->
                modalPortal(modals = specs, key = portalKey) {
                    input(InputType.Text(value = ""), { key = "$portalKey.page.input" })
                }
            }
        }.also { built ->
            trees += built
            portals.forEach { (portalKey, _) -> portalKeys += portalKey }
        }

    private fun show(vararg portals: Pair<String, List<ModalSpec>>) {
        val next = page(*portals)
        val result = tree.reconcileWith(next)
        EventBus.run { result.detachedRoots.forEach { it.clearListenersDeep() } }
        frame()
    }

    private fun frame() {
        tree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        portalHost.render(ctx, VIEWPORT_W, VIEWPORT_H)
    }

    /** The Application portal's key steps, in the screen's order; true when the portal consumed the key. */
    private fun press(keyCode: Int, char: Char = NO_CHAR): Boolean =
        portalHost.handlePortalKeyDownBeforeDom(keyCode, char) ||
            portalHost.handleKeyDown(keyCode, char) ||
            portalHost.handlePortalKeyDownAfterDom(keyCode, char)

    /** [press], then - as the screen does with a key no surface took - the page's focused node. */
    private fun pressThroughPage(keyCode: Int, char: Char): KeyboardKeyDownEvent? {
        if (press(keyCode, char)) return null
        val focused = FocusManager.focusedNodeWithin(tree.root) ?: return null
        val event = KeyboardKeyDownEvent(keyChar = char, keyCode = keyCode)
        event.target = focused
        EventBus.post(event)
        return event
    }

    private fun selectRequest(onSelect: (String) -> Unit): SelectOpenRequest {
        val entries =
            listOf(
                SelectEntry.Option("a", labelProvider = { "Alpha" }),
                SelectEntry.Option("b", labelProvider = { "Bravo" }),
            )
        val model =
            selectModel(id = "tests.modal.lets-go.select") {
                entries.forEach { option(it.id, it.labelProvider) }
            }
        return SelectOpenRequest(
            owner = "tests.modal.lets-go.select",
            modelToken = model.token,
            entries = entries,
            selectedId = null,
            anchorRect = Rect(8, 8, 100, 18),
            closeOnSelect = true,
            onSelect = onSelect,
            ownerDomain = ScreenDomainId.Application,
        )
    }

    private fun click(x: Int, y: Int) {
        portalHost.handleMouseDown(x, y, MouseButton.LEFT)
        portalHost.handleMouseUp(x, y, MouseButton.LEFT)
    }

    private fun modalNode(key: String): DOMNode = portalHost.modalPortal.debugFindNodeByKey(key) ?: error("modal node $key missing")

    private fun pageNode(portalKey: String): DOMNode = findNode(tree.root, "$portalKey.page.input") ?: error("page input missing")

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
        const val PORTAL: String = "tests.modal.lets-go"
        const val OTHER: String = "tests.modal.lets-go.other"
        const val NO_CHAR: Char = '\u0000'
    }
}
