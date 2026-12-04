package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalAnchorNode
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalRootNode
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.internal.modalLifecycleKey
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.KeyboardKeyDownEvent
import org.dreamfinity.dsgl.core.hooks.ref.RefTarget
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent

/**
 * Renders [content] in place and opens every spec in [modals] as a modal, the last one on top, mounted in the
 * application portal above the page.
 *
 * Each open modal is its own component, `modal[<ModalSpec.key>]`, grouped under `modalPortal[<key>]`. It owns its
 * backdrop, dialog and content, and the hooks its content calls keep their state per modal: two modals may use the
 * same hook names, and a modal keeps its state when one below it closes. The state resets when the modal closes.
 * [ModalSpec.key] must therefore be unique among the open modals; a duplicate throws [IllegalArgumentException].
 */
fun UiScope.modalPortal(modals: List<ModalSpec>, key: String = "modal.portal", content: UiScope.() -> Unit) {
    requireUniqueModalKeys(modals, key)
    ModalPortalSessionStore.onBuild(key, modals)
    val hostNode = mount(ModalPortalAnchorNode(key))
    hostNode.onKeyDown = modalPortalKeyTrap(key, modals)

    val hostScope = childScope(hostNode)
    hostScope.div({ this.key = "$key.content" }) {
        content()
    }

    val portalRoot = ModalPortalRootNode("$key.portal")
    val portalScope = childScope(portalRoot)
    hostNode.refTarget = ModalPortalSessionStore.portalHostRef(key)
    ModalPortalSessionStore.registerPortalTemplate(key, portalRoot)
    portalRoot.onKeyDown = hostNode.onKeyDown
    buildModalLayers(portalScope, modals, key)
}

/**
 * The key handler of a portal's anchor and modal root: it sees keys aimed at the page the modal covers, and keys
 * bubbling out of the modal. Focus inside the top dialog keeps its keys - an Escape there is the input's, which blurs.
 * Otherwise an Escape closes a `keyboard` modal, and any key is cancelled, so the window and the screen never act on
 * it - a focused page field has already handled it by then - and a trapping modal clears the page's focus.
 */
private fun modalPortalKeyTrap(portalKey: String, modals: List<ModalSpec>): (KeyboardKeyDownEvent) -> Unit =
    handler@{ event ->
        val topMost = modals.lastOrNull() ?: return@handler
        if (FocusManager.isFocusWithinSubtree(ModalPortalSessionStore.dialogKey(portalKey, topMost.key))) {
            return@handler
        }
        if (event.keyCode == KeyCodes.ESCAPE) {
            if (topMost.keyboard) topMost.onHide?.invoke()
        } else if (topMost.trapFocus) {
            FocusManager.clearFocus()
        }
        event.cancelled = true
    }

private fun requireUniqueModalKeys(modals: List<ModalSpec>, portalKey: String) {
    if (modals.size < 2) return
    val seen = HashSet<String>(modals.size)
    val duplicates =
        modals
            .map { it.key }
            .filterNot(seen::add)
            .distinct()
    require(duplicates.isEmpty()) {
        "Modal portal '$portalKey' has more than one open modal keyed ${duplicates.joinToString { "'$it'" }}; " +
            "ModalSpec.key must be unique among a portal's open modals."
    }
}

private fun buildModalLayers(hostScope: UiScope, modals: List<ModalSpec>, modalKey: String) {
    if (modals.isNotEmpty()) {
        // A frame for the portal and one per open modal, so each modal is its own component: it owns its layer, dialog
        // and content, and the hooks its content calls. The portal's own content was built before this, unwrapped.
        hostScope.libraryComponent(MODAL_PORTAL_COMPONENT, modalKey) {
            modals.forEachIndexed { index, spec ->
                hostScope.libraryComponent(MODAL_COMPONENT, spec.key) {
                    hostScope.modalLayer(
                        spec = spec,
                        modalKey = modalKey,
                        isTopMost = index == modals.lastIndex,
                    )
                }
            }
        }
    }

    hostScope.div({
        key = modalLifecycleKey(modalKey)
        ref =
            RefTarget { handle ->
                if (handle != null) {
                    ModalPortalSessionStore.onCommit(modalKey, modals)
                }
            }
        style = {
            width = 0.px
            height = 0.px
            display = Display.None
        }
    })
}

private fun UiScope.modalLayer(spec: ModalSpec, modalKey: String, isTopMost: Boolean) {
    val dialogKey = ModalPortalSessionStore.dialogKey(modalKey, spec.key)
    div({
        key = "$modalKey.modal.${spec.key}.layer"
        style = {
            backgroundColor = spec.backdropColor()
            display = Display.Flex
            flexDirection = FlexDirection.Column
            alignItems = AlignItems.Center
            justifyContent = if (spec.centered) JustifyContent.Center else JustifyContent.Start
            padding { all((if (spec.centered) 6 else 10).px) }
        }
    }) {
        modalFrame(
            spec = spec,
            dialogKey = dialogKey,
            scope =
                ModalScope(
                    dismiss = spec.onHide,
                    isTopMost = isTopMost,
                    modalKey = spec.key,
                ),
        )
    }
}

