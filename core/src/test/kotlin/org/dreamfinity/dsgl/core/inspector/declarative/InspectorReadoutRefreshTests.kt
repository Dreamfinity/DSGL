package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleEngine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * After an inspector edit, the other readouts follow the element - not only the field being edited.
 *
 * An override edit bumps nothing the inspector rebuilt on, and the application restyles for it only when painted,
 * which a screen does after syncing the System portal - so the readouts stayed as they were until something unrelated
 * rebuilt the inspector. Frames here run in the screen's order: the System portal first, then the application paint.
 */
class InspectorReadoutRefreshTests {
    private lateinit var appRoot: ContainerNode
    private lateinit var appTree: DomTree
    private val portalTree: DomTree = DomTree(ContainerNode(stackLayout = false, key = "refresh-portal-root"))
    private lateinit var sibling: ContainerNode

    /** A node whose hover state changes in the next frame, where the screen's hover update runs. */
    private var hoverChangeNextFrame: DOMNode? = null
    private lateinit var controller: InspectorController
    private lateinit var host: SystemPortalHost

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
        appRoot = ContainerNode(stackLayout = false, key = "refresh-app-root")
        // Stretched across a fixed-width column, so a padding edit narrows the content box - a readout that only a
        // relaid-out element can show.
        val column = ContainerNode(stackLayout = false, key = "refresh-column").applyParent(appRoot)
        column.applyStyle {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            width = COLUMN_W.px
        }
        ContainerNode(stackLayout = false, key = TARGET_KEY).applyParent(column).applyStyle {
            height = TARGET_H.px
        }
        sibling = ContainerNode(stackLayout = false, key = "refresh-sibling").applyParent(column)
        appTree = DomTree(appRoot)
        appTree.render(ctx, VIEWPORT_W, VIEWPORT_H)

        controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        host.debugInspectorViewState().selectedPath = TARGET_PATH
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
        EventBus.run {
            SystemPortalEntryId.entries.forEach { id -> host.debugEntryNode(id)?.clearListenersDeep() }
            appRoot.clearListenersDeep()
        }
    }

    @Test
    fun `a committed edit reaches the content-size readout`() {
        val before = contentSize()

        editPaddingLeft()
        type('8')
        press(KeyCodes.ENTER, '\n')
        frame()

        assertNotEquals(before, contentSize(), "the content box shrank by the new padding")
        assertEquals(sizeFromLayout(), contentSize(), "and the readout shows the element as laid out now")
        val kind = findNode(inspectorNode(), "style-kind:padding") as? TextNode
        assertEquals("override", kind?.text, "the Styles pane lists the new override")
    }

    @Test
    fun `escape shows the restored element again`() {
        editPaddingLeft()
        type('8')
        press(KeyCodes.ENTER, '\n')
        frame()
        val committed = contentSize()

        type('2')
        press(KeyCodes.ESCAPE)
        frame()

        assertEquals(committed, contentSize(), "back to the committed padding once the cancelled edit is undone")
        assertEquals(sizeFromLayout(), contentSize())
    }

    @Test
    fun `the field being typed in is never rewritten by a refresh`() {
        editPaddingLeft()
        type('8')
        // Empty is not a value, so nothing is written: the field's buffer and the element now differ, and a refresh
        // while the edit is open would put the element's 8 back into the field.
        press(KeyCodes.BACKSPACE)
        press(KeyCodes.BACKSPACE)
        frame()
        frame()

        assertEquals("", field().text, "the buffer is the user's until the edit ends")
    }

    @Test
    fun `a sync from the input path before the next paint does not refresh too early`() {
        // A press syncs the System portal before it is dispatched, so two syncs can come between an edit's end and
        // the paint that restyles for it; refreshing on the second would read the element from before the edit.
        editPaddingLeft()
        type('8')
        press(KeyCodes.ENTER, '\n')
        frame()
        val committed = contentSize()
        type('2')

        host.handleKeyDown(KeyCodes.ESCAPE, NO_CHAR)
        inputPathSync()
        frame()
        frame()

        assertEquals(committed, contentSize())
        assertEquals(sizeFromLayout(), contentSize())
    }

    @Test
    fun `an edit painted in the same frame as a hover change still reaches the page and the readouts`() {
        // The Application portal restyles first each frame; a hover change after it used to make the application
        // root's pass a targeted one, which skipped the edited node - the page never showed the edit.
        val before = contentSize()
        editPaddingLeft()

        hoverChangeNextFrame = sibling
        type('8')

        assertEquals(PADDING, target().padding.left, "the edited element is restyled")
        press(KeyCodes.ENTER, '\n')
        frame()
        assertNotEquals(before, contentSize())
        assertEquals(sizeFromLayout(), contentSize())
    }

    @Test
    fun `a refresh decided before a keystroke in the same batch does not rewrite the field`() {
        // "8" and Enter in one input batch, so the draw after them is the first to paint the 8. Then, in the next
        // batch, a press syncs while no edit is open - the 8 is painted by now - and a keystroke opens a new edit
        // before the draw rebuilds. Deciding the refresh at that sync would rebuild with the edit open, putting the
        // painted 8 back into the field over the typed 81.
        editPaddingLeft()
        host.handleKeyDown(0, '8')
        host.handleKeyDown(KeyCodes.ENTER, ENTER_CHAR)
        frame()

        inputPathSync()
        host.handleKeyDown(0, '1')
        frame()

        assertEquals("81", field().text, "the field keeps what was typed")
    }

    private fun target(): DOMNode = findNode(appRoot, TARGET_KEY) ?: error("target missing")

    /** The System portal sync `DsglScreenHost` runs before dispatching a press, with no paint after it. */
    private fun inputPathSync() {
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            appRoot,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
    }

    private fun contentSize(): String {
        val node = findNode(inspectorNode(), "content-size") as? TextNode ?: error("content-size readout missing")
        return node.text
    }

    /** What the readout should say, from the element's current layout. */
    private fun sizeFromLayout(): String {
        val target = findNode(appRoot, TARGET_KEY) ?: error("target missing")
        val width = target.bounds.width - target.padding.left - target.padding.right - target.border.left - target.border.right
        val height = target.bounds.height - target.padding.top - target.padding.bottom - target.border.top - target.border.bottom
        return "$width x $height"
    }

    private fun editPaddingLeft() {
        FocusManager.requestFocus(field())
        press(KeyCodes.END)
    }

    private fun type(char: Char) {
        host.handleKeyDown(0, char)
        frame()
    }

    private fun press(keyCode: Int, char: Char = NO_CHAR) {
        host.handleKeyDown(keyCode, char)
        frame()
    }

    /**
     * The order `DsglScreenHost.drawScreen` uses: the Application portal, which restyles in the application's scope
     * before anything else, then the System portal, then the application paint.
     */
    private fun frame() {
        portalTree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            appRoot,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
        host.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.paint(ctx)
        hoverChangeNextFrame?.let(StyleEngine::markPseudoStateChanged)
        hoverChangeNextFrame = null
        appTree.paint(ctx)
    }

    private fun inspectorNode(): DOMNode = host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing")

    private fun field(): SingleLineInputNode = findNode(inspectorNode(), FIELD) as? SingleLineInputNode ?: error("inspector field $FIELD missing")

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
        const val VIEWPORT_W: Int = 800
        const val VIEWPORT_H: Int = 600
        const val TARGET_KEY: String = "refresh-target"
        const val TARGET_PATH: String = "0/0"
        const val COLUMN_W: Int = 200
        const val TARGET_H: Int = 40
        const val FIELD: String = "padding-left"
        const val PADDING: Int = 8
        const val NO_CHAR: Char = '\u0000'
        const val ENTER_CHAR: Char = '\n'
    }
}
