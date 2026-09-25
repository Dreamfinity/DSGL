package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalRootNode
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.debug.DomainSurfaceDebugState
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.ApplicationPortalRootNode
import org.dreamfinity.dsgl.core.portal.DomainSurfaceDebugVisualization
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.toggleFloatingWindowDemo
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Pick mode across surfaces: the topmost surface under the cursor wins, and full-viewport mount nodes do not count.
 *
 * Every scenario has an application node covering the whole viewport, so a pick that goes wrong lands on it rather
 * than on nothing - and the assertions say which node was reached, by identity. Portal mount nodes (the portal root,
 * its tint, a modal root, the floating window and its panel host) are all viewport-sized: counted as hits, any one of
 * them would swallow every pick, which is what these tests pin down one by one.
 */
class InspectorSurfacePickTests {
    private val portalHosts = mutableListOf<ApplicationPortalHost>()
    private val appTrees = mutableListOf<DomTree>()

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        // Modals register key listeners on the EventBus; left behind, they leak into later suites.
        EventBus.run {
            appTrees.forEach { tree ->
                tree.clearRefs()
                tree.root.clearListenersDeep()
            }
        }
        portalHosts.forEach { it.clearRefs() }
        ModalPortalSessionStore.forgetPortal(HOST_KEY)
        DomainSurfaceDebugVisualization.setTestOverride(null)
        DomainSurfaceDebugState.resetAll()
    }

    @Test
    fun `a pick over an open modal selects the modal, not the application node behind it`() {
        val world = world(modal = true)
        val dialog = world.portalNode(DIALOG)
        val scene = world.scene()
        val viewState = InspectorViewState()

        assertTrue(performInspectorPick(scene, viewState, dialog.centerX(), dialog.centerY()))

        val selected = resolveInspectedPath(scene.trees(), viewState.selectedPath)
        assertSame(dialog, selected, "the modal is above the application root in input order, so it is picked")
        assertTrue(PORTAL_ROOT in viewState.expandedPaths, "and its surface is expanded so the row is visible")
        assertEquals(viewState.selectedPath, viewState.scrollTargetPath, "and the tree is asked to scroll to it")
    }

    @Test
    fun `a pick on the modal's backdrop selects the backdrop`() {
        // The backdrop is modal content - it is what makes a modal cover the page - so it must count as a hit even
        // though it is as large as the viewport. Only mount nodes are transparent, not large content.
        val world = world(modal = true)

        val picked = pickInspectedNode(world.trees(), 2, 2) ?: error("nothing picked")

        assertTrue(picked.path.startsWith(PORTAL_ROOT), "the backdrop belongs to the portal, got ${picked.path}")
        assertFalse(picked.node.isSurfaceScaffold, "and is content, not a mount node")
    }

    @Test
    fun `with nothing open in the portal, a pick reaches the application`() {
        val world = world()

        assertSame(world.appNode, pickInspectedNode(world.trees(), 50, 50)?.node, "an empty portal root is not a hit")
    }

    @Test
    fun `the portal's debug tint does not swallow a pick`() {
        DomainSurfaceDebugVisualization.setTestOverride(true)
        DomainSurfaceDebugState.applicationPortalTintEnabled = true
        val world = world()

        assertSame(world.appNode, pickInspectedNode(world.trees(), 50, 50)?.node)
    }

    @Test
    fun `the floating window is picked inside its panel and transparent outside it`() {
        val world = world(floatingWindow = true)
        val body = world.portalNode(FLOATING_BODY)
        val outsideX = VIEWPORT_W - 2
        val outsideY = VIEWPORT_H - 2
        assertFalse(body.bounds.contains(outsideX, outsideY), "seed: the corner is outside the floating panel")

        val inside = pickInspectedNode(world.trees(), body.centerX(), body.centerY()) ?: error("nothing picked")
        assertTrue(inside.path.startsWith(PORTAL_ROOT), "inside the panel the floating window is picked")

        assertSame(world.appNode, pickInspectedNode(world.trees(), outsideX, outsideY)?.node, "outside it, the page")
    }

    @Test
    fun `an empty modal root mounted above an open one does not hide it`() {
        // Two modal portals can be mounted at once, and the later one - hit-tested first - can be left with no
        // layers while focus is restored after its last modal closes. If a mount node ended the search of its surface
        // instead of being see-through, the open modal beneath it could never be picked.
        // (The floating window cannot cause this: it refuses to open while a modal is active.)
        val world = world()
        val portalRoot = ApplicationPortalRootNode()
        portalRoot.render(ctx, 0, 0, VIEWPORT_W, VIEWPORT_H)
        val open = ModalPortalRootNode(key = "tests.open.modal.root").applyParent(portalRoot)
        open.bounds = Rect(0, 0, VIEWPORT_W, VIEWPORT_H)
        val content = ContainerNode(stackLayout = false, key = "tests.open.modal.content").applyParent(open)
        content.bounds = Rect(CONTENT_AT, CONTENT_AT, DIALOG_SIZE, DIALOG_SIZE)
        ModalPortalRootNode(key = "tests.empty.modal.root")
            .applyParent(portalRoot)
            .bounds = Rect(0, 0, VIEWPORT_W, VIEWPORT_H)
        val trees = inspectedTrees(world.appTree.root, listOf(InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationPortal, portalRoot)))

        assertSame(content, pickInspectedNode(trees, content.centerX(), content.centerY())?.node)
    }

    @Test
    fun `a modal root left mounted with no layers does not swallow a pick`() {
        // A portal's modal root can stay mounted, empty, while focus is being restored after its last modal closes.
        val world = world()
        val portalRoot = ApplicationPortalRootNode()
        portalRoot.render(ctx, 0, 0, VIEWPORT_W, VIEWPORT_H)
        ModalPortalRootNode(key = "tests.empty.modal.root")
            .applyParent(portalRoot)
            .bounds = Rect(0, 0, VIEWPORT_W, VIEWPORT_H)
        val trees = inspectedTrees(world.appTree.root, listOf(InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationPortal, portalRoot)))

        assertSame(world.appNode, pickInspectedNode(trees, 50, 50)?.node)
    }

    @Test
    fun `hovering in pick mode reports the modal under the cursor`() {
        val world = world(modal = true)
        val dialog = world.portalNode(DIALOG)

        val hovered = hoveredPathAt(world.scene(), dialog.centerX(), dialog.centerY())

        assertSame(dialog, resolveInspectedPath(world.trees(), hovered), "hover follows the same rules as pick")
    }

    private inner class World(
        val appTree: DomTree,
        val portalHost: ApplicationPortalHost,
    ) {
        val appNode: DOMNode = findNode(appTree.root, APP_NODE) ?: error("app node missing")
        val portalRoot: DOMNode = portalHost.inspectableRoot ?: error("the application portal must offer its root")

        fun trees(): List<InspectedTree> = inspectedTrees(appTree.root, surfaces())

        fun scene(): InspectorScene =
            InspectorScene().apply {
                root = appTree.root
                surfaces = surfaces()
            }

        fun portalNode(key: String): DOMNode = findNode(portalRoot, key) ?: error("portal node $key missing")

        private fun surfaces() = listOf(InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationPortal, portalRoot))
    }

    private fun world(modal: Boolean = false, floatingWindow: Boolean = false): World {
        val appTree =
            ui {
                div({
                    key = APP_NODE
                    style = {
                        width = VIEWPORT_W.px
                        height = VIEWPORT_H.px
                    }
                })
                if (modal) {
                    val spec =
                        ModalSpec(key = "modal.basic") { _ ->
                            div({
                                key = DIALOG
                                style = {
                                    width = DIALOG_SIZE.px
                                    height = DIALOG_SIZE.px
                                }
                            })
                        }
                    modalPortal(modals = listOf(spec), key = HOST_KEY) {}
                }
            }
        appTree.render(ctx, VIEWPORT_W, VIEWPORT_H)
        appTrees += appTree
        val portalHost = ApplicationPortalHost().also { portalHosts += it }
        if (floatingWindow) portalHost.toggleFloatingWindowDemo(FLOATING_ANCHOR, FLOATING_ANCHOR)
        portalHost.render(ctx, VIEWPORT_W, VIEWPORT_H)
        return World(appTree, portalHost)
    }

    private fun DOMNode.centerX(): Int = bounds.x + bounds.width / 2

    private fun DOMNode.centerY(): Int = bounds.y + bounds.height / 2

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
        const val DIALOG_SIZE: Int = 60
        const val FLOATING_ANCHOR: Int = 10
        const val CONTENT_AT: Int = 100
        const val HOST_KEY: String = "tests.inspector.pick.portal"
        const val APP_NODE: String = "tests.inspector.pick.app"
        const val DIALOG: String = "tests.inspector.pick.dialog"
        const val FLOATING_BODY: String = "dsgl-application-f10-floating-window-body"
        const val PORTAL_ROOT: String = "application-portal:"
    }
}
