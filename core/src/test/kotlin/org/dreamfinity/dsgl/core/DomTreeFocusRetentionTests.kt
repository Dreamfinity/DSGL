package org.dreamfinity.dsgl.core

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextAreaNode
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import org.dreamfinity.dsgl.core.event.FocusManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Focus is re-resolved by `DomTree.reconcileWith`, because reconciliation is what invalidates node identity.
 *
 * Every retained-tree reconcile in the project goes through that one function - the application root
 * (`DsglScreenHost`), the per-domain hook builds (`DomainHookRenderBuild`, System today and any future domain) and
 * the modal portal - so this is the behaviour all of them inherit.
 */
class DomTreeFocusRetentionTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
    }

    @Test
    fun `focus follows a node the reconciler replaced, instead of dangling on the detached one`() {
        // A reused node needs no help - focus already points at the surviving object - so this uses a node the
        // reconciler genuinely replaces: same key, different class, which fails `canReuse`. Without retention,
        // focus would be left on the node that is no longer in the tree.
        val tree = DomTree(rootWithInput(text = "before"))
        val detached = findInput(tree)
        FocusManager.requestFocus(detached)
        assertTrue(FocusManager.isFocused(detached), "seed: the input must hold focus first")

        val replacementRoot = ContainerNode(stackLayout = false, key = "root")
        val replacement = TextAreaNode(text = "after", key = "input").applyParent(replacementRoot)
        tree.reconcileWith(DomTree(replacementRoot))

        assertSame(replacement, FocusManager.focusedNode(), "focus must move to the node the tree now holds")
        assertNotSame(detached, FocusManager.focusedNode(), "and must not dangle on the detached one")
    }

    @Test
    fun `focus is cleared when the focused node is gone from the next template`() {
        val tree = DomTree(rootWithInput(text = "before"))
        FocusManager.requestFocus(findInput(tree))

        tree.reconcileWith(DomTree(ContainerNode(stackLayout = false, key = "root")))

        assertNull(FocusManager.focusedNode(), "a node that left the tree cannot stay focused")
    }

    @Test
    fun `focus survives a reconcile that replaces the root object itself`() {
        // `canReuse` compares key and class, so a different root key replaces the whole tree. Focus must follow,
        // and the guard cannot be asked about the new root alone: a replaced node's parent chain still reaches the
        // *old* root, so checking only the new one skips exactly the case retention exists for.
        val tree = DomTree(rootWithInput(text = "before"))
        FocusManager.requestFocus(findInput(tree))

        val replacementRoot = ContainerNode(stackLayout = false, key = "root-replaced")
        val replacement = TextInputNode(text = "after", key = "input").applyParent(replacementRoot)
        tree.reconcileWith(DomTree(replacementRoot))

        assertSame(replacement, FocusManager.focusedNode(), "focus must follow into the replacement root")
    }

    @Test
    fun `reconciling one tree leaves focus held by another tree alone`() {
        // The guard. Without it every inspector rebuild would blur whatever the player is typing into, because
        // retainFocus clears focus it cannot find in the root it is given.
        val other = DomTree(rootWithInput(text = "elsewhere"))
        val elsewhere = findInput(other)
        FocusManager.requestFocus(elsewhere)

        val unrelated = DomTree(rootWithInput(text = "before"))
        unrelated.reconcileWith(DomTree(rootWithInput(text = "after")))

        assertSame(elsewhere, FocusManager.focusedNode(), "another surface's reconcile must not steal focus")
    }

    private fun rootWithInput(text: String): ContainerNode {
        val root = ContainerNode(stackLayout = false, key = "root")
        TextInputNode(text = text, key = "input").applyParent(root)
        return root
    }

    private fun findInput(tree: DomTree): TextInputNode =
        tree.root.children
            .filterIsInstance<TextInputNode>()
            .single()
}
