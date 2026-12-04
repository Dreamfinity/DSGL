package org.dreamfinity.dsgl.core.dom.reconcile

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.NumberInputNode
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseWheelEvent
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * `NumberInputNode` used to sit in `DomReconciler.isReplaceOnlyType`, so it was detached and replaced on every
 * reconcile and `syncEditablePropsFrom` was never reached for it. These tests pin the reuse path that replaced it.
 *
 * Every test asserts identity **first**: without that, a test would pass just as happily against the old
 * replace-everything behaviour and prove nothing.
 */
class NumberInputReconcileTests {
    @AfterTest
    fun clearFocus() {
        FocusManager.clearFocus()
    }

    @Test
    fun `a number input is reused rather than replaced`() {
        val current = ContainerNode(key = "root")
        val retained = NumberInputNode(value = 1L, min = 0L, max = 10L, key = "n").applyParent(current)

        val template = ContainerNode(key = "root")
        NumberInputNode(value = 5L, min = 0L, max = 10L, key = "n").applyParent(template)

        DomReconciler.reconcile(current, template)

        assertSame(retained, current.children.single())
    }

    @Test
    fun `reconciling refreshes value, min and max on the reused node`() {
        val current = ContainerNode(key = "root")
        val retained = NumberInputNode(value = 1L, min = 0L, max = 10L, key = "n").applyParent(current)

        val template = ContainerNode(key = "root")
        NumberInputNode(value = 5L, min = -20L, max = 99L, key = "n").applyParent(template)

        DomReconciler.reconcile(current, template)

        val after = current.children.single() as NumberInputNode
        assertSame(retained, after)
        assertEquals(5L, after.value)
        assertEquals(-20L, after.min)
        assertEquals(99L, after.max)
        assertEquals("5", after.text)
    }

    @Test
    fun `the sync copies the template verbatim instead of routing through setValue`() {
        // The constructor does not clamp, so a fresh template node here holds 500 with text "500". Reuse must match
        // that exactly. Routing the sync through `setValue` would clamp to 100 and rewrite `text` - which is also
        // what would trample a user's in-progress "" / "-" / "007" buffer.
        val current = ContainerNode(key = "root")
        val retained = NumberInputNode(value = 1L, min = 0L, max = 100L, key = "n").applyParent(current)

        val template = ContainerNode(key = "root")
        val fresh = NumberInputNode(value = 500L, min = 0L, max = 100L, key = "n").applyParent(template)

        DomReconciler.reconcile(current, template)

        val after = current.children.single() as NumberInputNode
        assertSame(retained, after)
        assertEquals(fresh.value, after.value, "Reuse must leave the same state a replaced node would have had")
        assertEquals(fresh.text, after.text)
    }

    @Test
    fun `a wheel tick after a reconcile increments from the synced value, not a stale one`() {
        val current = ContainerNode(key = "root")
        val retained = NumberInputNode(value = 1L, min = 0L, max = 100L, key = "n").applyParent(current)

        val template = ContainerNode(key = "root")
        NumberInputNode(value = 50L, min = 0L, max = 100L, key = "n").applyParent(template)

        DomReconciler.reconcile(current, template)
        val after = current.children.single() as NumberInputNode
        assertSame(retained, after)

        // WHEEL never auto-focuses, and the node's own handler bails unless it is focused.
        FocusManager.requestFocus(after)
        EventBus.post(MouseWheelEvent(mouseX = 0, mouseY = 0, dWheel = 120).also { it.target = after })

        assertEquals(51L, after.value, "The increment base must be the synced value, not the pre-reconcile one")
    }
}
