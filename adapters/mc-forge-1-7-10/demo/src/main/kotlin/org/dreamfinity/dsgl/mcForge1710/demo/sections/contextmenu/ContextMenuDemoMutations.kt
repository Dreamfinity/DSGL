package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

/** Monotonic id/order source shared by every entry created in one mutation. */
private class ContextMenuSequence(
    var value: Long,
) {
    fun nextId(): String {
        value += 1L
        return "fs.$value"
    }

    fun nextOrder(): Long {
        value += 1L
        return value
    }
}

/** Where the workspace lands after a subtree is deleted out from under it. */
private data class ContextMenuDeletionNavigation(
    val currentDirectoryId: String,
    val backHistory: List<String>,
    val forwardHistory: List<String>,
)

internal fun ContextMenuStore.createFolder(parentId: String = state.currentDirectoryId) {
    val currentState = state
    val parent = currentState.files.firstOrNull { it.id == parentId && it.isDirectory } ?: return
    var sequence = currentState.fileSequence
    sequence += 1L
    val created =
        ContextMenuDemoFile(
            id = "fs.$sequence",
            parentId = parent.id,
            name = uniqueContextMenuName(currentState.files, parent.id, "New Folder"),
            sizeKb = 0,
            isDirectory = true,
            locked = false,
            updatedAtOrder = sequence,
        )
    state =
        currentState.copy(
            files = currentState.files + created,
            fileSelection = created.name,
            fileSequence = sequence,
        )
    recordAction("background", "new folder ${created.name}")
}

internal fun ContextMenuStore.createFile(parentId: String = state.currentDirectoryId) {
    val currentState = state
    val parent = currentState.files.firstOrNull { it.id == parentId && it.isDirectory } ?: return
    var updatedState = currentState
    if (parent.id != currentState.currentDirectoryId) {
        val backHistory = currentState.backHistory + currentState.currentDirectoryId
        updatedState =
            currentState.copy(
                currentDirectoryId = parent.id,
                backHistory = backHistory,
                forwardHistory = emptyList(),
                renameTargetId = null,
                dragHoverDirectoryId = null,
            )
    }

    var sequence = updatedState.fileSequence
    sequence += 1L
    val name = uniqueContextMenuName(updatedState.files, parent.id, "new-file.txt")
    val created =
        ContextMenuDemoFile(
            id = "fs.$sequence",
            parentId = parent.id,
            name = name,
            sizeKb = 1,
            isDirectory = false,
            locked = false,
            updatedAtOrder = sequence,
        )
    state =
        updatedState.copy(
            files = updatedState.files + created,
            fileSelection = created.name,
            renameTargetId = created.id,
            renameDraft = created.name,
            fileSequence = sequence,
        )
    recordAction("background", "new file $name")
}

internal fun ContextMenuStore.openFile(file: ContextMenuDemoFile) {
    if (file.isDirectory) {
        openDirectory(file.id, pushHistory = true)
        return
    }
    state = state.copy(fileSelection = file.name)
    recordAction(file.name, "open")
}

internal fun ContextMenuStore.beginRename(file: ContextMenuDemoFile) {
    if (file.locked) return
    state =
        state.copy(
            renameTargetId = file.id,
            renameDraft = file.name,
            fileSelection = file.name,
        )
}

internal fun ContextMenuStore.cancelRename() {
    state = state.copy(renameTargetId = null, renameDraft = "")
}

internal fun ContextMenuStore.applyRename() {
    val targetId = state.renameTargetId ?: return
    val target =
        entryById(targetId) ?: run {
            state = state.copy(renameTargetId = null)
            return
        }
    if (target.locked) {
        state = state.copy(renameTargetId = null)
        return
    }
    val draft = state.renameDraft.trim()
    if (draft.isEmpty()) return

    val resolved =
        if (draft == target.name) {
            draft
        } else {
            uniqueContextMenuName(state.files, target.parentId ?: CONTEXT_MENU_ROOT_ID, draft)
        }

    val sequence = state.fileSequence + 1L
    state =
        state.copy(
            files =
                state.files.map { current ->
                    if (current.id == target.id) {
                        current.copy(name = resolved, updatedAtOrder = sequence)
                    } else {
                        current
                    }
                },
            fileSelection = resolved,
            renameTargetId = null,
            renameDraft = "",
            fileSequence = sequence,
        )
    recordAction(target.name, "rename to $resolved")
}

internal fun ContextMenuStore.copyFile(file: ContextMenuDemoFile) {
    state =
        state.copy(
            clipboardHasData = true,
            clipboardEntryName = file.name,
            clipboardEntryId = file.id,
            fileSelection = file.name,
        )
    recordAction(file.name, "copied to clipboard")
}

internal fun ContextMenuStore.duplicateFile(
    file: ContextMenuDemoFile,
    targetParentId: String = file.parentId ?: state.currentDirectoryId,
) {
    val currentState = state
    val targetParent = currentState.files.firstOrNull { it.id == targetParentId && it.isDirectory } ?: return
    val byId = currentState.files.associateBy { it.id }
    val descendants = collectSubtree(file.id, byId)
    if (descendants.isEmpty()) return

    val sequence = ContextMenuSequence(currentState.fileSequence)
    val rootName = uniqueContextMenuName(currentState.files, targetParent.id, file.name, "copy")
    val copies = buildSubtreeCopies(file, descendants, targetParent.id, rootName, sequence)

    state =
        currentState.copy(
            files = currentState.files + copies,
            fileSelection = rootName,
            fileSequence = sequence.value,
        )
    recordAction(file.name, "duplicate as $rootName")
}

