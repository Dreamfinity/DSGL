package org.dreamfinity.dsgl.core

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime
import org.dreamfinity.dsgl.core.hooks.HookOwner
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import org.dreamfinity.dsgl.core.host.DsglWindowHost
import java.time.Instant
import java.time.ZoneId

/**
 * Version-agnostic window definition. Platform hosts own the UI lifecycle.
 *
 * Implement [render] to return a [DomTree].
 *
 * Use [state] for window-owned state and [UiScope] hooks for component-local state.
 * This class is expected to be used on the client/UI thread of the host platform.
 */
abstract class DsglWindow : HookOwner() {
    private var invalidator: (() -> Unit)? = null
    private val componentHookRuntime: ComponentHookRuntime = ComponentHookRuntime()

    /**
     * Called by platform hosts to connect this window to a host implementation.
     */
    fun attachHost(host: DsglWindowHost) {
        invalidator = { host.requestRebuild("state") }
    }

    /** Records the open time for date/time controls. */
    @Suppress("UnusedParameter", "EmptyFunctionBlock")
    fun markOpened(instant: Instant, zoneId: ZoneId) {
    }

    /** Requests a rebuild of the DOM tree. */
    protected fun invalidate() {
        invalidator?.invoke()
    }

    /**
     * Creates window-owned observable state that triggers [invalidate] on change.
     *
     * This is intentionally separate from component-local hook state.
     */
    fun <T> state(initial: T): MutableState<T> = mutableStateOf(initial) { invalidate() }

    /** Build the current UI tree. Called by the host on rebuild. */
    abstract fun render(): DomTree

    /**
     * Builds a tree bound to this window so UiScope hook APIs can resolve the owning runtime.
     */
    protected fun ui(block: UiScope.() -> Unit): DomTree = ui(this, block)

    /**
     * Builds a tree from a custom root bound to this window.
     */
    protected fun ui(root: DOMNode, block: UiScope.() -> Unit): DomTree = ui(this, root, block)

    /** Lifecycle callback when the UI is opened by the host. */
    open fun onOpen() {}

    /** Lifecycle callback when the UI is closed by the host. */
    open fun onClose() {}

    /** Called when the host viewport changes. */
    open fun onResize(width: Int, height: Int) {}

    /** Raw mouse click hook at the host level. */
    open fun onClick(x: Int, y: Int, button: Int) {}

    /** Raw key input hook at the host level. */
    open fun onKeyTyped(typedChar: Char, keyCode: Int) {}

    /** Called every host frame before draw/rebuild decisions. */
    open fun onFrame(frameTimeMs: Long) {}

    /**
     * Called every render frame with delta-time in seconds.
     * [dtSeconds] is the primary timing source; [partialTicks] is host-provided interpolation hint.
     */
    open fun tick(dtSeconds: Float, partialTicks: Float?) {}

    /**
     * When true, the host will rebuild the tree on resize.
     */
    open val rebuildOnResize: Boolean
        get() = false

    /**
     * Host lifecycle hook: starts a hook render session before calling [render].
     */
    fun beginRenderBuild(mode: HookRenderSessionMode = HookRenderSessionMode.Normal) {
        componentHookRuntime.beginRender(this, mode)
    }

    /**
     * Host lifecycle hook: closes the hook render session after [render]. Dropping the hook state the render no longer
     * uses waits for [commitRenderBuild] - or, when the host neither commits nor discards, the next
     * [beginRenderBuild]. [discardRenderBuild] keeps that state.
     */
    fun endRenderBuild() {
        componentHookRuntime.endRender()
    }

    /**
     * Host lifecycle hook: commits the last render - drops the hook state it no longer uses, then runs its effects -
     * for the last successful tree commit.
     */
    fun commitRenderBuild() {
        componentHookRuntime.commitPostRenderEffects()
    }

    /**
     * Host lifecycle hook: discards an aborted/failed render attempt. Its effects do not run, the hook state it did
     * not reach is kept, and the components and hooks it created are dropped again; values it wrote into existing
     * state stay written.
     */
    fun discardRenderBuild() {
        componentHookRuntime.discardPostRenderEffects()
    }

    /**
     * Host lifecycle hook: disposes all hook-local runtime state for this window instance.
     */
    fun disposeHookRuntime() {
        componentHookRuntime.disposeAll()
    }

    override fun onHookStateChanged() {
        invalidate()
    }

    override fun hookRuntime(): ComponentHookRuntime = componentHookRuntime
}
