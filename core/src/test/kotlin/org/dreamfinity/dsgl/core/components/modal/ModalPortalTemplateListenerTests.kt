package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * What happens to a modal portal's Escape handler once the portal is forgotten.
 *
 * Each build of a `modalPortal` makes a new modal root - the portal's template - carrying the same Escape handler as the
 * portal's anchor: a closure over the open modals, which cancels Escape while one is open. EventBus never frees a node
 * by itself, so a template dropped still registered keeps cancelling every Escape posted without a target. Screens only
 * post targeted keys, so in production this was a leak of dead closures; in tests it cancelled other suites' Escapes.
 */
class ModalPortalTemplateListenerTests {
    private val trees = mutableListOf<DomTree>()
    private val portalHosts = mutableListOf<ApplicationPortalHost>()

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        EventBus.run {
            trees.forEach { tree ->
                tree.clearRefs()
                tree.root.clearListenersDeep()
            }
        }
        portalHosts.forEach { it.clearRefs() }
        listOf(FORGET, UNMOUNT, MOUNTED).forEach(ModalPortalSessionStore::forgetPortal)
    }

    @Test
    fun `forgetting an unmounted portal releases its escape handler`() {
        val tree = portalTree(FORGET)
        tree.render(ctx, WIDTH, HEIGHT)
        // The anchor carries the same handler; only the template's is under test.
        EventBus.run { tree.root.clearListenersDeep() }
        assertTrue(escapeIsCancelled(), "seed: the open modal's root cancels an Escape with nothing focused")

        tree.clearRefs()

        assertFalse(escapeIsCancelled(), "detaching the anchor's ref forgot the portal, and with it the root's handler")
    }

    @Test
    fun `unmounting a portal releases its escape handler`() {
        // The path a screen takes: the next build no longer has the portal, the reconcile detaches its anchor, and
        // committing refs forgets the portal.
        val current = portalTree(UNMOUNT)
        current.render(ctx, WIDTH, HEIGHT)
        assertTrue(escapeIsCancelled(), "seed: the open modal cancels an Escape with nothing focused")
        val without = ui { div({ key = "$UNMOUNT.replacement" }) }
        trees += without

        val result = current.reconcileWith(without)
        EventBus.run { result.detachedRoots.forEach { it.clearListenersDeep() } }
        current.render(ctx, WIDTH, HEIGHT)

        assertFalse(escapeIsCancelled())
    }

    @Test
    fun `forgetting a mounted portal leaves its live modal root to the portal host`() {
        // A mounted root is the modal's live tree. Clearing it on forget would leave it dead for good, since a node
        // registers its handler bridge only once; the host clears it when it lets go of the entry.
        val tree = portalTree(MOUNTED)
        val portalHost = ApplicationPortalHost().also { portalHosts += it }
        tree.render(ctx, WIDTH, HEIGHT)
        portalHost.render(ctx, WIDTH, HEIGHT)
        val root =
            ModalPortalSessionStore
                .portalSnapshots()
                .single { it.portalKey == MOUNTED }
                .root
        assertNotNull(root.parent, "seed: the modal root is mounted")

        ModalPortalSessionStore.forgetPortal(MOUNTED)
        assertTrue(EventBus.hasInputListeners(root), "forgetting the portal does not clear its live root")

        portalHost.render(ctx, WIDTH, HEIGHT)
        assertFalse(EventBus.hasInputListeners(root), "the host clears it when it unregisters the entry")
    }

    private fun portalTree(portalKey: String): DomTree =
        ui {
            modalPortal(modals = listOf(ModalSpec(key = "modal.open") { _ -> }), key = portalKey) {
                div({ key = "$portalKey.content" })
            }
        }.also { trees += it }

    private fun escapeIsCancelled(): Boolean {
        FocusManager.clearFocus()
        val event = KeyboardKeyDownEvent('\u0000', KeyCodes.ESCAPE)
        EventBus.post(event)
        return event.cancelled
    }

    private val ctx: UiMeasureContext =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    private companion object {
        const val WIDTH: Int = 320
        const val HEIGHT: Int = 180
        const val FORGET: String = "tests.modal.template.forget"
        const val UNMOUNT: String = "tests.modal.template.unmount"
        const val MOUNTED: String = "tests.modal.template.mounted"
    }
}
