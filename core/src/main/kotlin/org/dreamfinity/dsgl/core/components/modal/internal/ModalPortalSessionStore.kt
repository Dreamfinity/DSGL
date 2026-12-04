package org.dreamfinity.dsgl.core.components.modal.internal

import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.hooks.ref.ElementHandle
import org.dreamfinity.dsgl.core.hooks.ref.RefTarget
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.isOnSurfaceAbove
import java.util.concurrent.ConcurrentHashMap

internal fun modalLifecycleKey(portalKey: String): String = "$portalKey.modal.lifecycle"

private data class ModalMeta(
    val restoreFocus: Boolean,
)

private class ModalPortalState {
    var previousKeys: List<String> = emptyList()
    var previousMetaByKey: Map<String, ModalMeta> = emptyMap()
    val restoreFocusByModalKey: MutableMap<String, Any?> = linkedMapOf()
    var pendingRestoreFocusKey: Any? = null
    var pendingFocusDialogKey: String? = null
    var currentModals: List<ModalSpec> = emptyList()
}

internal object ModalPortalSessionStore {
    data class PortalSnapshot(
        val portalKey: String,
        val root: ModalPortalRootNode,
        val topMostModal: ModalSpec?,
    )

    private val states: MutableMap<String, ModalPortalState> = ConcurrentHashMap()
    private val portalTemplates: MutableMap<String, ModalPortalRootNode> = ConcurrentHashMap()
    private val portalHostRefs: MutableMap<String, RefTarget<ElementHandle>> = ConcurrentHashMap()

    fun onBuild(portalKey: String, modals: List<ModalSpec>) {
        val state = states.getOrPut(portalKey) { ModalPortalState() }
        val currentKeys = modals.map { it.key }
        val previousKeys = state.previousKeys

        val openedKeys = currentKeys.filter { it !in previousKeys }
        // Focus on a surface above the modals - the inspector - is never the modal's to take, so it is not remembered
        // for giving back either.
        val focusBehind =
            FocusManager
                .focusedNode()
                ?.takeUnless(::isOnHigherSurface)
                ?.key
        openedKeys.forEach { openedKey ->
            state.restoreFocusByModalKey[openedKey] = focusBehind
        }

        val currentKeySet = currentKeys.toHashSet()
        val closedKeys = previousKeys.filter { it !in currentKeySet }.toHashSet()
        if (closedKeys.isNotEmpty()) {
            previousKeys.asReversed().forEach { closedKey ->
                if (closedKey !in closedKeys) return@forEach
                val previousMeta = state.previousMetaByKey[closedKey]
                val restoreKey = state.restoreFocusByModalKey.remove(closedKey)
                if (previousMeta?.restoreFocus == true && restoreKey != null) {
                    state.pendingRestoreFocusKey = restoreKey
                    return@forEach
                }
            }
            closedKeys.forEach { key ->
                state.restoreFocusByModalKey.remove(key)
            }
        }

        val previousTop = previousKeys.lastOrNull()
        val currentTop = currentKeys.lastOrNull()
        if (currentTop != null && currentTop != previousTop) {
            state.pendingFocusDialogKey = dialogKey(portalKey, currentTop)
        }
        if (currentTop == null) {
            state.pendingFocusDialogKey = null
        }

        state.previousKeys = currentKeys
        state.currentModals = modals
        state.previousMetaByKey =
            modals.associate { spec ->
                spec.key to ModalMeta(restoreFocus = spec.restoreFocus)
            }
    }

    /**
     * Commits [portalKey]'s modals. [portalsAbove] lists the modal portals painted above this one, which only the
     * portal host knows; null - the page tree's own commit - restores focus and leaves the rest to the host's commit.
     */
    fun onCommit(
        portalKey: String,
        modals: List<ModalSpec>,
        focusRoot: DOMNode? = null,
        portalsAbove: Collection<String>? = null,
    ) {
        val state = states[portalKey] ?: return
        val topMost = modals.lastOrNull()

        if (topMost == null) {
            if (commitWithoutActiveModal(state, focusRoot)) {
                states.remove(portalKey)
            }
            return
        }

        commitWithActiveModal(portalKey, state, topMost, focusRoot, portalsAbove)
    }

    fun registerPortalTemplate(portalKey: String, root: ModalPortalRootNode) {
        val previous = portalTemplates.put(portalKey, root)
        if (previous != null && previous !== root && previous.parent == null) {
            clearTemplateOwnedListeners(previous)
        }
    }

    fun portalHostRef(portalKey: String): RefTarget<ElementHandle> =
        portalHostRefs.getOrPut(portalKey) {
            RefTarget { handle ->
                if (handle == null) {
                    forgetPortal(portalKey)
                }
            }
        }

    fun commitPortal(portalKey: String, focusRoot: DOMNode, portalsAbove: Collection<String>) {
        val state = states[portalKey] ?: return
        onCommit(portalKey, state.currentModals, focusRoot, portalsAbove)
    }

    fun portalSnapshots(): List<PortalSnapshot> =
        portalTemplates
            .entries
            .sortedBy { it.key }
            .map { (portalKey, root) ->
                PortalSnapshot(
                    portalKey = portalKey,
                    root = root,
                    topMostModal = states[portalKey]?.currentModals?.lastOrNull(),
                )
            }

