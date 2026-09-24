package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dsl.ComponentProps
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleExpression
import org.dreamfinity.dsgl.core.style.StyleProperty

/**
 * What an inspector editor writes: one style property of one node, and how the field's text becomes a literal.
 *
 * [literalFor] returns null for text that is not a value yet - an empty field, a lone `-`. That null is what makes an
 * emptied field commit as a cancel rather than pinning whatever it last parsed.
 */
internal class InspectorValueEdit(
    val node: DOMNode,
    val property: StyleProperty,
    val literalFor: (String) -> String?,
)

/**
 * The DevTools edit contract for inspector editors: Escape cancels the edit, Enter and click-away commit it.
 *
 * Edits apply live, one keystroke at a time, so cancelling means undoing writes that have already happened. What is
 * restored is the **override expression** captured before the first write - not the number the field used to show.
 * When the property had no inspector override at all, cancelling removes the one the edit created; writing the old
 * number back would instead pin an override the element never had.
 *
 * One slot, bound to the field that opened it. It is owned by the inspector entry rather than by a build closure,
 * because every rebuild replaces the field's handlers while the session has to outlive them.
 *
 * Library inputs are deliberately not part of this: Escape on a plain text field keeps its text, as an HTML input does,
 * and only blurs - through DSGL's own library-wide Escape rule, which HTML does not have.
 */
internal class InspectorEditSession {
    private class ActiveEdit(
        val fieldKey: Any,
        val edit: InspectorValueEdit,
        val target: Any,
        val before: StyleExpression?,
        val textBefore: String,
    ) {
        var written: String? = null
    }

    private var active: ActiveEdit? = null

    /** True while [fieldKey]'s edit is open. */
    fun isOpenFor(fieldKey: Any?): Boolean = fieldKey != null && active?.fieldKey == fieldKey

    val isOpen: Boolean
        get() = active != null

    /** Applies [text] live, opening the session on the first keystroke of an edit. */
    fun input(
        fieldKey: Any,
        edit: InspectorValueEdit,
        text: String,
        textBefore: String,
    ) {
        val target = StyleEngine.inspectorOverrideTarget(edit.node)
        val open =
            active?.takeIf { it.fieldKey == fieldKey && it.target == target && it.edit.property == edit.property }
                ?: ActiveEdit(
                    fieldKey = fieldKey,
                    edit = edit,
                    target = target,
                    before = StyleEngine.inspectorOverrideFor(target, edit.property),
                    textBefore = textBefore,
                ).also { active = it }
        val literal = open.edit.literalFor(text) ?: return
        write(open, literal)
    }

    /** Undoes [fieldKey]'s edit. Returns the text the field showed before it began, or null if nothing was open. */
    fun cancel(fieldKey: Any): String? {
        val closing = active?.takeIf { it.fieldKey == fieldKey } ?: return null
        active = null
        restore(closing)
        return closing.textBefore
    }

    /**
     * Keeps [fieldKey]'s edit. An emptied field, or one back at its starting text, counts as a cancel - returning the
     * text to settle back into the field, exactly as [cancel] does. Returns null when the edit was kept.
     */
    fun commit(fieldKey: Any, text: String): String? {
        val closing = active?.takeIf { it.fieldKey == fieldKey } ?: return null
        active = null
        val literal = closing.edit.literalFor(text)
        if (literal == null || text == closing.textBefore) {
            restore(closing)
            return closing.textBefore
        }
        write(closing, literal)
        return null
    }

    /** Drops the session without restoring anything - for when its field is gone and no event will close it. */
    fun abandon() {
        active = null
    }

    private fun write(open: ActiveEdit, literal: String) {
        if (literal == open.written) return
        StyleEngine
            .setInspectorOverrideLiteral(open.target, open.edit.property, literal)
            .onSuccess { open.written = literal }
    }

    private fun restore(closing: ActiveEdit) {
        if (closing.written == null) return
        // Runs inside a key or blur listener; a validation surprise must not escape into the input pipeline.
        runCatching {
            val before = closing.before
            if (before == null) {
                StyleEngine.clearInspectorOverride(closing.target, closing.edit.property)
            } else {
                StyleEngine.setInspectorOverride(closing.target, closing.edit.property, before)
            }
        }
    }
}

/**
 * Binds a text field to [session] under the inspector edit contract.
 *
 * Sets `onInput`, `onKeyDown` and `onFocusLose`, so an editor must not set those itself - the last assignment wins.
 * Commits happen on Enter and on focus loss, never from `onValueChange`: the change tracker re-baselines *after* its
 * change callback returns, which would undo a rollback performed there.
 */
internal fun ComponentProps.bindInspectorEdit(session: InspectorEditSession, fieldKey: Any, edit: InspectorValueEdit) {
    onInput = { event ->
        (event.target as? SingleLineInputNode)?.let { field ->
            session.input(fieldKey, edit, event.value, field.committedText)
        }
    }
    onKeyDown = { event ->
        (event.target as? SingleLineInputNode)?.let { field ->
            when (event.keyCode) {
                // Left uncancelled: the surface router's own Escape rule blurs the field once this has restored it.
                KeyCodes.ESCAPE -> session.cancel(fieldKey)?.let(field::settleText)
                // The field has already run its own Enter handling by now. Focus stays, so a following Escape still
                // lands on the field instead of falling through to the screen.
                KeyCodes.ENTER -> session.commit(fieldKey, field.text)?.let(field::settleText)
            }
        }
    }
    onFocusLose = { event ->
        (event.target as? SingleLineInputNode)?.let { field ->
            session.commit(fieldKey, field.text)?.let(field::settleText)
        }
    }
}
