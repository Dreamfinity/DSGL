package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.hooks.ref.Ref

internal data class HookCellSnapshot(
    val name: String,
    val kind: String,
    val typeLabel: String,
    val valuePreview: String,
)

internal data class ComponentSnapshot(
    val path: String,
    val parentPath: String?,
    val label: String,
    val depth: Int,
    val hooks: List<HookCellSnapshot>,
    val instanceId: ComponentInstanceId? = null,
)

internal data class ComponentTreeSnapshot(
    val components: List<ComponentSnapshot>,
)

internal data class ComponentRenderStat(
    val path: String,
    val label: String,
    val depth: Int,
    val renderCount: Long,
    val lastRenderedEpoch: Long,
)

internal data class RenderProfileSnapshot(
    val profiling: Boolean,
    val currentEpoch: Long,
    val lastRenderDurationNanos: Long,
    val components: List<ComponentRenderStat>,
)

internal fun orderRenderStatsByCost(stats: List<ComponentRenderStat>): List<ComponentRenderStat> =
    stats.sortedWith(compareByDescending<ComponentRenderStat> { it.renderCount }.thenBy { it.path })

internal fun formatDurationNanos(nanos: Long): String {
    if (nanos <= 0L) return "0 us"
    val micros = nanos / NANOS_PER_MICRO
    return if (micros < MICROS_PER_MILLI) "$micros us" else "${micros / MICROS_PER_MILLI} ms"
}

internal fun hookCellSnapshot(name: String, entry: HookEntry): HookCellSnapshot =
    HookCellSnapshot(
        name = name,
        kind = hookKindLabel(entry.kind),
        typeLabel = entry.signature.diagnosticLabel(),
        valuePreview = formatHookValue(unwrapHookValue(entry.value)),
    )

internal fun unwrapHookValue(value: Any?): Any? =
    when (value) {
        is HookStateCell<*> -> value.read()
        is MemoHookCell<*> -> value.read()
        is Ref<*> -> value.current
        else -> value
    }

internal fun prettyComponentLabel(name: String, debugLabel: String): String {
    val pretty = prettyComponentName(name)
    val key = explicitKeyOf(debugLabel)
    return if (key != null) "$pretty[$key]" else pretty
}

internal fun prettyComponentName(rawName: String): String {
    if (!rawName.startsWith(INFERRED_PREFIX)) return rawName
    val method = rawName.removePrefix(INFERRED_PREFIX).substringAfterLast('_')
    return if (method.isEmpty()) rawName else method.replaceFirstChar(Char::uppercaseChar)
}

private fun explicitKeyOf(debugLabel: String): String? {
    val start = debugLabel.indexOf(KEY_MARKER)
    if (start < 0) return null
    val end = debugLabel.lastIndexOf(']')
    if (end <= start + KEY_MARKER.length) return null
    return debugLabel.substring(start + KEY_MARKER.length, end)
}

internal fun buildComponentTreeSnapshot(components: List<ComponentSnapshot>): ComponentTreeSnapshot =
    ComponentTreeSnapshot(orderComponentsDepthFirst(components))

internal fun orderComponentsDepthFirst(components: List<ComponentSnapshot>): List<ComponentSnapshot> {
    val childrenByParent = LinkedHashMap<String?, MutableList<ComponentSnapshot>>()
    components.forEach { component ->
        childrenByParent.getOrPut(component.parentPath) { ArrayList() }.add(component)
    }
    val knownPaths = components.mapTo(HashSet()) { it.path }
    val visited = HashSet<String>()
    val ordered = ArrayList<ComponentSnapshot>(components.size)
    components
        .filter { it.parentPath == null || it.parentPath !in knownPaths }
        .forEach { root -> appendComponentSubtree(root, childrenByParent, visited, ordered) }
    components.forEach { component ->
        if (visited.add(component.path)) {
            ordered.add(component)
        }
    }
    return ordered
}

private fun appendComponentSubtree(
    component: ComponentSnapshot,
    childrenByParent: Map<String?, List<ComponentSnapshot>>,
    visited: MutableSet<String>,
    out: MutableList<ComponentSnapshot>,
) {
    if (!visited.add(component.path)) return
    out.add(component)
    childrenByParent[component.path]?.forEach { child ->
        appendComponentSubtree(child, childrenByParent, visited, out)
    }
}

internal fun hookKindLabel(kind: HookEntryKind): String =
    when (kind) {
        HookEntryKind.State -> "state"
        HookEntryKind.Ref -> "ref"
        HookEntryKind.Reducer -> "reducer"
        HookEntryKind.Memo -> "memo"
        HookEntryKind.Effect -> "effect"
        HookEntryKind.CustomScope -> "scope"
        HookEntryKind.Custom -> "custom"
    }

internal fun formatHookValue(value: Any?): String {
    val raw =
        when (value) {
            null -> "null"
            is String -> "\"$value\""
            else -> value.toString()
        }
    return if (raw.length > MAX_HOOK_VALUE_LENGTH) {
        raw.take(MAX_HOOK_VALUE_LENGTH - ELLIPSIS.length) + ELLIPSIS
    } else {
        raw
    }
}

private const val MAX_HOOK_VALUE_LENGTH: Int = 80
private const val ELLIPSIS: String = "..."
private const val INFERRED_PREFIX: String = "inferred_"
private const val KEY_MARKER: String = "[key="
private const val NANOS_PER_MICRO: Long = 1_000L
private const val MICROS_PER_MILLI: Long = 1_000L
