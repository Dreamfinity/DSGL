package org.dreamfinity.dsgl.core.dom.reconcile

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.DateInputNode
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

/**
 * `DateInputNode` used to sit in `DomReconciler.isReplaceOnlyType` alongside `NumberInputNode`, so its `value` and
 * `zoneId` could never go stale - the whole node was thrown away each reconcile. These pin the reuse path.
 *
 * Identity is asserted **first** in every test: otherwise they would pass against the old replace-everything
 * behaviour and prove nothing.
 */
class DateInputReconcileTests {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val epoch: Instant = Instant.parse("2020-01-02T03:04:00Z")
    private val later: Instant = Instant.parse("2021-06-07T08:09:00Z")

    @Test
    fun `a date input is reused rather than replaced`() {
        val current = ContainerNode(key = "root")
        val retained = DateInputNode(value = epoch, zoneId = utc, key = "d").applyParent(current)

        val template = ContainerNode(key = "root")
        DateInputNode(value = later, zoneId = utc, key = "d").applyParent(template)

        DomReconciler.reconcile(current, template)

        assertSame(retained, current.children.single())
    }

    @Test
    fun `reconciling refreshes value and zoneId on the reused node`() {
        val current = ContainerNode(key = "root")
        val retained = DateInputNode(value = epoch, zoneId = utc, key = "d").applyParent(current)

        val template = ContainerNode(key = "root")
        val zone = ZoneId.of("Europe/Berlin")
        DateInputNode(value = later, zoneId = zone, key = "d").applyParent(template)

        DomReconciler.reconcile(current, template)

        val after = current.children.single() as DateInputNode
        assertSame(retained, after)
        assertEquals(later, after.value)
        assertEquals(zone, after.zoneId)
    }

    @Test
    fun `the reused node shows the template's formatted text`() {
        // `text` is derived from `value` only in `init`, but the template ran that same `init`, so the base class
        // caret guard copying `text` is enough - no re-formatting belongs in the sync.
        val current = ContainerNode(key = "root")
        val retained = DateInputNode(value = epoch, zoneId = utc, key = "d").applyParent(current)
        val before = retained.text

        val template = ContainerNode(key = "root")
        val fresh = DateInputNode(value = later, zoneId = utc, key = "d").applyParent(template)
        assertNotEquals(before, fresh.text, "Fixture must actually change the rendered date")

        DomReconciler.reconcile(current, template)

        val after = current.children.single() as DateInputNode
        assertSame(retained, after)
        assertEquals(fresh.text, after.text, "Reuse must leave the same state a replaced node would have had")
    }

    @Test
    fun `a zone change alone still refreshes the rendered text`() {
        val current = ContainerNode(key = "root")
        val retained = DateInputNode(value = epoch, zoneId = utc, key = "d").applyParent(current)

        val template = ContainerNode(key = "root")
        val zone = ZoneId.of("Europe/Berlin")
        val fresh = DateInputNode(value = epoch, zoneId = zone, key = "d").applyParent(template)
        assertNotEquals(retained.text, fresh.text, "Berlin is offset from UTC, so the formatted text must differ")

        DomReconciler.reconcile(current, template)

        val after = current.children.single() as DateInputNode
        assertSame(retained, after)
        assertEquals(zone, after.zoneId)
        assertEquals(fresh.text, after.text)
    }
}
