package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import org.dreamfinity.dsgl.core.contextmenu.ContextMenuBuilder
import org.dreamfinity.dsgl.core.contextmenu.contextMenu

/** Menu opened by right-clicking empty space in the file list. */
internal fun contextMenuBackgroundMenu(store: ContextMenuStore) =
    contextMenu(id = "demo.context.background") {
        createSubmenu(store)

        item("Paste", id = "paste") {
            icon("CL")
            hint("Ctrl+V")
            enabledIf { store.state.clipboardHasData }
            onClick { store.pasteIntoWorkspace() }
        }

        sortSubmenu(store)

        separator("main.sep")

        item("Refresh", id = "refresh") {
            icon("RF")
            onClick { store.refreshWorkspace() }
        }
    }

private fun ContextMenuBuilder.createSubmenu(store: ContextMenuStore) {
    submenu("Create", id = "create") {
        icon("+")
        item("File", id = "create.file") {
            icon("FI")
            onClick { store.createFile() }
        }
        item("Directory", id = "create.dir") {
            icon("FD")
            onClick { store.createFolder() }
        }
    }
}

private fun ContextMenuBuilder.sortSubmenu(store: ContextMenuStore) {
    submenu("Sort by", id = "sort") {
        icon("AZ")
        item("Name", id = "sort.name") {
            checkedIf { store.state.sortMode == "Name" }
            onClick { store.setSortMode("Name") }
        }
        item("Date", id = "sort.date") {
            checkedIf { store.state.sortMode == "Date" }
            onClick { store.setSortMode("Date") }
        }
        item("Size", id = "sort.size") {
            checkedIf { store.state.sortMode == "Size" }
            onClick { store.setSortMode("Size") }
        }
    }
}

/** Menu opened by right-clicking a single tile; directories get the extra open/create-inside block on top. */
internal fun contextMenuEntryMenu(store: ContextMenuStore, file: ContextMenuDemoFile) =
    contextMenu(id = "demo.context.entry.${file.id}") {
        if (file.isDirectory) {
            directoryEntryItems(store, file)
        }
        sharedEntryItems(store, file)
    }

private fun ContextMenuBuilder.directoryEntryItems(store: ContextMenuStore, file: ContextMenuDemoFile) {
    item("Open", id = "entry.open") {
        icon("OP")
        onClick { store.openDirectory(file.id, pushHistory = true) }
    }
    submenu("Create Inside", id = "entry.createInside") {
        icon("+")
        item("File", id = "entry.createInside.file") {
            icon("FI")
            onClick { store.createFile(file.id) }
        }
        item("Directory", id = "entry.createInside.dir") {
            icon("FD")
            onClick { store.createFolder(file.id) }
        }
    }
    separator("entry.sep.open")
}

private fun ContextMenuBuilder.sharedEntryItems(store: ContextMenuStore, file: ContextMenuDemoFile) {
    item("Duplicate", id = "entry.duplicate") {
        icon("CP")
        onClick { store.duplicateFile(file) }
    }

    item("Rename", id = "entry.rename") {
        icon("RN")
        enabledIf { !file.locked }
        onClick { store.beginRename(file) }
    }

    item("Delete", id = "entry.delete") {
        icon("DL")
        enabledIf { !file.locked }
        onClick { store.deleteFile(file) }
    }

    separator("entry.sep.copy")

    item("Copy", id = "entry.copy") {
        icon("CY")
        onClick { store.copyFile(file) }
    }
}
