package org.dreamfinity.dsgl.core.event

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.style.Display

/**
 * Tracks and restores focused nodes between rebuilds.
 */
object FocusManager {
    private var focused: DOMNode? = null
    private var focusedKey: Any? = null
    private var focusedPath: IntArray? = null
    private var lastRoot: DOMNode? = null
    private var preservePointerFocusDepth: Int = 0

    /** Current focused node, if any. */
    fun focusedNode(): DOMNode? = focused

    /** Current focused node when it belongs to the given physical DOM root. */
    fun focusedNodeWithin(root: DOMNode): DOMNode? {
        val currentFocus = focused ?: return null
        return if (isSameOrAncestor(root, currentFocus)) currentFocus else null
    }

    /** Returns true if the given node is focused. */
    fun isFocused(node: DOMNode): Boolean = focused === node

    /** Requests focus for a node, or clears it when null. */
    fun requestFocus(node: DOMNode?) {
        val target = if (node?.styleDisabled == true) null else node
        val previous = focused
        if (previous === target) return

        if (previous != null && previous.styleFocused) {
            previous.setFocusedState(false)
        }
        if (previous != null) {
            postBlur(previous, target?.key)
        }

        focused = target
        if (target == null) {
            focusedKey = null
            focusedPath = null
        } else {
            focusedKey = target.key
            focusedPath = buildPath(target)
            target.setFocusedState(true)
            postFocus(target, previous?.key)
        }
    }

    /** Resolves and requests focus from a node reference. */
    fun requestFocusFrom(start: DOMNode?): Boolean {
        val focusable = resolveFocusable(start) ?: return false
        requestFocus(focusable)
        return true
    }

    /**
     * Re-resolves focus after [root]'s tree was reconciled, when the focused node belongs to that tree.
     *
     * Called from `DomTree.reconcileWith`, because reconciliation is what invalidates node identity - every surface
     * that reconciles a retained tree needs this, and none of them should have to remember.
     *
     * Guarded deliberately: [retainFocus] *clears* focus it cannot find, so running it for a tree that does not
     * hold focus would blur an editor on another surface. `updateRootReference` stays false so a secondary surface
     * does not hijack the `lastRoot` that [requestFocusByKey] falls back on.
     */
    fun retainFocusWithin(root: DOMNode) {
        retainFocusWithin(root, previousRoot = root)
    }

    /**
     * Same, for a reconcile that may have **replaced the root object itself**.
     *
     * The guard asks whether focus belongs to the tree being reconciled, and after a root replacement the focused
     * node's parent chain still reaches the *old* root - so checking only [root] would skip exactly the case
     * retention exists for and leave focus dangling on a detached node.
     */
    fun retainFocusWithin(root: DOMNode, previousRoot: DOMNode) {
        if (focusedNodeWithin(root) == null && focusedNodeWithin(previousRoot) == null) return
        retainFocus(root, updateRootReference = false)
    }

    /**
     * Blurs focus belonging to [root] when a press inside that surface resolved to no node at all.
     *
     * Container nodes are not hit-test targets, so most of a panel's body resolves to nothing; such a press posts
     * no event, which means `EventBus`'s usual `updateFocusFromTarget` blur never runs and a focused editor keeps
     * focus even though the user clicked away from it.
     *
     * Shares [retainFocusWithin]'s guard, for the same reason: a press that misses *this* surface must not blur an
     * editor that belongs to another one.
     */
    fun blurFocusWithin(root: DOMNode) {
        if (focusedNodeWithin(root) == null) return
        clearFocus()
    }

    /** Clears current focus. */
    fun clearFocus() {
        requestFocus(null)
    }

    /** Walks up to find a focusable ancestor. */
    fun resolveFocusable(start: DOMNode?): DOMNode? {
        var current = start
        while (current != null) {
            if (current.focusable && !current.styleDisabled) return current
            current = current.parent
        }
        return null
    }

    /** Updates focus from an event target. */
    fun updateFocusFromTarget(target: DOMNode?) {
        if (preservePointerFocusDepth > 0) return
        val focusable = resolveFocusable(target)
        if (focusable != null) {
            requestFocus(focusable)
        } else {
            clearFocus()
        }
    }

    internal inline fun <T> preservePointerFocus(block: () -> T): T {
        preservePointerFocusDepth += 1
        return try {
            block()
        } finally {
            preservePointerFocusDepth -= 1
        }
    }

    /**
     * Publishes the root that the no-root [requestFocusByKey] and [requestFocusFirstInSubtree] overloads search.
     *
     * Split out of [retainFocus] so a caller can keep the fallback root current without also running retention -
     * `DsglScreenHost` must stamp on every application rebuild, but must *not* retain focus that belongs to another
     * domain surface. Kept as the single writer of that reference.
     */
    fun setFallbackFocusRoot(root: DOMNode) {
        lastRoot = root
    }