private fun ModalSpec.backdropColor(): Int =
    when (backdrop) {
        BackdropMode.True, BackdropMode.Static -> 0x88000000.toInt()
        BackdropMode.False -> 0x00000000
    }

/**
 * The dialog of [spec], with its content. Used on its own, it opens no component frame: only [modalPortal] makes a
 * modal its own component.
 */
fun UiScope.modalFrame(
    spec: ModalSpec,
    dialogKey: String = "modal.dialog.${spec.key}",
    scope: ModalScope =
        ModalScope(
            dismiss = spec.onHide,
            isTopMost = true,
            modalKey = spec.key,
        ),
) {
    modalDialog(
        centered = spec.centered,
        size = spec.size,
        modalKey = dialogKey,
    ) {
        spec.content(this, scope)
    }
}

fun UiScope.modalDialog(
    centered: Boolean = false,
    size: ModalSize? = null,
    modalKey: Any? = null,
    block: UiScope.() -> Unit,
) {
    val presetWidth =
        when (size) {
            ModalSize.Sm -> 132
            ModalSize.Lg -> 232
            null -> 184
        }
    div({
        key = modalKey
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            width = presetWidth.px
            padding = 0.px
            gap = 0.px
            backgroundColor = 0xFF2F3A46.toInt()
            if (!centered) {
                margin {
                    top = 6.px
                    right = 0.px
                    bottom = 0.px
                    left = 0.px
                }
            }
            border {
                width = 1.px
                color = 0xFF6E7D8C.toInt()
            }
        }
    }) {
        block()
    }
}

fun UiScope.modalHeader(closeButton: Boolean = false, onHide: (() -> Unit)? = null, block: UiScope.() -> Unit = {}) {
    div({
        key = "modal.header"
        style = {
            padding = 4.px
            gap = 4.px
            backgroundColor = 0xFF334255.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
        }
    }) {
        div({
            key = "modal.header.titleSlot"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                flexGrow = 1f
            }
        }) {
            block()
        }
        if (closeButton) {
            button("x", {
                style = { width = 18.px }
                onMouseClick = { onHide?.invoke() }
            })
        }
    }
}

fun UiScope.modalTitle(text: String, modalTitleKey: Any? = null) {
    div({
        key = modalTitleKey
        style = {
            display = Display.Block
        }
    }) {
        text(text, {
            style = { color = 0xFFEAF3FF.toInt() }
        })
    }
}

fun UiScope.modalBody(modalBodyKey: Any? = null, block: UiScope.() -> Unit) {
    div({
        key = modalBodyKey
        style = {
            padding = 4.px
            gap = 3.px
            backgroundColor = 0xFF2F3A46.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        block()
    }
}

fun UiScope.modalFooter(modalFooterKey: Any? = null, block: UiScope.() -> Unit) {
    div({
        key = modalFooterKey
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            padding = 4.px
            gap = 4.px
            backgroundColor = 0xFF334255.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Row
            justifyContent = JustifyContent.End
            alignItems = AlignItems.Center
        }
    }) {
        block()
    }
}

fun alertModal(
    modalKey: String,
    title: String,
    message: String,
    onClose: () -> Unit,
): ModalSpec =
    ModalSpec(
        key = modalKey,
        onHide = onClose,
    ) { scope ->
        modalHeader(closeButton = true, onHide = scope.dismiss) {
            modalTitle(title)
        }
        modalBody {
            text(message)
        }
        modalFooter {
            button("OK", {
                onMouseClick = { scope.dismiss?.invoke() }
            })
        }
    }

fun confirmModal(
    modalKey: String,
    title: String,
    message: String,
    confirmText: String = "Confirm",
    cancelText: String = "Cancel",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
): ModalSpec =
    ModalSpec(
        key = modalKey,
        onHide = onCancel,
    ) { scope ->
        modalHeader(closeButton = true, onHide = scope.dismiss) {
            modalTitle(title)
        }
        modalBody {
            text(message)
        }
        modalFooter {
            button(cancelText, {
                onMouseClick = { scope.dismiss?.invoke() }
            })
            button(confirmText, {
                onMouseClick = {
                    onConfirm()
                }
            })
        }
    }

fun promptModal(
    modalKey: String,
    title: String,
    value: String,
    onValueInput: (String) -> Unit,
    confirmText: String = "Apply",
    cancelText: String = "Cancel",
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
): ModalSpec =
    ModalSpec(
        key = modalKey,
        onHide = onCancel,
    ) { scope ->
        modalHeader(closeButton = true, onHide = scope.dismiss) {
            modalTitle(title)
        }
        modalBody {
            input(InputType.Text(value = value, placeholder = "Enter value"), {
                this.key = "modal.prompt.input.$key"
                style = { width = 150.px }
                onInput = { event ->
                    onValueInput(event.value)
                }
            })
        }
        modalFooter {
            button(cancelText, {
                onMouseClick = { scope.dismiss?.invoke() }
            })
            button(confirmText, {
                onMouseClick = { onConfirm() }
            })
        }
    }

private const val MODAL_PORTAL_COMPONENT: String = "modalPortal"
private const val MODAL_COMPONENT: String = "modal"
