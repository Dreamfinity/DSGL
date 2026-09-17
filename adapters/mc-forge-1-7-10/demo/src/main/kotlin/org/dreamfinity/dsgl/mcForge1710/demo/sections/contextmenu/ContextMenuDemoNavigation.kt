package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import java.util.ArrayDeque

internal fun ContextMenuStore.recordAction(target: String, action: String) {
    state =
        state.copy(
            lastTarget = target,
            lastAction = action,
            actionCount = state.actionCount + 1,
        )
    onInfo("Context menu [$target]: $action")
}

internal fun ContextMenuStore.recordCursor(
    owner: String,
    mouseX: Int,
    mouseY: Int,
    localX: Int,
    localY: Int,
) {
    state =
        state.copy(
            cursorOwner = owner,
            cursorX = mouseX,
            cursorY = mouseY,
            cursorLocalX = localX,
            cursorLocalY = localY,
        )
}

internal fun ContextMenuStore.entryById(entryId: String?): ContextMenuDemoFile? {
    if (entryId == null) return null
    return state.files.firstOrNull { it.id == entryId }
}

internal fun ContextMenuStore.currentPath(): String {
    val byId = state.files.associateBy { it.id }
    val path = ArrayDeque<String>()
    var currentId: String? = state.currentDirectoryId
    while (currentId != null) {
        val entry = byId[currentId] ?: break
        if (entry.id != CONTEXT_MENU_ROOT_ID) {
            path.addFirst(entry.name)
        }
        currentId = entry.parentId
    }
    return if (path.isEmpty()) "/" else "/" + path.joinToString("/")
}

internal fun ContextMenuStore.breadcrumbs(): List<ContextMenuBreadcrumb> {
    val byId = state.files.associateBy { it.id }
    val trail = ArrayDeque<ContextMenuBreadcrumb>()
    var currentId: String? = state.currentDirectoryId
    while (currentId != null) {
        val entry = byId[currentId] ?: break
        val label = if (entry.id == CONTEXT_MENU_ROOT_ID) "Workspace" else entry.name
        trail.addFirst(ContextMenuBreadcrumb(entry.id, label))
        currentId = entry.parentId
    }
    return trail.toList()
}

internal fun ContextMenuStore.canGoBack(): Boolean = state.backHistory.isNotEmpty()

internal fun ContextMenuStore.canGoForward(): Boolean = state.forwardHistory.isNotEmpty()

internal fun ContextMenuStore.canGoUp(): Boolean {
    val current = entryById(state.currentDirectoryId) ?: return false
    return current.parentId != null
}

internal fun ContextMenuStore.openDirectory(directoryId: String, pushHistory: Boolean) {
    val currentState = state
    val directory = currentState.files.firstOrNull { it.id == directoryId && it.isDirectory } ?: return
    var backHistory = currentState.backHistory
    var forwardHistory = currentState.forwardHistory
    if (pushHistory && directory.id != currentState.currentDirectoryId) {
        backHistory = backHistory + currentState.currentDirectoryId
        forwardHistory = emptyList()
    }
    state =
        currentState.copy(
            currentDirectoryId = directory.id,
            backHistory = backHistory,
            forwardHistory = forwardHistory,
            renameTargetId = null,
            dragHoverDirectoryId = null,
        )
    recordAction("navigator", "open ${currentPath()}")
}

internal fun ContextMenuStore.navigateBack() {
    if (!canGoBack()) return
    val previous = state.backHistory.last()
    state =
        state.copy(
            backHistory = state.backHistory.dropLast(1),
            forwardHistory = listOf(state.currentDirectoryId) + state.forwardHistory,
            currentDirectoryId = previous,
            renameTargetId = null,
            dragHoverDirectoryId = null,
        )
    recordAction("navigator", "back to ${currentPath()}")
}

internal fun ContextMenuStore.navigateForward() {
    val target = state.forwardHistory.firstOrNull() ?: return
    state =
        state.copy(
            forwardHistory = state.forwardHistory.drop(1),
            backHistory = state.backHistory + state.currentDirectoryId,
            currentDirectoryId = target,
            renameTargetId = null,
            dragHoverDirectoryId = null,
        )
    recordAction("navigator", "forward to ${currentPath()}")
}

internal fun ContextMenuStore.navigateUp() {
    val current = entryById(state.currentDirectoryId) ?: return
    val parentId = current.parentId ?: return
    openDirectory(parentId, pushHistory = true)
}

internal fun ContextMenuStore.setSortMode(mode: String) {
    state = state.copy(sortMode = mode)
    recordAction("background", "sort by ${mode.lowercase()}")
}

internal fun ContextMenuStore.visibleFiles(): List<ContextMenuDemoFile> =
    sortedChildrenForDirectory(
        files = state.files,
        directoryId = state.currentDirectoryId,
        sortMode = state.sortMode,
    )

internal fun ContextMenuStore.handleEntryClick(file: ContextMenuDemoFile) {
    val now = System.currentTimeMillis()
    val isDoubleClick =
        state.lastClickEntryId == file.id && (now - state.lastClickMs) <= CONTEXT_MENU_DOUBLE_CLICK_MS
    state =
        state.copy(
            fileSelection = file.name,
            lastClickEntryId = file.id,
            lastClickMs = now,
        )
    if (file.isDirectory && isDoubleClick) {
        openDirectory(file.id, pushHistory = true)
    }
}