    /**
     * Retains focus across rebuilds using node key or path.
     *
     * **Unscoped, and destructive when it misses.** It clears focus it cannot find, and on a keyless node it falls
     * back to a positional path - so calling it with a root that does not own the focused node can move focus onto
     * an unrelated node in that tree. Prefer [retainFocusWithin], which guards on ownership; this overload exists
     * for the rebuild-into-a-freshly-built-tree case, where the focused node is re-found by key across root objects.
     */
    fun retainFocus(root: DOMNode) {
        retainFocus(root, updateRootReference = true)
    }

    fun retainFocus(root: DOMNode, updateRootReference: Boolean) {
        if (updateRootReference) {
            setFallbackFocusRoot(root)
        }
        val currentKey = focusedKey
        val currentPath = focusedPath
        if (currentKey == null && currentPath == null) {
            focused = null
            return
        }

        var focusCandidate: DOMNode? = null
        if (currentKey != null) {
            focusCandidate = findByKey(root, currentKey)
        }
        if (focusCandidate == null && currentPath != null) {
            focusCandidate = findByRebasedPath(root, currentPath)
        }

        if (focusCandidate != null && focusCandidate.focusable) {
            focused = focusCandidate
            focusedKey = focusCandidate.key
            focusedPath = buildPath(focusCandidate)
            focusCandidate.setFocusedState(true)
        } else {
            clearFocus()
        }
    }

    fun requestFocusByKey(key: Any?): Boolean {
        if (key == null) return false
        val root = lastRoot ?: return false
        return requestFocusByKey(root, key)
    }

    fun requestFocusByKey(root: DOMNode, key: Any?): Boolean {
        if (key == null) return false
        val target = findByKey(root, key) ?: return false
        val focusable = findFirstFocusable(target) ?: return false
        requestFocus(focusable)
        return true
    }

    fun requestFocusFirstInSubtree(rootKey: Any?): Boolean {
        if (rootKey == null) return false
        val root = lastRoot ?: return false
        return requestFocusFirstInSubtree(root, rootKey)
    }

    fun requestFocusFirstInSubtree(root: DOMNode, rootKey: Any?): Boolean {
        if (rootKey == null) return false
        val subtree = findByKey(root, rootKey) ?: return false
        val focusable = findFirstFocusable(subtree) ?: return false
        requestFocus(focusable)
        return true
    }

    fun isFocusWithinSubtree(rootKey: Any?): Boolean {
        if (rootKey == null) return false
        var current = focused
        while (current != null) {
            if (current.key == rootKey) return true
            current = current.parent
        }
        return false
    }

    private fun buildPath(node: DOMNode): IntArray {
        val indices = ArrayList<Int>(4)
        var current: DOMNode? = node
        while (current?.parent != null) {
            val parent = current.parent!!
            val index = parent.children.indexOf(current)
            indices.add(index)
            current = parent
        }
        indices.reverse()
        return indices.toIntArray()
    }

    /**
     * Resolves a path recorded by [buildPath] against [root], which may itself be mounted inside a larger tree.
     *
     * [buildPath] can only measure from the absolute root, because that is the whole chain available when focus is
     * taken. Retention, though, is handed whatever root a surface owns - the absolute root for the application tree,
     * but a mounted subtree for every portal-hosted one, where the hook root sits under the panel and portal roots.
     * Indexing an absolute path straight from such a subtree reads the wrong children, so [root]'s own prefix is
     * stripped first. A path that does not carry that prefix was measured in a different tree and resolves to
     * nothing here rather than to an unrelated node.
     */
    private fun findByRebasedPath(root: DOMNode, path: IntArray): DOMNode? {
        val rootPath = buildPath(root)
        if (path.size < rootPath.size) return null
        for (depth in rootPath.indices) {
            if (path[depth] != rootPath[depth]) return null
        }
        return findByPath(root, path.copyOfRange(rootPath.size, path.size))
    }

    private fun findByPath(root: DOMNode, path: IntArray): DOMNode? {
        var current: DOMNode = root
        for (index in path) {
            if (index < 0 || index >= current.children.size) return null
            current = current.children[index]
        }
        return current
    }

    private fun findByKey(root: DOMNode, key: Any): DOMNode? {
        if (root.key == key) return root
        for (child in root.children) {
            val found = findByKey(child, key)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstFocusable(node: DOMNode): DOMNode? {
        if (node.focusable && !node.styleDisabled && node.display != Display.None) {
            return node
        }
        for (child in node.children) {
            val found = findFirstFocusable(child)
            if (found != null) return found
        }
        return null
    }

    private fun isSameOrAncestor(candidate: DOMNode, node: DOMNode?): Boolean {
        var current = node
        while (current != null) {
            if (current === candidate) return true
            current = current.parent
        }
        return false
    }
}
