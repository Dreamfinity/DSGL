package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * An open modal's Components row, wired to its nodes in the application portal: revealing the row lands on the modal,
 * and selecting any of the modal's nodes selects the row. Runs on a real window, a real `modalPortal` and a real
 * `ApplicationPortalHost`, the path the inspector takes on screen.
 */
class InspectorModalComponentRowsTests {
    private lateinit var window: ModalWindow
    private lateinit var tree: DomTree
    private lateinit var portalHost: ApplicationPortalHost
    private lateinit var scene: InspectorScene

    @BeforeTest
    fun setUp() {
        FocusManager.clearFocus()
        window = ModalWindow()
        window.beginRenderBuild()
        tree =
            try {
                window.render()
            } finally {
                window.endRenderBuild()
            }
        window.commitRenderBuild()
        tree.render(ctx, VIEWPORT, VIEWPORT)
        portalHost = ApplicationPortalHost()
        portalHost.render(ctx, VIEWPORT, VIEWPORT)
        scene =
            InspectorScene().apply {
                hookRuntime = window.hookRuntime()
                root = tree.root
                surfaces = listOf(InspectedSurfaceRoot(portalHost.surface, portalRoot()))
            }
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        // The modal root carries the portal's key handler; it has to be cleared before the refs, whose detach forgets
        // the portal and with it the only way to reach that root.
        EventBus.run {
            ModalPortalSessionStore
                .portalSnapshots()
                .filter { it.portalKey == PORTAL }
                .forEach { it.root.clearListenersDeep() }
            tree.clearRefs()
            tree.root.clearListenersDeep()
            portalRoot().clearListenersDeep()
        }
        portalHost.clearRefs()
        ModalPortalSessionStore.forgetPortal(PORTAL)
    }

    @Test
    fun `revealing a modal's row selects its layer in the application portal`() {
        val viewState = InspectorViewState()

        revealComponentInElements(scene, viewState, modalRow())

        val path = viewState.selectedPath ?: error("nothing selected")
        assertTrue(path.startsWith("application-portal:"), "the modal lives in the portal, got $path")
        assertEquals(LAYER, resolveInspectedPath(scene.trees(), path)?.key)
        assertEquals(path, viewState.scrollTargetPath, "and the tree is asked to scroll to it")
        assertEquals(InspectorTab.Elements, viewState.activeTab)
    }

    @Test
    fun `selecting the modal's backdrop or dialog selects the modal's row`() {
        val row = modalRow()
        val portalRow = components().single { it.path == row.parentPath }

        listOf(LAYER, ModalPortalSessionStore.dialogKey(PORTAL, MODAL)).forEach { key ->
            val viewState = InspectorViewState()
            val node = findNode(portalRoot(), key) ?: error("node $key missing")
            val path = pathFromNode(portalRoot(), node, "application-portal:") ?: error("no path for $key")

            selectElementAndSyncComponent(scene, viewState, path)

            assertEquals(row.path, viewState.selectedComponentPath, "selecting $key")
            assertTrue(portalRow.path in viewState.componentExpandedPaths, "the portal row opens so the modal row shows")
        }
    }

    private fun modalRow(): ComponentSnapshot = components().single { it.label == "modal[$MODAL]" }

    private fun components(): List<ComponentSnapshot> =
        window
            .hookRuntime()
            .inspectComponentTree()
            .components

    private fun portalRoot(): DOMNode = portalHost.inspectableRoot ?: error("the application portal must offer its root")

    private fun findNode(node: DOMNode, key: String): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private class ModalWindow : DsglWindow() {
        override fun render(): DomTree =
            ui {
                div({ key = "tests.modal.rows.page" })
                modalPortal(modals = listOf(ModalSpec(key = MODAL) { _ -> div({ key = "$MODAL.body" }) }), key = PORTAL) {}
            }
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val VIEWPORT: Int = 800
        const val PORTAL: String = "tests.inspector.modal.rows"
        const val MODAL: String = "modal.rows"
        const val LAYER: String = "$PORTAL.modal.$MODAL.layer"
    }
}
