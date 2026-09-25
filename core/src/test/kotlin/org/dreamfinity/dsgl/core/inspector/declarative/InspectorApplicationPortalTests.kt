package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The reported bug: the inspector could not reach an open modal.
 *
 * Open modals are reparented into the Application portal root, a tree the inspector never saw. Everything here runs
 * on the real path - a real `modalPortal`, mounted by a real `ApplicationPortalHost`, browsed through a real
 * `SystemPortalHost` - because the defect lived in what the host handed the inspector, not in the inspector alone.
 */
class InspectorApplicationPortalTests {
    private lateinit var appTree: DomTree
    private lateinit var portalHost: ApplicationPortalHost
    private lateinit var host: SystemPortalHost

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        appTree =
            ui {
                div({ key = "app-content" })
                modalPortal(modals = listOf(ModalSpec(key = "modal.basic") { _ -> div({ key = DIALOG }) }), key = HOST_KEY) {
                    div({ key = "$HOST_KEY.content" })
                }
            }
        appTree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        portalHost = ApplicationPortalHost()
        portalHost.render(ctx, VIEWPORT_W, VIEWPORT_H)

        val controller = InspectorController()
        host = SystemPortalHost(controller)
        controller.toggle()
        frame()
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        // The modal registers key listeners on the EventBus; left behind, they leak into later suites - the known
        // cause of the modal keyboard suite's order-dependent failure.
        EventBus.run {
            appTree.clearRefs()
            appTree.root.clearListenersDeep()
        }
        portalHost.clearRefs()
        ModalPortalSessionStore.forgetPortal(HOST_KEY)
    }

    @Test
    fun `an open modal appears in the elements tree and can be selected`() {
        assertNotNull(inspectorNode("row:$PORTAL_ROOT"), "the application portal gets its own top-level row")
        assertEquals("[application-portal]", (inspectorNode("lbltxt:$PORTAL_ROOT") as TextNode).text)

        val dialog = findNode(portalRoot(), DIALOG) ?: error("seed: the modal must be mounted in the portal")
        val path = pathFromNode(portalRoot(), dialog, PORTAL_ROOT) ?: error("dialog not under the portal root")
        viewState().expandedPaths = viewState().expandedPaths + ancestorPathsToReveal(path)
        frame()

        click("lbl:$path")
        frame()

        assertEquals(path, viewState().selectedPath, "clicking the dialog's row selects it")
        assertNotNull(inspectorNode("margin-top"), "and the box model shows it")
        assertNotNull(inspectorNode("crumb:$PORTAL_ROOT"), "the breadcrumbs start at the portal root")
        assertNull(inspectorNode("crumb:"), "not at the application root")
    }

    @Test
    fun `down from the last application row steps into the portal`() {
        val lastAppRow = inspectedTreeRows(inspectedTrees(appTree.root, emptyList()), viewState().expandedPaths).last().path
        viewState().selectedPath = lastAppRow
        frame()

        host.handleKeyDown(KeyCodes.DOWN, '\u0000')

        assertEquals(PORTAL_ROOT, viewState().selectedPath, "keyboard stepping runs on into the other surfaces")
        assertEquals(PORTAL_ROOT, viewState().scrollTargetPath, "and asks the tree to scroll to the new row")
    }

    @Test
    fun `a surface changing shape rebuilds the inspector when the application layout did not`() {
        // Opening the floating window, or a modal mounting, changes the portal's children without moving the
        // application's layout revision - the only thing the inspector used to rebuild on.
        val scene = InspectorScene()
        val build =
            DomainHookRenderBuild(
                rootFactory = { ContainerNode(stackLayout = false, key = "shape-root") },
                styleScope = StyleApplicationScope.System,
                buildBlock = {},
            )
        build.rebuildIfDirty()
        val portal = ContainerNode(stackLayout = false, key = "shape-portal")
        val frame = frameWith(listOf(InspectedSurfaceRoot(portalHost.surface, portal)))

        updateInspectedScene(scene, build, frame)
        assertTrue(build.rebuildIfDirty(), "a surface appearing is a change")

        updateInspectedScene(scene, build, frame)
        assertFalse(build.rebuildIfDirty(), "nothing changed, so nothing to rebuild")

        ContainerNode(stackLayout = false, key = "shape-child").applyParent(portal)
        updateInspectedScene(scene, build, frame)
        assertTrue(build.rebuildIfDirty(), "a child mounting under a surface root is a change")
    }

    private fun frameWith(surfaces: List<InspectedSurfaceRoot>): SystemPortalFrameContext =
        SystemPortalFrameContext(
            inspectedRoot = appTree.root,
            inspectedLayoutRevision = 1L,
            inspectedHookOwner = null,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
            inspectedSurfaces = surfaces,
        )

    private fun frame() {
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            appTree.root,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
            inspectedSurfaces = listOf(InspectedSurfaceRoot(portalHost.surface, portalRoot())),
        )
        host.render(ctx, VIEWPORT_W, VIEWPORT_H)
        host.paint(ctx)
    }

    private fun portalRoot(): DOMNode = portalHost.inspectableRoot ?: error("the application portal must offer its root")

    private fun viewState(): InspectorViewState = host.debugInspectorViewState()

    private fun inspectorNode(key: String): DOMNode? = findNode(host.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing"), key)

    private fun click(key: String) {
        val node = inspectorNode(key) ?: error("inspector node $key missing")
        EventBus.post(
            MouseClickEvent(node.bounds.x + 1, node.bounds.y + 1, MouseButton.LEFT).apply { target = node },
        )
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
        const val VIEWPORT_W: Int = 800
        const val VIEWPORT_H: Int = 600
        const val HOST_KEY: String = "tests.inspector.application.portal"
        const val DIALOG: String = "tests.inspector.dialog"
        const val PORTAL_ROOT: String = "application-portal:"
    }
}
