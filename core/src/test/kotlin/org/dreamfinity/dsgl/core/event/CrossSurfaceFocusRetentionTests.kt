package org.dreamfinity.dsgl.core.event

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.TextInputNode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Focus retention must not reach outside the tree it is given.
 *
 * Two defects, both reproduced before the fix. Retention resolves the focused node by key first and by recorded
 * path second, and the path half was doing the damage: `buildPath` can only measure from the absolute root, while
 * `retainFocus` indexes from whatever root it is handed.
 *
 * - Handed a **foreign** root - the application root while an inspector input holds focus - those indices resolved
 *   into the application tree and focus was **transferred** to whatever node sat there.
 * - Handed the focused node's **own** portal-mounted root, the absolute path over-shot the subtree, so a keyless
 *   node was cleared instead of retained.
 */
class CrossSurfaceFocusRetentionTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
    }

    @Test
    fun `an application rebuild leaves focus owned by another surface alone`() {
        val app = applicationTree()
        val portal = portalTree(depth = 1)

        FocusManager.requestFocus(portal.input)
        applicationRebuild(app.root)

        // Identity, not null-ness: the failure mode is reassignment. Before the fix this was `app.input`.
        assertSame(portal.input, FocusManager.focusedNode(), "an application rebuild must not touch a portal input")
    }

    @Test
    fun `the same holds when the portal tree is nested deeper`() {
        // Guards against a fix that only works for one tree shape - the indices simply have to line up.
        val app = applicationTree()
        val portal = portalTree(depth = 2)

        FocusManager.requestFocus(portal.input)
        applicationRebuild(app.root)

        assertSame(portal.input, FocusManager.focusedNode(), "nesting depth must not decide whether focus survives")
    }

    @Test
    fun `a keyless node survives a retain of its own portal-mounted tree`() {
        val portal = portalTree(depth = 2, keyed = false)
        FocusManager.requestFocus(portal.input)

        FocusManager.retainFocusWithin(portal.hookRoot)

        assertSame(portal.input, FocusManager.focusedNode(), "a keyless node is found by path, which must be re-based")
    }

    @Test
    fun `focus inside the application tree is still cleared when its node is gone`() {
        // The behaviour retention exists for. The ownership guard must not turn this into a no-op.
        val app = applicationTree()
        FocusManager.requestFocus(app.input)

        app.root.children
            .clear()
        applicationRebuild(app.root)

        assertNull(FocusManager.focusedNode(), "a node that left the application tree cannot stay focused")
    }

    @Test
    fun `the fallback search root is published even when focus belongs elsewhere`() {
        // Modal focus restore goes through the no-root requestFocusByKey overload, which searches this reference.
        // Stamping it is why the host still calls into FocusManager on every rebuild.
        val app = applicationTree()
        val portal = portalTree(depth = 1)
        FocusManager.requestFocus(portal.input)

        applicationRebuild(app.root)

        assertTrue(FocusManager.requestFocusByKey("app-input"), "the application root must still be searchable")
        assertSame(app.input, FocusManager.focusedNode(), "and must resolve to the application's own node")
    }

    /** What `DsglScreenHost` does after every application rebuild. */
    private fun applicationRebuild(root: ContainerNode) {
        FocusManager.setFallbackFocusRoot(root)
        FocusManager.retainFocusWithin(root)
    }

    private class Tree(
        val root: ContainerNode,
        val hookRoot: ContainerNode,
        val input: TextInputNode,
    )

    private fun applicationTree(): Tree {
        val root = ContainerNode(stackLayout = false, key = "app-root")
        val input = TextInputNode(text = "app", key = "app-input").applyParent(root)
        return Tree(root, root, input)
    }

    /**
     * A portal-mounted tree: the hook root has parents above it, exactly like the inspector's under
     * `FloatingPanelRootNode` under `SystemPortalRootNode`. That is what makes an absolute path wrong here.
     */
    private fun portalTree(depth: Int, keyed: Boolean = true): Tree {
        val portalRoot = ContainerNode(stackLayout = false, key = "portal-root")
        var hookRoot = portalRoot
        repeat(depth) { level ->
            hookRoot = ContainerNode(stackLayout = false, key = "hook-root-$level").applyParent(hookRoot)
        }
        val input = TextInputNode(text = "filter", key = if (keyed) "filter" else null).applyParent(hookRoot)
        return Tree(portalRoot, hookRoot, input)
    }
}
