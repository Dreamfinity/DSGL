package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Proves the hook layer resolves and persists state through a [HookOwner] that is NOT a [DsglWindow],
 * which is the acceptance criterion for decoupling hook ownership from the window type.
 */
class HookOwnerIntegrationTests {
    /** Minimal non-window [HookOwner]: owns a runtime and records change notifications. */
    private class StubHookOwner : HookOwner() {
        private val runtime = ComponentHookRuntime()

        var changeCount: Int = 0
            private set

        override fun hookRuntime(): ComponentHookRuntime = runtime

        override fun onHookStateChanged() {
            changeCount += 1
        }
    }

    @Test
    fun `useState resolves and persists across renders through a non-window HookOwner`() {
        val owner = StubHookOwner()

        renderSession(owner) {
            var count by UiScope(ContainerNode(), owner).useState(0)
            assertEquals(0, count)
            count = 42
        }
        assertEquals(1, owner.changeCount)

        renderSession(owner) {
            val count by UiScope(ContainerNode(), owner).useState(0)
            assertEquals(42, count)
        }
    }

    @Test
    fun `hook state does not leak across distinct non-window HookOwners`() {
        val first = StubHookOwner()
        val second = StubHookOwner()

        renderSession(first) {
            var count by UiScope(ContainerNode(), first).useState(0)
            count = 5
            assertEquals(5, count)
        }

        renderSession(second) {
            val count by UiScope(ContainerNode(), second).useState(0)
            assertEquals(0, count)
        }
    }

    private fun renderSession(owner: HookOwner, block: () -> Unit) {
        val runtime = owner.hookRuntime()
        runtime.beginRender(owner)
        try {
            block()
        } finally {
            runtime.endRender()
        }
    }
}
