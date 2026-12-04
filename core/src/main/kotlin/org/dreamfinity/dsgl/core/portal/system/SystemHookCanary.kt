package org.dreamfinity.dsgl.core.portal.system

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState

private val canaryEnabled: Boolean =
    java.lang.Boolean
        .getBoolean("dsgl.hooks.canary")

internal fun UiScope.systemHookCanary() {
    if (!canaryEnabled) {
        return
    }
    val label by useState("dsgl: system hooks ok")
    text(label, { this.key = "dsgl-system-hook-canary" })
}
