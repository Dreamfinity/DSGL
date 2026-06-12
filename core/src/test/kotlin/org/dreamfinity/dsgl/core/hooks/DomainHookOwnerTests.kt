package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Validates that a per-domain [DomainHookOwner] runs hooks with isolated state, fires invalidation on real
 * changes, and runs effect cleanups on dispose
 */
class DomainHookOwnerTests {
    @Test
    fun `hook state is isolated between distinct domain owners`() {
        val first = DomainHookOwner(onInvalidate = {})
        val second = DomainHookOwner(onInvalidate = {})

        render(first) {
            var count by useState(0)
            count = 7
        }
        render(second) {
            val count by useState(0)
            assertEquals(0, count)
        }
    }

    @Test
    fun `a changed state write invokes onInvalidate exactly once`() {
        var changes = 0
        val owner = DomainHookOwner(onInvalidate = { changes += 1 })

        render(owner) {
            var count by useState(0)
            count = 1
            count = 1
        }

        assertEquals(1, changes)
    }

    @Test
    fun `disposeHookRuntime runs committed effect cleanups`() {
        var cleaned = 0
        val owner = DomainHookOwner(onInvalidate = {})

        render(owner) {
            useEffect {
                onDispose { cleaned += 1 }
            }
        }
        assertEquals(0, cleaned)

        owner.disposeHookRuntime()
        assertEquals(1, cleaned)
    }

    private fun render(owner: DomainHookOwner, block: UiScope.() -> Unit) {
        owner.beginRenderBuild()
        try {
            UiScope(ContainerNode(), owner).block()
        } finally {
            owner.endRenderBuild()
        }
        owner.commitRenderBuild()
    }
}
