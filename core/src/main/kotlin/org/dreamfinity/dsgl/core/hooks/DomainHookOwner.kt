package org.dreamfinity.dsgl.core.hooks

/**
 * Non-window [HookOwner] for a screen domain. Owns its own [ComponentHookRuntime], so distinct instances keep
 * their hook state isolated by identity, and exposes the same begin/end/commit/discard/dispose lifecycle as a
 * window so a host can drive its render-build the same way. [onInvalidate] runs on hook-state changes for the
 * host to mark the domain dirty.
 */
internal class DomainHookOwner(
    private val onInvalidate: () -> Unit,
) : HookOwner() {
    private val componentHookRuntime: ComponentHookRuntime = ComponentHookRuntime()

    fun beginRenderBuild(mode: HookRenderSessionMode = HookRenderSessionMode.Normal) {
        componentHookRuntime.beginRender(this, mode)
    }

    fun endRenderBuild() {
        componentHookRuntime.endRender()
    }

    fun commitRenderBuild() {
        componentHookRuntime.commitPostRenderEffects()
    }

    fun discardRenderBuild() {
        componentHookRuntime.discardPostRenderEffects()
    }

    fun disposeHookRuntime() {
        componentHookRuntime.disposeAll()
    }

    override fun onHookStateChanged() {
        onInvalidate()
    }

    override fun hookRuntime(): ComponentHookRuntime = componentHookRuntime
}
