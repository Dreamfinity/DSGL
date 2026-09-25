package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.internal.modalLifecycleKey
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.UiComponent
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.useEffect
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.render.RenderCommand
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Each open modal is its own component, `modal[<key>]`, grouped under `modalPortal[<portal key>]`.
 *
 * The frame covers the modal's layer, so the backdrop, the dialog and everything the content builds belong to it - and
 * so do the hooks the content calls. The portal's own content, built before the modals, stays outside them. The
 * portal's frame is parented at the nearest real component, never at an inferred frame, so a modal's identity does not
 * move with whatever the page happened to render.
 */
class ModalPortalComponentFrameTests {
    private val trees = mutableListOf<DomTree>()
    private val portalHosts = mutableListOf<ApplicationPortalHost>()

    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        // A portal's modal root carries the portal's key handler too, and forgetting the portal does not unregister
        // it. Left behind with a modal open, it cancels a later suite's Escape. Cleared first: detaching the trees'
        // refs forgets the portal, and with it the only way to reach that root.
        EventBus.run {
            ModalPortalSessionStore
                .portalSnapshots()
                .filter { it.portalKey == PORTAL || it.portalKey == OTHER_PORTAL }
                .forEach { it.root.clearListenersDeep() }
            trees.forEach { tree ->
                tree.clearRefs()
                tree.root.clearListenersDeep()
            }
            portalHosts.forEach { host -> host.inspectableRoot?.clearListenersDeep() }
        }
        portalHosts.forEach { it.clearRefs() }
        ModalPortalSessionStore.forgetPortal(PORTAL)
        ModalPortalSessionStore.forgetPortal(OTHER_PORTAL)
        pendingCounts.clear()
        seenCounts.clear()
        effectRuns.clear()
        effectCleanups.clear()
    }

    @Test
    fun `each open modal is its own component, grouped under its portal`() {
        val window = ModalWindow(listOf(counterModal("modal.a"), counterModal("modal.b")))
        render(window)

        val components = window.components()
        val portal = components.single { it.label == "modalPortal[$PORTAL]" }
        assertEquals(components.root().path, portal.parentPath, "the portal row sits under the component that opened it")
        assertEquals(
            listOf("modal[modal.a]", "modal[modal.b]"),
            components.filter { it.parentPath == portal.path }.map { it.label },
            "one row per open modal, in stacking order",
        )
    }

    @Test
    fun `no portal component while no modal is open`() {
        val window = ModalWindow(emptyList())
        render(window)

        assertFalse(window.components().any { it.label.startsWith("modalPortal") })
    }

    @Test
    fun `a modal owns its backdrop, dialog and content, and the portal's own content stays with its caller`() {
        val window = ModalWindow(listOf(counterModal("modal.a")))
        val tree = render(window)
        val portalRoot = mount()
        val components = window.components()
        val modal = components.single { it.label == "modal[modal.a]" }.instanceId
        val root = components.root().instanceId

        assertEquals(modal, node(portalRoot, "$PORTAL.modal.modal.a.layer").ownerComponent, "the backdrop")
        assertEquals(modal, node(portalRoot, ModalPortalSessionStore.dialogKey(PORTAL, "modal.a")).ownerComponent)
        assertEquals(modal, node(portalRoot, "modal.a.body").ownerComponent, "what the content builds")
        assertEquals(root, node(tree.root, "$PORTAL.content").ownerComponent, "the portal's own content")
        assertEquals(root, node(portalRoot, modalLifecycleKey(PORTAL)).ownerComponent, "the portal's lifecycle node")
    }

    @Test
    fun `hooks in the portal's own content stay outside the modal components`() {
        // At a window root that content's hooks resolve as they always have - through inference, into a
        // `ModalPortal` row - and none of them may land in a frame this portal opens.
        val window = ModalWindow(listOf(counterModal("modal.a")), contentHook = true)
        render(window)

        val components = window.components()
        val owner = components.single { component -> component.hooks.any { it.name == "portalContentCount" } }
        assertFalse(owner.label.startsWith("modal[") || owner.label.startsWith("modalPortal["), "landed in ${owner.label}")
        val portal = components.single { it.label == "modalPortal[$PORTAL]" }
        assertEquals(components.root().path, portal.parentPath, "and the portal row still sits under the root")
    }

    @Test
    fun `a modal keeps its state when the portal's own content starts or stops calling a hook`() {
        // Inferred frames exist only while a hook resolves. Were the portal's frame parented under one, the modal's
        // identity - and its state and effects - would flip with whatever the page happened to render.
        val window = ModalWindow(listOf(counterModal("modal.a", withEffect = true)), contentHook = false)
        render(window)
        pendingCounts["modal.a"] = 4
        render(window)
        val id =
            window
                .components()
                .single { it.label == "modal[modal.a]" }
                .instanceId

        window.contentHook = true
        render(window)
        assertEquals(4, seenCounts["modal.a"], "state kept when the content starts calling a hook")
        assertEquals(
            id,
            window
                .components()
                .single { it.label == "modal[modal.a]" }
                .instanceId,
        )

        window.contentHook = false
        render(window)
        assertEquals(4, seenCounts["modal.a"], "and when it stops")
        assertEquals(1, effectRuns["modal.a"], "the modal's effect ran once, and never re-ran")
        assertEquals(0, effectCleanups["modal.a"] ?: 0)
    }

    @Test
    fun `a modal keeps its state when the modal below it closes`() {
        val window = ModalWindow(listOf(counterModal("modal.a"), counterModal("modal.b")))
        render(window)
        pendingCounts["modal.b"] = 5
        render(window)

        window.modals = listOf(counterModal("modal.b"))
        render(window)

        assertEquals(5, seenCounts["modal.b"], "state follows the modal's key, not its position")
    }

    @Test
    fun `two modals may use the same hook name and keep separate state`() {
        // The opener is a component here, as in the cookbook: without a frame per modal, both modals' `count` would
        // land in the opener's frame and collide.
        val window = ComponentOpenerWindow(listOf(counterModal("modal.a"), counterModal("modal.b")))
        render(window)
        pendingCounts["modal.a"] = 3
        render(window)
        render(window)

        assertEquals(3, seenCounts["modal.a"])
        assertEquals(0, seenCounts["modal.b"])
    }

    @Test
    fun `the portal's component parents under the component really rendering, not a finished helper`() {
        // A hook-using helper that is not a component leaves an inferred frame behind when it returns. The portal's
        // frame must not be parented under it, and must land in the same place on every render.
        val window = HelperWindow()
        render(window)
        val firstParent =
            window
                .components()
                .single { it.label == "modalPortal[$PORTAL]" }
                .parentPath
        render(window)
        val components = window.components()
        val portal = components.single { it.label == "modalPortal[$PORTAL]" }

        assertEquals(components.root().path, portal.parentPath, "parented at the nearest real component, the root")
        assertEquals(firstParent, portal.parentPath, "and stable across renders")
    }

    @Test
    fun `a helper's hooks before and after its modal portal stay in one component`() {
        // The portal lifts the helper's inferred frame off the stack while its modals render, and must put the same
        // frame back: a hook after the portal belongs to the helper as much as the one before it.
        val window = BracketingHelperWindow()
        render(window)
        render(window)

        val owners = window.components().filter { component -> component.hooks.any { it.name == "before" || it.name == "after" } }
        assertEquals(1, owners.size, "one component holds both, got ${owners.map { it.label }}")
        assertEquals(
            setOf("before", "after"),
            owners
                .single()
                .hooks
                .map { it.name }
                .toSet(),
        )
    }

    @Test
    fun `two portals may each open a modal with the same key`() {
        val window = TwoPortalsWindow()
        render(window)

        val rows = window.components().filter { it.label == "modal[shared]" }
        assertEquals(2, rows.size)
        assertNotEquals(rows[0].parentPath, rows[1].parentPath)
    }

    @Test
    fun `an owner-less tree still opens its modals`() {
        val tree = ui { modalPortal(modals = listOf(ModalSpec(key = "modal.a") { _ -> div({ key = "modal.a.body" }) }), key = PORTAL) {} }
        trees += tree
        tree.render(ctx, VIEWPORT, VIEWPORT)
        val portalRoot = mount()

        assertNull(node(portalRoot, "$PORTAL.modal.modal.a.layer").ownerComponent)
    }

    @Test
    fun `duplicate open modal keys fail clearly`() {
        val window = ModalWindow(listOf(counterModal("modal.a"), counterModal("modal.a")))
        val withOwner = assertFailsWith<IllegalArgumentException> { render(window) }
        val ownerLess =
            assertFailsWith<IllegalArgumentException> {
                ui { modalPortal(modals = List(2) { ModalSpec(key = "modal.a") { _ -> } }, key = PORTAL) {} }
            }

        listOf(withOwner, ownerLess).forEach { error ->
            val message = error.message.orEmpty()
            assertTrue(PORTAL in message && "modal.a" in message, message)
        }
    }

    private fun render(window: DsglWindow): DomTree {
        window.beginRenderBuild()
        val tree =
            try {
                window.render()
            } catch (error: Throwable) {
                window.endRenderBuild()
                window.discardRenderBuild()
                throw error
            }
        window.endRenderBuild()
        window.commitRenderBuild()
        trees += tree
        tree.render(ctx, VIEWPORT, VIEWPORT)
        return tree
    }

    /** Mounts the open modals the way the screen does, and returns the application portal root holding them. */
    private fun mount(): DOMNode {
        val host = ApplicationPortalHost().also { portalHosts += it }
        host.render(ctx, VIEWPORT, VIEWPORT)
        return host.inspectableRoot ?: error("the application portal must offer its root")
    }

    private fun DsglWindow.components(): List<ComponentSnapshot> = hookRuntime().inspectComponentTree().components

    private fun List<ComponentSnapshot>.root(): ComponentSnapshot = single { it.depth == 0 }

    private fun node(root: DOMNode, key: String): DOMNode = findNode(root, key) ?: error("node $key missing")

    private fun findNode(node: DOMNode, key: String): DOMNode? {
        if (node.key == key) return node
        return node.children.firstNotNullOfOrNull { findNode(it, key) }
    }

    private class ModalWindow(
        var modals: List<ModalSpec>,
        var contentHook: Boolean = false,
    ) : DsglWindow() {
        override fun render(): DomTree =
            ui {
                modalPortal(modals = modals, key = PORTAL) {
                    if (contentHook) {
                        val portalContentCount by useState(0)
                        div({ key = "portal.content.$portalContentCount" })
                    }
                }
            }
    }

    private class ComponentOpenerWindow(
        val modals: List<ModalSpec>,
    ) : DsglWindow() {
        override fun render(): DomTree = ui { modalOpener(modals) }
    }

    private class HelperWindow : DsglWindow() {
        override fun render(): DomTree =
            ui {
                modalPortal(modals = listOf(counterModal("modal.a")), key = PORTAL) {
                    hookUsingHelper()
                }
            }
    }

    private class BracketingHelperWindow : DsglWindow() {
        override fun render(): DomTree = ui { bracketingHelper() }
    }

    private class TwoPortalsWindow : DsglWindow() {
        override fun render(): DomTree =
            ui {
                modalPortal(modals = listOf(ModalSpec(key = "shared") { _ -> }), key = PORTAL) {}
                modalPortal(modals = listOf(ModalSpec(key = "shared") { _ -> }), key = OTHER_PORTAL) {}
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
        const val PORTAL: String = "tests.modal.frames"
        const val OTHER_PORTAL: String = "tests.modal.frames.other"
    }
}

