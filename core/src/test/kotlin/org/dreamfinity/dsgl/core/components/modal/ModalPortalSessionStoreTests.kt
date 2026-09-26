package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.event.FocusManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModalPortalSessionStoreTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        listOf("tests.modal.portal.restore", "tests.modal.portal.stack").forEach(ModalPortalSessionStore::forgetPortal)
    }

    @Test
    fun restoresPreviousFocusWhenTopModalCloses() {
        val hostKey = "tests.modal.portal.restore"
        val contentRoot = buildRoot(hostKey, includeM1 = false, includeM2 = false)
        FocusManager.requestFocus(requireNodeByKey(contentRoot, "content.input"))
        FocusManager.retainFocus(contentRoot)

        val modal1 = ModalSpec(key = "m1") { _ -> }
        ModalPortalSessionStore.onBuild(hostKey, listOf(modal1))
        val withModal = buildRoot(hostKey, includeM1 = true, includeM2 = false)
        FocusManager.retainFocus(withModal)
        ModalPortalSessionStore.onCommit(hostKey, listOf(modal1), portalsAbove = emptyList())
        assertNull(FocusManager.focusedNode(), "opening blurs the page field and focuses nothing in the modal")

        ModalPortalSessionStore.onBuild(hostKey, emptyList())
        val withoutModal = buildRoot(hostKey, includeM1 = false, includeM2 = false)
        FocusManager.retainFocus(withoutModal)
        ModalPortalSessionStore.onCommit(hostKey, emptyList())
        assertEquals("content.input", FocusManager.focusedNode()?.key)
    }

    @Test
    fun clearsLowerModalFocusWhenAnotherOpensAndRestoresItOnPop() {
        val hostKey = "tests.modal.portal.stack"
        val modal1 = ModalSpec(key = "m1") { _ -> }
        val modal2 = ModalSpec(key = "m2", trapFocus = false) { _ -> }

        val withM1 = buildRoot(hostKey, includeM1 = true, includeM2 = false)
        FocusManager.retainFocus(withM1)
        ModalPortalSessionStore.onBuild(hostKey, listOf(modal1))
        ModalPortalSessionStore.onCommit(hostKey, listOf(modal1), portalsAbove = emptyList())
        assertNull(FocusManager.focusedNode(), "the modal leaves the choice of its input to the user")
        FocusManager.requestFocus(requireNodeByKey(withM1, "m1.input"))

        ModalPortalSessionStore.onBuild(hostKey, listOf(modal1, modal2))
        val withM1M2 = buildRoot(hostKey, includeM1 = true, includeM2 = true)
        FocusManager.retainFocus(withM1M2)
        ModalPortalSessionStore.onCommit(hostKey, listOf(modal1, modal2), portalsAbove = emptyList())
        assertNull(FocusManager.focusedNode(), "the lower modal's input is behind the new top one, even a non-trapping one")

        ModalPortalSessionStore.onBuild(hostKey, listOf(modal1))
        val backToM1 = buildRoot(hostKey, includeM1 = true, includeM2 = false)
        FocusManager.retainFocus(backToM1)
        ModalPortalSessionStore.onCommit(hostKey, listOf(modal1))
        assertEquals("m1.input", FocusManager.focusedNode()?.key)
    }

    private fun buildRoot(hostKey: String, includeM1: Boolean, includeM2: Boolean): DOMNode {
        val root = ContainerNode(key = "root")
        ContainerNode(key = "content").applyParent(root).apply {
            FocusableNode(key = "content.input").applyParent(this)
        }
        if (includeM1) {
            ContainerNode(key = ModalPortalSessionStore.dialogKey(hostKey, "m1")).applyParent(root).apply {
                FocusableNode(key = "m1.input").applyParent(this)
            }
        }
        if (includeM2) {
            ContainerNode(key = ModalPortalSessionStore.dialogKey(hostKey, "m2")).applyParent(root).apply {
                FocusableNode(key = "m2.input").applyParent(this)
            }
        }
        return root
    }

    private fun requireNodeByKey(root: DOMNode, key: Any): DOMNode {
        if (root.key == key) return root
        root.children.forEach { child ->
            val found = runCatching { requireNodeByKey(child, key) }.getOrNull()
            if (found != null) {
                return found
            }
        }
        error("Missing node key=$key")
    }

    private class FocusableNode(
        key: Any,
    ) : DOMNode(key) {
        override val focusable: Boolean = true
    }
}
