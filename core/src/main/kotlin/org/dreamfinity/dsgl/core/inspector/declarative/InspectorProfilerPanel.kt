package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.hooks.ComponentRenderStat
import org.dreamfinity.dsgl.core.hooks.RenderProfileSnapshot
import org.dreamfinity.dsgl.core.hooks.formatDurationNanos
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.Overflow
import org.dreamfinity.dsgl.core.style.TextWrap

internal fun UiScope.inspectorProfilerPanel(scene: InspectorScene) {
    val profile = scene.hookRuntime?.inspectRenderProfile()
    div({
        key = "dsgl-inspector-profiler"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Column
            flexGrow = 1f
            minHeight = 0.px
            gap = ROW_GAP.px
            overflow = Overflow.Auto
            padding = 4.px
        }
    }) {
        if (profile == null) {
            hint("dsgl-inspector-profiler-empty", "No component runtime.")
        } else {
            profilerSummary(profile)
            if (profile.components.isEmpty()) {
                hint("dsgl-inspector-profiler-no-components", "No components rendered yet.")
            } else {
                profile.components.forEach { stat -> profilerRow(stat) }
            }
        }
    }
}

private fun UiScope.profilerSummary(profile: RenderProfileSnapshot) {
    val duration = formatDurationNanos(profile.lastRenderDurationNanos)
    val summary = "last render: $duration | rebuilds: ${profile.currentEpoch}"
    text(summary, {
        key = "dsgl-inspector-profiler-summary"
        style = {
            color = SUMMARY_COLOR
            fontSize = ROW_FONT.px
            textWrap = TextWrap.NoWrap
        }
    })
}

private fun UiScope.profilerRow(stat: ComponentRenderStat) {
    div({
        key = "prof-row:${stat.path}"
        style = {
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            gap = HOOK_GAP.px
        }
    }) {
        text(stat.label, {
            key = "prof-label:${stat.path}"
            style = {
                color = LABEL_COLOR
                fontSize = ROW_FONT.px
                flexGrow = 1f
                textWrap = TextWrap.NoWrap
            }
        })
        text("x${stat.renderCount}", {
            key = "prof-count:${stat.path}"
            style = {
                color = COUNT_COLOR
                fontSize = ROW_FONT.px
                textWrap = TextWrap.NoWrap
            }
        })
    }
}

private fun UiScope.hint(nodeKey: String, message: String) {
    text(message, {
        key = nodeKey
        style = {
            color = HINT_COLOR
            fontSize = ROW_FONT.px
            textWrap = TextWrap.Wrap
        }
    })
}

private const val ROW_GAP: Int = 2
private const val HOOK_GAP: Int = 8
private const val ROW_FONT: Int = 24
private const val SUMMARY_COLOR: Int = 0xFF9FB0C2.toInt()
private const val LABEL_COLOR: Int = 0xFFC8D2DE.toInt()
private const val COUNT_COLOR: Int = 0xFFE6EDF6.toInt()
private const val HINT_COLOR: Int = 0xFF8A98A8.toInt()
