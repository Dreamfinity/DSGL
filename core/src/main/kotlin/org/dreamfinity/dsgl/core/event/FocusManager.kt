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
        if (focusedNodeWithin(root) == null) return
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
     * Retains focus across rebuilds using node key or path.
     */
    fun retainFocus(root: DOMNode) {
        retainFocus(root, updateRootReference = true)
    }

    fun retainFocus(root: DOMNode, updateRootReference: Boolean) {
        if (updateRootReference) {
            lastRoot = root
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
            focusCandidate = findByPath(root, currentPath)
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