/** Re-parents a whole subtree under fresh ids, preserving the parent/child links between the copies. */
private fun buildSubtreeCopies(
    root: ContextMenuDemoFile,
    descendants: List<ContextMenuDemoFile>,
    targetParentId: String,
    rootName: String,
    sequence: ContextMenuSequence,
): List<ContextMenuDemoFile> {
    val idRemap = linkedMapOf<String, String>()
    val rootCopyId = sequence.nextId()
    idRemap[root.id] = rootCopyId
    val copies = ArrayList<ContextMenuDemoFile>(descendants.size)
    copies +=
        root.copy(
            id = rootCopyId,
            parentId = targetParentId,
            name = rootName,
            locked = false,
            updatedAtOrder = sequence.nextOrder(),
        )
    descendants.drop(1).forEach { child ->
        val parentCopyId = idRemap[child.parentId] ?: return@forEach
        val childCopyId = sequence.nextId()
        idRemap[child.id] = childCopyId
        copies +=
            child.copy(
                id = childCopyId,
                parentId = parentCopyId,
                locked = false,
                updatedAtOrder = sequence.nextOrder(),
            )
    }
    return copies
}

internal fun ContextMenuStore.canDropIntoDirectory(entryId: String, destinationDirectoryId: String): Boolean {
    val entry = entryById(entryId) ?: return false
    val destination = entryById(destinationDirectoryId) ?: return false
    if (!destination.isDirectory) return false
    if (entry.id == destination.id || entry.parentId == destination.id) return false
    return !isDescendantDirectory(state.files, ancestorId = entry.id, candidateId = destination.id)
}

internal fun ContextMenuStore.moveFile(file: ContextMenuDemoFile, destinationDirectoryId: String) {
    if (!canDropIntoDirectory(file.id, destinationDirectoryId)) return
    val destination = entryById(destinationDirectoryId) ?: return
    val resolvedName = uniqueContextMenuName(state.files, destination.id, file.name)
    val sequence = state.fileSequence + 1L
    state =
        state.copy(
            files =
                state.files.map { current ->
                    if (current.id == file.id) {
                        current.copy(
                            parentId = destination.id,
                            name = resolvedName,
                            updatedAtOrder = sequence,
                        )
                    } else {
                        current
                    }
                },
            fileSelection = resolvedName,
            dragHoverDirectoryId = null,
            fileSequence = sequence,
        )
    recordAction(file.name, "move to ${destination.name}")
}

internal fun ContextMenuStore.deleteFile(file: ContextMenuDemoFile) {
    if (file.locked) return
    val currentState = state
    val subtreeIds = collectSubtreeIds(currentState.files, file.id)
    val navigation = resolveDeletionNavigation(currentState, file.id, subtreeIds)

    var nextClipboardHasData = currentState.clipboardHasData
    var nextClipboardEntryId = currentState.clipboardEntryId
    if (nextClipboardEntryId in subtreeIds) {
        nextClipboardHasData = false
        nextClipboardEntryId = null
    }

    val nextFiles = currentState.files.filterNot { subtreeIds.contains(it.id) }
    state =
        currentState.copy(
            files = nextFiles,
            currentDirectoryId = navigation.currentDirectoryId,
            backHistory = navigation.backHistory,
            forwardHistory = navigation.forwardHistory,
            clipboardHasData = nextClipboardHasData,
            clipboardEntryId = nextClipboardEntryId,
            renameTargetId = currentState.renameTargetId?.takeUnless { subtreeIds.contains(it) },
            fileSelection =
                resolveDeletionSelection(
                    nextFiles = nextFiles,
                    directoryId = navigation.currentDirectoryId,
                    sortMode = currentState.sortMode,
                    currentSelection = currentState.fileSelection,
                ),
        )
    recordAction(file.name, "delete")
}

/** Deleting the open directory (or an ancestor of it) drops the workspace back to the root with no history. */
private fun resolveDeletionNavigation(
    currentState: ContextMenuSectionState,
    deletedId: String,
    subtreeIds: Set<String>,
): ContextMenuDeletionNavigation {
    val currentDirectory = currentState.currentDirectoryId
    if (currentDirectory == deletedId || currentDirectory in subtreeIds) {
        return ContextMenuDeletionNavigation(CONTEXT_MENU_ROOT_ID, emptyList(), emptyList())
    }
    return ContextMenuDeletionNavigation(
        currentDirectoryId = currentDirectory,
        backHistory = currentState.backHistory.filterNot { subtreeIds.contains(it) },
        forwardHistory = currentState.forwardHistory.filterNot { subtreeIds.contains(it) },
    )
}

/** Keeps the selection if it survived the delete, otherwise falls back to the first remaining sibling. */
private fun resolveDeletionSelection(
    nextFiles: List<ContextMenuDemoFile>,
    directoryId: String,
    sortMode: String,
    currentSelection: String,
): String {
    if (currentSelection == "none") return currentSelection
    val remaining =
        sortedChildrenForDirectory(
            files = nextFiles,
            directoryId = directoryId,
            sortMode = sortMode,
        )
    if (remaining.any { it.name == currentSelection }) return currentSelection
    return remaining.firstOrNull()?.name ?: "none"
}

internal fun ContextMenuStore.pasteIntoWorkspace() {
    if (!state.clipboardHasData) return
    val sourceId = state.clipboardEntryId ?: return
    val source = entryById(sourceId) ?: return
    duplicateFile(source, targetParentId = state.currentDirectoryId)
    recordAction("background", "paste ${source.name}")
}

internal fun ContextMenuStore.refreshWorkspace() {
    state =
        state.copy(
            files =
                state.files.map { file ->
                    file.copy(updatedAtOrder = file.updatedAtOrder + 1L)
                },
        )
    recordAction("background", "refresh")
}
