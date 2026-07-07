package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot

internal class VisibleComponentRow(
    val component: ComponentSnapshot,
    val depth: Int,
    val hasChildren: Boolean,
)
