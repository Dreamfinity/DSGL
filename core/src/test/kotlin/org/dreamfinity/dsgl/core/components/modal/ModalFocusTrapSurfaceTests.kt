package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.input
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.DomainSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.isOnSurfaceAbove
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A modal's focus trap keeps focus from wandering to what the modal covers - and only that.
 *
 * A trapping modal clears, on every frame, focus the page it covers holds - it never moves focus into itself (`E2-26`).
 * Before `E2-20` it pulled focus into its dialog from anywhere, including a surface above the application's, such as an
 * inspector field: the field lost focus every frame, so the inspector could not edit anything while such a modal was
 * open. Opening and closing a modal leave such a field alone too.
 *
 * Driven through a real `SystemPortalHost` with the inspector open, and a real `ApplicationPortalHost` holding the
 * modal, rendered in the order a screen renders them.
 */
class ModalFocusTrapSurfaceTests {
    private val trees = mutableListOf<DomTree>()
    private lateinit var portalHost: ApplicationPortalHost
    private lateinit var systemHost: SystemPortalHost

    @BeforeTest
    fun setUp() {
        // Focus and overrides are process-global; another suite can leave either behind.
        FocusManager.clearFocus()
        portalHost = ApplicationPortalHost()
        val controller = InspectorController()
        systemHost = SystemPortalHost(controller)
        controller.toggle()
        systemHost.debugInspectorViewState().selectedPath = SELECTED_PATH
    }

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        // Three tests point the process-wide fallback root at their page, as a screen does; leave it at nothing.
        FocusManager.setFallbackFocusRoot(ContainerNode(stackLayout = false, key = "focus.trap.after"))
        StyleEngine.clearAllInspectorOverrides()
        EventBus.run {
            trees.forEach { tree ->
                tree.clearRefs()
                tree.root.clearListenersDeep()
            }
            SystemPortalEntryId.entries.forEach { id -> systemHost.debugEntryNode(id)?.clearListenersDeep() }
        }
        portalHost.clearRefs()
        ModalPortalSessionStore.forgetPortal(PORTAL)
    }

    @Test
    fun `a modal does not take focus back from an inspector field`() {
        val tree = pageWithModal()
        frame(tree)
        assertNull(FocusManager.focusedNode(), "seed: the modal focused nothing when it opened")
        val field = inspectorField()

        FocusManager.requestFocus(field)
        // A screen commits the Application portal more than once a draw.
        frame(tree)
        frame(tree)

        assertSame(field, FocusManager.focusedNode(), "the inspector sits above the modal; its field keeps focus")
    }

    @Test
    fun `a key typed into an inspector field stays on the system portal`() {
        // Why the anchor's own key trap needs no change: it sees only keys that reach the application trees, and a key
        // aimed at a node in the System tree is consumed there.
        val tree = pageWithModal()
        frame(tree)
        val field = inspectorField()
        FocusManager.requestFocus(field)

        assertTrue(systemHost.handleKeyDown(KeyCodes.A, 'a'), "the System portal consumes the key")
        frame(tree)

        assertSame(field, FocusManager.focusedNode(), "and the field keeps focus")
    }

    @Test
    fun `a trapping modal clears focus left on the page behind it`() {
        // The behaviour the trap exists for must survive the exception for higher surfaces.
        val tree = pageWithModal()
        frame(tree)

        FocusManager.requestFocus(pageInput(tree))
        frame(tree)

        assertNull(FocusManager.focusedNode(), "focus on the covered page is cleared, not moved into the modal")
    }

    @Test
    fun `an opening modal leaves an inspector field focused`() {
        val tree = pageWithModal()
        tree.render(ctx, WIDTH, HEIGHT)
        systemFrame(tree)
        val field = inspectorField()
        FocusManager.requestFocus(field)

        portalHost.render(ctx, WIDTH, HEIGHT)

        assertSame(field, FocusManager.focusedNode(), "the inspector sits above the modal; opening it takes nothing")
    }

    @Test
    fun `closing a modal leaves an inspector field focused`() {
        // The modal opened over a focused page field, so closing it would give that field focus back - but the user
        // has moved on to the inspector since.
        val tree = pageWithModal(modals = emptyList())
        FocusManager.setFallbackFocusRoot(tree.root) // as the screen does, so a restore can find the page field
        frame(tree)
        FocusManager.requestFocus(pageInput(tree))
        reconcile(tree, pageWithModal())
        frame(tree)
        val field = inspectorField()
        FocusManager.requestFocus(field)

        reconcile(tree, pageWithModal(modals = emptyList()))
        frame(tree)
        frame(tree)

        assertSame(field, FocusManager.focusedNode())
    }

    @Test
    fun `a modal opened over an inspector field does not give it focus back on closing`() {
        // Focus is given back by key. A remembered inspector field would be looked up on the page, where a node that
        // happens to share its key - here a page field keyed like the box-model field - would take the focus.
        val tree = pageWithModal(modals = emptyList(), twinKey = INSPECTOR_FIELD)
        FocusManager.setFallbackFocusRoot(tree.root)
        frame(tree)
        FocusManager.requestFocus(inspectorField())
        reconcile(tree, pageWithModal(modals = listOf(inputModal(trapFocus = false)), twinKey = INSPECTOR_FIELD))
        frame(tree)
        val page = pageInput(tree)
        FocusManager.requestFocus(page)

        reconcile(tree, pageWithModal(modals = emptyList(), twinKey = INSPECTOR_FIELD))
        frame(tree)
        frame(tree)

        assertSame(page, FocusManager.focusedNode(), "nothing was remembered, so nothing is restored")
    }

    @Test
    fun `closing a stacked modal leaves an inspector field focused`() {
        // The lower modal's input was focused when the upper one opened; closing the upper one would give it back.
        val lower = inputModal()
        val upper = ModalSpec(key = "modal.upper") { _ -> input(InputType.Text(value = ""), { key = "focus.trap.upper.input" }) }
        val tree = pageWithModal(modals = listOf(lower))
        FocusManager.setFallbackFocusRoot(tree.root)
        frame(tree)
        FocusManager.requestFocus(portalHost.modalPortal.debugFindNodeByKey(MODAL_INPUT) ?: error("modal input missing"))
        reconcile(tree, pageWithModal(modals = listOf(lower, upper)))
        frame(tree)
        val field = inspectorField()
        FocusManager.requestFocus(field)

        reconcile(tree, pageWithModal(modals = listOf(lower)))
        frame(tree)
        frame(tree)

        assertSame(field, FocusManager.focusedNode())
    }

    @Test
    fun `only a surface that receives input before the given one counts as above it`() {
        val applicationPortal = ScreenDomainSurfaces.ApplicationPortal

        assertTrue(nodeUnder(ScreenDomainSurfaces.DebugRoot).isOnSurfaceAbove(applicationPortal))
        assertTrue(nodeUnder(ScreenDomainSurfaces.SystemPortal).isOnSurfaceAbove(applicationPortal))
        assertFalse(nodeUnder(applicationPortal).isOnSurfaceAbove(applicationPortal), "a surface is not above itself")
        assertFalse(nodeUnder(ScreenDomainSurfaces.ApplicationRoot).isOnSurfaceAbove(applicationPortal))
        assertFalse(PlainNode("detached").isOnSurfaceAbove(applicationPortal), "a tree no surface root claims")
    }

    private fun pageWithModal(modals: List<ModalSpec> = listOf(inputModal()), twinKey: String? = null): DomTree =
        ui {
            modalPortal(modals = modals, key = PORTAL) {
                input(InputType.Text(value = ""), { key = PAGE_INPUT })
                if (twinKey != null) input(InputType.Text(value = ""), { key = twinKey })
            }
        }.also { trees += it }

    private fun inputModal(trapFocus: Boolean = true): ModalSpec =
        ModalSpec(key = "modal.trap", trapFocus = trapFocus) { _ ->
            input(InputType.Text(value = ""), { key = MODAL_INPUT })
        }

    private fun reconcile(tree: DomTree, next: DomTree) {
        val result = tree.reconcileWith(next)
        EventBus.run { result.detachedRoots.forEach { it.clearListenersDeep() } }
    }

    private fun frame(tree: DomTree) {
        tree.render(ctx, WIDTH, HEIGHT)
        portalHost.render(ctx, WIDTH, HEIGHT)
        systemFrame(tree)
    }

    private fun systemFrame(tree: DomTree) {
        systemHost.onInputFrame(WIDTH, HEIGHT)
        systemHost.syncFrame(
            tree.root,
            inspectedLayoutRevision = 1L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
        systemHost.render(ctx, WIDTH, HEIGHT)
        systemHost.paint(ctx)
    }

    private fun inspectorField(): DOMNode {
        val inspector = systemHost.debugEntryNode(SystemPortalEntryId.Inspector) ?: error("inspector entry missing")
        return findNode(inspector, INSPECTOR_FIELD) ?: error("inspector field $INSPECTOR_FIELD missing")
    }

    private fun pageInput(tree: DomTree): DOMNode = findNode(tree.root, PAGE_INPUT) ?: error("page input missing")

    private fun findNode(node: DOMNode, key: String): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private fun nodeUnder(surface: ScreenDomainSurface): DOMNode {
        val root = SurfaceRootNode(surface)
        val middle = PlainNode("middle").applyParent(root)
        return PlainNode("leaf").applyParent(middle)
    }

    private class SurfaceRootNode(
        override val surface: ScreenDomainSurface,
    ) : DOMNode("surface-root"),
        DomainSurfaceRoot

    private class PlainNode(
        key: Any,
    ) : DOMNode(key)

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val WIDTH: Int = 800
        const val HEIGHT: Int = 600
        const val PORTAL: String = "focus.trap.portal"
        const val PAGE_INPUT: String = "focus.trap.page.input"
        const val MODAL_INPUT: String = "focus.trap.modal.input"
        const val INSPECTOR_FIELD: String = "margin-top"
        const val SELECTED_PATH: String = "0"
    }
}
