package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.style.StyleApplicationScope

/**
 * Drives a hook-owned declarative subtree for one screen domain: [rebuildIfDirty] rebuilds a fresh template
 * via [buildBlock] and reconciles it into the retained [tree], preserving node identity and hook state. It
 * rebuilds only when a hook-state change marks it dirty, so effects commit once per change, not every frame.
 *
 * [rootFactory] must return a node with a stable key on every call: the reconciler matches the retained and
 * template roots by key and reuses the retained root in place, so [root] can be mounted once. A changing key
 * would rebuild the whole subtree each frame and lose hook node identity.
 */
internal class DomainHookRenderBuild(
    private val rootFactory: () -> DOMNode,
    private val styleScope: StyleApplicationScope,
    private val buildBlock: UiScope.() -> Unit,
) {
    private var dirty: Boolean = true

    val owner: DomainHookOwner = DomainHookOwner(onInvalidate = { dirty = true })

    val tree: DomTree = DomTree(root = rootFactory(), styleScope = styleScope)

    /** The retained root the host mounts exactly once; its identity is stable across reconciliation. */
    val root: DOMNode
        get() = tree.root

    /** Forces a rebuild on the next [rebuildIfDirty] (external/manual invalidation). */
    fun markDirty() {
        dirty = true
    }

    /**
     * Rebuilds and reconciles the subtree if a hook-state change marked it dirty; returns whether it rebuilt.
     * The dirty flag is cleared before building, so a change made during the build re-arms it for the next
     * frame. `endRenderBuild` always balances `beginRenderBuild`, effects commit on success and discard on
     * failure, and a failing build propagates after cleanup.
     */
    fun rebuildIfDirty(): Boolean {
        if (!dirty) {
            return false
        }

        dirty = false
        owner.beginRenderBuild()
        val templateRoot = rootFactory()
        var reconciled = false
        try {
            try {
                UiScope(templateRoot, owner).buildBlock()
            } finally {
                owner.endRenderBuild()
            }
            val result = tree.reconcileWith(DomTree(templateRoot, styleScope))
            EventBus.run { result.detachedRoots.forEach { detached -> detached.clearListenersDeep() } }
            reconciled = true
        } finally {
            if (reconciled) {
                owner.commitRenderBuild()
            } else {
                owner.discardRenderBuild()
            }
        }
        return true
    }

    /** Releases ref handles held by the retained tree (mirrors host clearRefs). */
    fun clearRefs() {
        tree.clearRefs()
    }

    /** Disposes the domain's hook runtime (runs committed effect cleanups); call on host teardown. */
    fun dispose() {
        owner.disposeHookRuntime()
    }
}
