package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

internal data class ContextMenuDemoFile(
    val id: String,
    val parentId: String?,
    val name: String,
    val sizeKb: Int,
    val isDirectory: Boolean,
    val locked: Boolean,
    val updatedAtOrder: Long,
)

internal data class ContextMenuBreadcrumb(
    val id: String,
    val label: String,
)

internal data class ContextMenuSectionState(
    val lastAction: String = "none",
    val lastTarget: String = "none",
    val actionCount: Int = 0,
    val openAnchored: Boolean = false,
    val showCursorDebug: Boolean = false,
    val clipboardHasData: Boolean = false,
    val clipboardEntryName: String = "clipboard.txt",
    val clipboardEntryId: String? = null,
    val sortMode: String = "Name",
    val cursorX: Int = -1,
    val cursorY: Int = -1,
    val cursorOwner: String = "none",
    val cursorLocalX: Int = 0,
    val cursorLocalY: Int = 0,
    val pinned: Boolean = false,
    val fileSelection: String = "README.md",
    val currentDirectoryId: String = CONTEXT_MENU_ROOT_ID,
    val backHistory: List<String> = emptyList(),
    val forwardHistory: List<String> = emptyList(),
    val renameTargetId: String? = null,
    val renameDraft: String = "",
    val dragHoverDirectoryId: String? = null,
    val files: List<ContextMenuDemoFile> = defaultContextMenuFiles(),
    val fileSequence: Long = 100L,
    val lastClickEntryId: String? = null,
    val lastClickMs: Long = 0L,
)

/**
 * Carries the section's `useState` cell to the helpers in the sibling files as an accessor pair.
 *
 * The delegate itself must never leave the entry function: `useState` binds storage by property name, so re-declaring
 * `var state by ...` elsewhere would register a second hook. Reading and writing through [read] / [write] keeps every
 * helper on the one `HookStateCell`, which is also what preserves read-after-write ordering inside a single handler.
 */
internal class ContextMenuStore(
    private val read: () -> ContextMenuSectionState,
    private val write: (ContextMenuSectionState) -> Unit,
    val onInfo: (String) -> Unit,
) {
    var state: ContextMenuSectionState
        get() = read()
        set(value) {
            write(value)
        }

    fun update(block: (ContextMenuSectionState) -> ContextMenuSectionState) {
        write(block(read()))
    }
}

/** Directories carry no size; the workspace root is locked so it can never be renamed or deleted. */
private fun demoDirectory(
    id: String,
    parentId: String?,
    name: String,
    order: Long,
    locked: Boolean = false,
): ContextMenuDemoFile =
    ContextMenuDemoFile(
        id = id,
        parentId = parentId,
        name = name,
        sizeKb = 0,
        isDirectory = true,
        locked = locked,
        updatedAtOrder = order,
    )

private fun demoDocument(
    id: String,
    parentId: String,
    name: String,
    sizeKb: Int,
    order: Long,
    locked: Boolean = false,
): ContextMenuDemoFile =
    ContextMenuDemoFile(
        id = id,
        parentId = parentId,
        name = name,
        sizeKb = sizeKb,
        isDirectory = false,
        locked = locked,
        updatedAtOrder = order,
    )

internal fun defaultContextMenuFiles(): List<ContextMenuDemoFile> =
    listOf(
        demoDirectory(CONTEXT_MENU_ROOT_ID, null, "Workspace", order = 1L, locked = true),
        demoDirectory("fs.docs", CONTEXT_MENU_ROOT_ID, "Documents", order = 2L),
        demoDirectory("fs.downloads", CONTEXT_MENU_ROOT_ID, "Downloads", order = 3L),
        demoDirectory("fs.projects", CONTEXT_MENU_ROOT_ID, "Projects", order = 4L),
        demoDocument("fs.readme", CONTEXT_MENU_ROOT_ID, "README.md", sizeKb = 4, order = 5L, locked = true),
        demoDocument("fs.build", CONTEXT_MENU_ROOT_ID, "build.gradle.kts", sizeKb = 3, order = 6L),
        demoDocument("fs.mods", CONTEXT_MENU_ROOT_ID, "mods.toml", sizeKb = 1, order = 7L),
        demoDocument("fs.atlas", CONTEXT_MENU_ROOT_ID, "TexturesAtlas.kt", sizeKb = 19, order = 8L),
        demoDocument("fs.notes", CONTEXT_MENU_ROOT_ID, "notes.txt", sizeKb = 2, order = 9L),
        demoDocument("fs.roadmap", CONTEXT_MENU_ROOT_ID, "roadmap.md", sizeKb = 6, order = 10L),
        demoDocument("fs.docs.spec", "fs.docs", "spec.md", sizeKb = 5, order = 11L),
        demoDocument("fs.docs.todos", "fs.docs", "todos.txt", sizeKb = 2, order = 12L),
        demoDirectory("fs.projects.clientA", "fs.projects", "Client A", order = 13L),
        demoDirectory("fs.projects.archive", "fs.projects", "Archive", order = 14L),
        demoDirectory("fs.archive.2025", "fs.projects.archive", "2025", order = 15L),
        demoDirectory("fs.archive.2026", "fs.projects.archive", "2026", order = 16L),
        demoDocument("fs.archive.2026.q1", "fs.archive.2026", "Q1-report.md", sizeKb = 7, order = 17L),
        demoDocument("fs.downloads.asset", "fs.downloads", "texture-pack.zip", sizeKb = 24, order = 18L),
    )
