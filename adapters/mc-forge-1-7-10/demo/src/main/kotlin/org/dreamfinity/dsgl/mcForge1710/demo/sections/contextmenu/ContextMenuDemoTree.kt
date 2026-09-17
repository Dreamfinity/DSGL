package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import java.util.ArrayDeque

internal fun iconFor(file: ContextMenuDemoFile): String = if (file.isDirectory) ICON_FOLDER else ICON_DOCUMENT

internal fun uniqueContextMenuName(
    files: List<ContextMenuDemoFile>,
    parentId: String,
    baseName: String,
    variant: String = "new",
): String {
    val existing =
        files
            .asSequence()
            .filter { it.parentId == parentId }
            .map { it.name }
            .toHashSet()
    if (!existing.contains(baseName)) {
        return baseName
    }
    val (stem, extension) = splitContextMenuName(baseName)

    fun candidate(index: Int): String =
        when (variant) {
            "copy" -> if (index == 1) "$stem copy$extension" else "$stem copy $index$extension"
            "renamed" -> if (index == 1) "$stem (renamed)$extension" else "$stem (renamed $index)$extension"
            else -> "$stem $index$extension"
        }

    var index = 1
    var next = candidate(index)
    while (existing.contains(next)) {
        index += 1
        next = candidate(index)
    }
    return next
}

internal fun splitContextMenuName(name: String): Pair<String, String> {
    val dotIndex = name.lastIndexOf('.')
    return if (dotIndex > 0 && dotIndex < name.length - 1) {
        name.substring(0, dotIndex) to name.substring(dotIndex)
    } else {
        name to ""
    }
}

internal fun sortedChildrenForDirectory(
    files: List<ContextMenuDemoFile>,
    directoryId: String,
    sortMode: String,
): List<ContextMenuDemoFile> {
    val children = files.filter { it.parentId == directoryId }
    val comparator =
        when (sortMode) {
            "Date" -> compareByDescending<ContextMenuDemoFile> { it.updatedAtOrder }.thenBy { it.name.lowercase() }
            "Size" -> compareByDescending<ContextMenuDemoFile> { it.sizeKb }.thenBy { it.name.lowercase() }
            else -> compareBy<ContextMenuDemoFile> { it.name.lowercase() }
        }
    return children.sortedWith(compareBy<ContextMenuDemoFile> { !it.isDirectory }.then(comparator))
}

internal fun collectSubtree(rootId: String, byId: Map<String, ContextMenuDemoFile>): List<ContextMenuDemoFile> {
    val root = byId[rootId] ?: return emptyList()
    val queue = ArrayDeque<String>()
    val orderedIds = ArrayList<String>()
    queue += root.id
    while (queue.isNotEmpty()) {
        val currentId = queue.removeFirst()
        orderedIds += currentId
        byId.values
            .filter { it.parentId == currentId }
            .sortedBy { it.name.lowercase() }
            .forEach { queue += it.id }
    }
    return orderedIds.mapNotNull { byId[it] }
}

internal fun collectSubtreeIds(files: List<ContextMenuDemoFile>, rootId: String): Set<String> =
    collectSubtree(
        rootId,
        files.associateBy {
            it.id
        },
    ).map { it.id }.toSet()

internal fun isDescendantDirectory(
    files: List<ContextMenuDemoFile>,
    ancestorId: String,
    candidateId: String,
): Boolean {
    if (ancestorId == candidateId) return true
    val byId = files.associateBy { it.id }
    var current = byId[candidateId]
    while (current != null) {
        if (current.parentId == ancestorId) return true
        current = current.parentId?.let { byId[it] }
    }
    return false
}