    fun shouldKeepPortalActive(portalKey: String): Boolean {
        val template = portalTemplates[portalKey] ?: return false
        val state = states[portalKey]
        return template.children.any { it.key != modalLifecycleKey(portalKey) } ||
            state?.previousKeys?.isNotEmpty() == true ||
            state?.pendingRestoreFocusKey != null ||
            state?.pendingFocusDialogKey != null
    }

    fun forgetPortal(portalKey: String) {
        val template = portalTemplates.remove(portalKey)
        portalHostRefs.remove(portalKey)
        states.remove(portalKey)
        // Nothing else will unregister a dropped template's handlers, and EventBus never frees a node on its own. A
        // mounted template is the live modal root instead: the controller clears it when it unregisters the entry.
        if (template != null && template.parent == null) {
            clearTemplateOwnedListeners(template)
        }
    }

    fun dialogKey(portalKey: String, modalKey: String): String = "$portalKey.modal.$modalKey.dialog"

    /**
     * Whether the focused node is inside the top dialog of an open modal portal - of any, or of those in [portalKeys].
     * Keys go to such an input first; a modal leaves focus in its own top dialog, and in those of portals painted
     * above it, alone.
     */
    fun isFocusWithinOpenTopDialog(portalKeys: Collection<String>? = null): Boolean =
        states.entries.any { (portalKey, state) ->
            if (portalKeys != null && portalKey !in portalKeys) return@any false
            val top = state.currentModals.lastOrNull() ?: return@any false
            FocusManager.isFocusWithinSubtree(dialogKey(portalKey, top.key))
        }
}

private fun clearTemplateOwnedListeners(root: DOMNode) {
    EventBus.run {
        clearTemplateOwnedListeners(
            root = root,
            node = root,
        )
    }
}

private fun clearTemplateOwnedListeners(root: DOMNode, node: DOMNode) {
    if (!isOwnedByTemplateRoot(root, node)) return
    EventBus.run { node.clearOwnListeners() }
    node.children.forEach { child -> clearTemplateOwnedListeners(root, child) }
}

private fun isOwnedByTemplateRoot(root: DOMNode, node: DOMNode): Boolean {
    if (node === root) return true
    var current = node.parent
    while (current != null) {
        if (current === root) return true
        current = current.parent
    }
    return false
}

private fun commitWithoutActiveModal(state: ModalPortalState, focusRoot: DOMNode?): Boolean {
    val restoreKey = state.pendingRestoreFocusKey
    if (restoreKey != null) {
        if (isFocusOnHigherSurface()) {
            // The user moved on to the inspector while the modal was open; giving focus back would take it away.
            state.pendingRestoreFocusKey = null
            return state.previousKeys.isEmpty()
        }
        val restored = requestFocusByKey(restoreKey, focusRoot)
        if (restored || focusRoot != null) {
            state.pendingRestoreFocusKey = null
        }
        if (!restored && focusRoot != null) {
            FocusManager.clearFocus()
        }
    }
    return state.previousKeys.isEmpty()
}

/**
 * A modal never moves focus into itself: the user picks the control. It only clears focus that what it covers holds -
 * the page, a modal below it - once when it becomes the top modal, and on every frame while it traps focus, so keys
 * cannot reach what it covers. Nothing focused is left alone, and so is focus in its own top dialog, in the top dialog
 * of a portal painted above it, or on a surface above the modals.
 */
private fun commitWithActiveModal(
    portalKey: String,
    state: ModalPortalState,
    topMost: ModalSpec,
    focusRoot: DOMNode?,
    portalsAbove: Collection<String>?,
) {
    restorePendingFocus(state, focusRoot)
    val above = portalsAbove ?: return

    val becameTop = state.pendingFocusDialogKey == ModalPortalSessionStore.dialogKey(portalKey, topMost.key)
    if (becameTop || topMost.trapFocus) {
        clearFocusCoveredByModal(uncovered = above + portalKey)
    }
    if (becameTop) {
        state.pendingFocusDialogKey = null
    }
}

private fun clearFocusCoveredByModal(uncovered: Collection<String>) {
    val focused = FocusManager.focusedNode() ?: return
    if (ModalPortalSessionStore.isFocusWithinOpenTopDialog(uncovered)) return
    if (isOnHigherSurface(focused)) return
    FocusManager.clearFocus()
}

private fun restorePendingFocus(state: ModalPortalState, focusRoot: DOMNode?) {
    val restoreKey = state.pendingRestoreFocusKey ?: return
    if (isFocusOnHigherSurface()) {
        state.pendingRestoreFocusKey = null
        return
    }
    val restored = requestFocusByKey(restoreKey, focusRoot)
    if (restored || focusRoot != null) {
        state.pendingRestoreFocusKey = null
    }
}

private fun isFocusOnHigherSurface(): Boolean = FocusManager.focusedNode()?.let(::isOnHigherSurface) == true

private fun isOnHigherSurface(node: DOMNode): Boolean = node.isOnSurfaceAbove(ScreenDomainSurfaces.ApplicationPortal)

private fun requestFocusByKey(key: Any?, focusRoot: DOMNode?): Boolean =
    if (focusRoot != null) {
        FocusManager.requestFocusByKey(focusRoot, key) || FocusManager.requestFocusByKey(key)
    } else {
        FocusManager.requestFocusByKey(key)
    }