private val pendingCounts = HashMap<String, Int>()
private val seenCounts = HashMap<String, Int>()
private val effectRuns = HashMap<String, Int>()
private val effectCleanups = HashMap<String, Int>()

/** A modal whose content keeps a counter under the same hook name as every other modal built here. */
private fun counterModal(key: String, withEffect: Boolean = false): ModalSpec =
    ModalSpec(key = key) { _ ->
        var count by useState(0)
        pendingCounts.remove(key)?.let { count = it }
        seenCounts[key] = count
        if (withEffect) {
            useEffect(Unit) {
                effectRuns[key] = (effectRuns[key] ?: 0) + 1
                onDispose { effectCleanups[key] = (effectCleanups[key] ?: 0) + 1 }
            }
        }
        div({ this.key = "$key.body" })
    }

@UiComponent
private fun UiScope.modalOpener(modals: List<ModalSpec>) {
    modalPortal(modals = modals, key = "tests.modal.frames") {}
}

private fun UiScope.bracketingHelper() {
    val before by useState(0)
    modalPortal(modals = listOf(counterModal("modal.a")), key = "tests.modal.frames") {}
    val after by useState(0)
    div({ key = "bracketing.$before.$after" })
}

private fun UiScope.hookUsingHelper() {
    val helperCount by useState(0)
    div({ key = "helper.$helperCount" })
}
