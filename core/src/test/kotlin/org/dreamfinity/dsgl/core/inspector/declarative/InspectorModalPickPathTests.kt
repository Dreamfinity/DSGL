package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A pick with a modal open, driven through the real input path rather than the pick helpers.
 *
 * Presses go through [ScreenDomainSurfaces.firstInputConsumer] - the priority walk the screen host uses - across a
 * real `SystemPortalHost` and a real `ApplicationPortalHost` holding a real `modalPortal`. The System portal is asked
 * first, so an armed pick is consumed there and the modal's backdrop never sees it. The control case shows the same
 * click dismissing the modal when no pick is armed.
 */
class InspectorModalPickPathTests {
    private lateinit var appTree: DomTree
    private lateinit var portalHost: ApplicationPortalHost
    private lateinit var host: SystemPortalHost
    private var hideCount = 0

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        hideCount = 0
        val modal =
            ModalSpec(key = "modal.pick", onHide = { hideCount++ }) { _ ->
                div({
                    key = DIALOG
                    style = {
                        width = DIALOG_W.px
                        height = DIALOG_H.px
                    }
                })
            }
        appTree =
            ui {
                // Enough rows that the Elements tree scrolls, so the portal rows - always listed last - start out of view.
                repeat(APP_ROWS) { index -> div({ key = "tests.pick.path.row.$index" }) }
                modalPortal(modals = listOf(modal), key = HOST_KEY) {}
            }
        portalHost = ApplicationPortalHost()
        val controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        EventBus.run {
            appTree.clearRefs()
            appTree.root.clearListenersDeep()
        }
        portalHost.clearRefs()
        ModalPortalSessionStore.forgetPortal(HOST_KEY)
    }

    @Test
    fun `without a pick, a click on the backdrop reaches the modal and dismisses it`() {
        // The control: it shows the backdrop click below is one the modal would act on. The modal dismisses on the
        // release that follows a press outside its dialog.
        assertEquals(ScreenDomainSurfaces.ApplicationPortal, press(BACKDROP_X, BACKDROP_Y))
        assertEquals(ScreenDomainSurfaces.ApplicationPortal, release(BACKDROP_X, BACKDROP_Y))
        assertEquals(1, hideCount)
    }

    @Test
    fun `a pick on the backdrop is consumed by the inspector, selects the backdrop and leaves the modal open`() {
        viewState().pickActive = true

        assertEquals(ScreenDomainSurfaces.SystemPortal, press(BACKDROP_X, BACKDROP_Y), "the pick press")
        assertEquals(ScreenDomainSurfaces.SystemPortal, release(BACKDROP_X, BACKDROP_Y), "and its release")

        assertEquals(0, hideCount, "the modal was not dismissed")
        val selected = resolveInspectedPath(trees(), viewState().selectedPath) ?: error("nothing selected")
        assertEquals("$HOST_KEY.modal.modal.pick.layer", selected.key, "the backdrop is the modal's layer")
    }

    @Test
    fun `a pick on the dialog selects the dialog`() {
        val dialog = findNode(portalRoot(), DIALOG) ?: error("seed: the modal must be mounted")
        val x = dialog.bounds.x + dialog.bounds.width / 2
        val y = dialog.bounds.y + dialog.bounds.height / 2
        assertFalse(inspectorPanelBounds().contains(x, y), "seed: the dialog must be clear of the inspector panel")
        viewState().pickActive = true

        assertEquals(ScreenDomainSurfaces.SystemPortal, press(x, y))
        release(x, y)

        assertSame(dialog, resolveInspectedPath(trees(), viewState().selectedPath))
        assertEquals(0, hideCount)
    }

    @Test
    fun `a pick into the portal scrolls the elements tree to the picked row`() {
        viewState().pickActive = true
        press(BACKDROP_X, BACKDROP_Y)
        release(BACKDROP_X, BACKDROP_Y)
        val path = viewState().selectedPath ?: error("nothing picked")

        // One frame builds the newly expanded row; the next can scroll to it.
        frame()
        frame()

        val pane = inspectorNode("dsgl-inspector-tree-pane") ?: error("tree pane missing")
        val row = inspectorNode("row:$path") ?: error("the picked row was not built")
        val viewport = pane.scrollContainerState().viewportRect
        assertTrue(pane.scrollContainerState().scrollY > 0, "seed: the row starts below the fold, so the tree scrolls")
        assertTrue(
            row.bounds.y >= viewport.y && row.bounds.y + row.bounds.height <= viewport.y + viewport.height,
            "row ${row.bounds} is inside the tree's viewport $viewport",
        )
    }

    @Test
    fun `a selection that moves on before the row is built cancels the scroll`() {
        viewState().pickActive = true
        press(BACKDROP_X, BACKDROP_Y)
        release(BACKDROP_X, BACKDROP_Y)
        // The user selects the application root before the picked row has been built and scrolled to.
        viewState().selectedPath = ""

        frame()
        frame()

        val pane = inspectorNode("dsgl-inspector-tree-pane") ?: error("tree pane missing")
        assertEquals(0, pane.scrollContainerState().scrollY, "the tree does not jump to the abandoned pick")
        assertEquals(null, viewState().scrollTargetPath)
    }

    private fun press(x: Int, y: Int): ScreenDomainSurface? {
        syncSystemPortal()
        return ScreenDomainSurfaces.firstInputConsumer({ surface ->
            when (surface) {
                ScreenDomainSurfaces.SystemPortal -> host.handleMouseDown(x, y, MouseButton.LEFT)
                ScreenDomainSurfaces.ApplicationPortal -> portalHost.handleMouseDown(x, y, MouseButton.LEFT)
                else -> false
            }
        })
    }

    private fun release(x: Int, y: Int): ScreenDomainSurface? {
        syncSystemPortal()
        return ScreenDomainSurfaces.firstInputConsumer({ surface ->
            when (surface) {
                ScreenDomainSurfaces.SystemPortal -> host.handleMouseUp(x, y, MouseButton.LEFT)
                ScreenDomainSurfaces.ApplicationPortal -> portalHost.handleMouseUp(x, y, MouseButton.LEFT)
                else -> false
            }
        })
    }

    private fun frame() {
        appTree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        portalHost.render(ctx, VIEWPORT_W, VIEWPORT_H)
        syncSystemPortal()
        host.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.paint(ctx)
    }

    /** The screen host re-syncs the System portal before every input event as well as every frame. */
    private fun syncSystemPortal() {
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            appTree.root,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
            inspectedSurfaces = listOf(InspectedSurfaceRoot(portalHost.surface, portalRoot())),
        )
    }

    private fun trees(): List<InspectedTree> = inspectedTrees(appTree.root, listOf(InspectedSurfaceRoot(portalHost.surface, portalRoot())))

    private fun portalRoot(): DOMNode = portalHost.inspectableRoot ?: error("the application portal must offer its root")

    private fun viewState(): InspectorViewState = host.debugInspectorViewState()

    private fun inspectorPanelBounds() = inspectorNode("dsgl-inspector-hook-root")?.bounds ?: error("inspector body missing")

    private fun inspectorNode(key: String): DOMNode? = findNode(host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing"), key)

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
        const val VIEWPORT_W: Int = 1600
        const val VIEWPORT_H: Int = 1200
        const val APP_ROWS: Int = 40
        const val DIALOG_W: Int = 200
        const val DIALOG_H: Int = 100
        const val BACKDROP_X: Int = 1500
        const val BACKDROP_Y: Int = 1100
        const val HOST_KEY: String = "tests.inspector.pick.path"
        const val DIALOG: String = "tests.inspector.pick.path.dialog"
    }
}
