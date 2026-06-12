package org.dreamfinity.dsgl.core.hooks

/**
 * Owner of a hook render session: supplies the [ComponentHookRuntime] that resolves hook state and is
 * notified when that state changes so it can request a rebuild.
 *
 * [org.dreamfinity.dsgl.core.DsglWindow] extends this, but ownership is deliberately separate from the window
 * type so non-window render sessions (screen domains) can own hooks too. The type is public so the hook DSL
 * can name it; its members stay internal so the runtime hand-off does not leak.
 */
abstract class HookOwner {
    internal abstract fun hookRuntime(): ComponentHookRuntime

    internal abstract fun onHookStateChanged()
}
