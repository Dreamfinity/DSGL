package org.dreamfinity.dsgl.core.dom.elements

import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.Events
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseWheelEvent

/**
 * Numeric input node.
 */
class NumberInputNode(
    value: Long = 0L,
    placeholder: String = "",
    var min: Long? = null,
    var max: Long? = null,
    key: Any? = null,
) : SingleLineInputNode(value.toString(), placeholder, key) {
    private val initialValue: Long = value
    var value: Long = initialValue
        private set

    init {
        EventBus.run {
            this@NumberInputNode.addEventListener(Events.WHEEL) { event: MouseWheelEvent ->
                if (!FocusManager.isFocused(this@NumberInputNode)) return@addEventListener
                val delta = if (event.dWheel > 0) 1L else -1L
                val previous = text
                setValue(this@NumberInputNode.value + delta)
                notifyUserValueChanged(previous)
                event.cancelled = true
            }
        }
    }

    override fun canAcceptText(next: String): Boolean {
        if (!super.canAcceptText(next)) return false
        if (next.isEmpty() || next == "-") return true
        return next.toLongOrNull() != null
    }

    override fun applyText(next: String) {
        text = next
        val parsed = next.toLongOrNull()
        if (parsed != null) {
            setValue(parsed)
        }
    }

    override fun currentParsedValue(): Any? = text.toLongOrNull()

    /**
     * `super` runs first so the caret guard owns `text`; the subclass state is then copied verbatim.
     *
     * Deliberately not routed through [setValue]: that clamps and rewrites `text` unconditionally, which would both
     * fight the guard `super` just applied and normalise a user's in-progress `""`, `"-"` or `"007"` buffer. It is
     * also deliberately unclamped - the constructor does not clamp either, so a template built outside its own
     * bounds keeps that value today, and reuse must not quietly start differing from replacement.
     */
    override fun syncEditablePropsFrom(template: SingleLineInputNode) {
        super.syncEditablePropsFrom(template)
        if (template !is NumberInputNode) return
        min = template.min
        max = template.max
        value = template.value
    }

    private fun setValue(next: Long) {
        var clamped = next
        if (min != null && clamped < min!!) clamped = min!!
        if (max != null && clamped > max!!) clamped = max!!
        this.value = clamped
        text = this.value.toString()
    }
}
