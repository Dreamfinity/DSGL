package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.portal.DomainPortalServices
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
fun UiScope.contextMenuSection(onInfo: (String) -> Unit) {
    var state by useState(ContextMenuSectionState())
    val store =
        ContextMenuStore(
            read = { state },
            write = { next -> state = next },
            onInfo = onInfo,
        )

    DomainPortalServices.applicationContextMenuEngine.setStyle(demoContextMenuStyle())

    div({
        key = "section.contextMenu"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        contextMenuStatus(store)
        contextMenuToolbar(store)
        contextMenuWorkspace(store)
    }
}

@UiComponent
private fun UiScope.contextMenuStatus(store: ContextMenuStore) {
    val state = store.state
    text("Pseudo filesystem: tile view + context menu + drag/drop")
    text(
        "path=${store.currentPath()} sort=${state.sortMode} selected=${state.fileSelection}",
        { style = { color = DEMO_MUTED } },
    )
    text(
        "lastAction=${state.lastAction} target=${state.lastTarget} actions=${state.actionCount}",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.contextMenuToolbar(store: ContextMenuStore) {
    div({
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("New File", {
            onMouseClick = { store.createFile() }
        })
        button("New Folder", {
            onMouseClick = { store.createFolder() }
        })
        button("Up", {
            onMouseClick = { store.navigateUp() }
            disabled = !store.canGoUp()
        })
    }
}
