package org.dreamfinity.dsgl.core.components.modal

import org.dreamfinity.dsgl.core.dsl.UiScope

enum class BackdropMode {
    True,
    False,
    Static,
}

enum class ModalSize {
    Sm,
    Lg,
}

/**
 * One modal in a [modalPortal] stack.
 *
 * @property key identifies the modal: its DOM keys, its component (`modal[<key>]`) and the state of the hooks its
 * [content] calls. Must be unique among a portal's open modals.
 * @property keyboard whether Escape closes the modal. While an input in the modal's top dialog is focused, that input
 * takes the Escape first and blurs; the next Escape reaches the modal.
 * @property trapFocus keeps focus off the page the modal covers, by clearing it on every frame. The modal never moves
 * focus into itself - nothing focused is fine - and leaves focus on higher surfaces, such as the inspector, alone.
 * @property restoreFocus gives focus back, when the modal closes, to what held it when the modal opened.
 */
data class ModalSpec(
    val key: String,
    val backdrop: BackdropMode = BackdropMode.True,
    val keyboard: Boolean = true,
    val centered: Boolean = false,
    val size: ModalSize? = null,
    val trapFocus: Boolean = true,
    val restoreFocus: Boolean = true,
    val onHide: (() -> Unit)? = null,
    val content: UiScope.(ModalScope) -> Unit,
)

data class ModalScope(
    val dismiss: (() -> Unit)?,
    val isTopMost: Boolean,
    val modalKey: String,
)
