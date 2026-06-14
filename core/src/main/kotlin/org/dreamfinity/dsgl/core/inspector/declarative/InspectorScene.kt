package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime

internal class InspectorScene {
    var root: DOMNode? = null
    var layoutRevision: Long = 0L
    var hookRuntime: ComponentHookRuntime? = null
}
