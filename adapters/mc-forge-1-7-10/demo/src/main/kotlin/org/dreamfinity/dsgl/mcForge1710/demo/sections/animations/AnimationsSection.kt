package org.dreamfinity.dsgl.mcForge1710.demo.sections.animations

import org.dreamfinity.dsgl.core.animation.*
import org.dreamfinity.dsgl.core.dom.elements.InputType
import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.JustifyContent
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

private const val MIN_DURATION_MS = 200
private const val MAX_DURATION_MS = 6000
private const val DEFAULT_DURATION_MS = 1400L
private const val DEFAULT_BEZIER_X1 = 17L
private const val DEFAULT_BEZIER_Y = 67L
private const val DEFAULT_BEZIER_X2 = 83L

private val easingOptions: List<Pair<String, Easing>> =
    listOf(
        "linear" to Easings.LINEAR,
        "ease" to Easings.EASE,
        "ease-in" to Easings.EASE_IN,
        "ease-out" to Easings.EASE_OUT,
        "ease-in-out" to Easings.EASE_IN_OUT,
    )

private val directionOptions: List<AnimationDirection> =
    listOf(
        AnimationDirection.Normal,
        AnimationDirection.Reverse,
        AnimationDirection.Alternate,
        AnimationDirection.AlternateReverse,
    )

private val fillModeOptions: List<AnimationFillMode> =
    listOf(
        AnimationFillMode.None,
        AnimationFillMode.Forwards,
        AnimationFillMode.Backwards,
        AnimationFillMode.Both,
    )

/** The four slider-driven control points of the custom cubic-bezier easing. */
private data class BezierPoints(
    val x1: Long,
    val y1: Long,
    val x2: Long,
    val y2: Long,
)

/** Everything derived from the raw control state, resolved once per render. */
private data class AnimationConfig(
    val duration: Int,
    val easing: Easing,
    val easingName: String,
    val easingOptionCount: Int,
    val direction: AnimationDirection,
    val fillMode: AnimationFillMode,
    val playState: AnimationPlayState,
    val iterations: IterationCount,
)

/** The six control-row actions, bundled so the controls component keeps a short signature. */
private data class AnimationControlActions(
    val onToggle: () -> Unit,
    val onPause: () -> Unit,
    val onIterations: () -> Unit,
    val onEasing: () -> Unit,
    val onDirection: () -> Unit,
    val onFill: () -> Unit,
)

@UiComponent
fun UiScope.animationsSection(onInfo: (String) -> Unit) {
    var animationsToggle by useState(false)
    var animationsHover by useState(false)
    var animationsPaused by useState(false)
    var animationsDurationMs by useState(DEFAULT_DURATION_MS)
    var animationsUseInfinite by useState(true)
    var animationsEasingIndex by useState(0)
    var animationsDirectionIndex by useState(0)
    var animationsFillModeIndex by useState(0)
    var animationsBezierX1 by useState(DEFAULT_BEZIER_X1)
    var animationsBezierY1 by useState(DEFAULT_BEZIER_Y)
    var animationsBezierX2 by useState(DEFAULT_BEZIER_X2)
    var animationsBezierY2 by useState(DEFAULT_BEZIER_Y)

    val bezier = BezierPoints(animationsBezierX1, animationsBezierY1, animationsBezierX2, animationsBezierY2)
    val config =
        animationConfigOf(
            durationMs = animationsDurationMs,
            easingIndex = animationsEasingIndex,
            directionIndex = animationsDirectionIndex,
            fillIndex = animationsFillModeIndex,
            paused = animationsPaused,
            infinite = animationsUseInfinite,
            bezier = bezier,
        )

    div({
        key = "section.animations"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        animationsIntro()
        animationsControls(
            toggle = animationsToggle,
            paused = animationsPaused,
            infinite = animationsUseInfinite,
            config = config,
            actions =
                AnimationControlActions(
                    onToggle = {
                        animationsToggle = !animationsToggle
                        onInfo("Animation retarget toggle=$animationsToggle")
                    },
                    onPause = { animationsPaused = !animationsPaused },
                    onIterations = { animationsUseInfinite = !animationsUseInfinite },
                    onEasing = {
                        animationsEasingIndex = (animationsEasingIndex + 1) % config.easingOptionCount
                    },
                    onDirection = {
                        animationsDirectionIndex = (animationsDirectionIndex + 1) % directionOptions.size
                    },
                    onFill = {
                        animationsFillModeIndex = (animationsFillModeIndex + 1) % fillModeOptions.size
                    },
                ),
        )
        animationsDurationSlider(animationsDurationMs, config.duration) { next ->
            animationsDurationMs = next
        }
        animationsBezierSliders(
            bezier = bezier,
            onX1 = { next -> animationsBezierX1 = next },
            onY1 = { next -> animationsBezierY1 = next },
            onX2 = { next -> animationsBezierX2 = next },
            onY2 = { next -> animationsBezierY2 = next },
        )
        animationsCards(animationsToggle, animationsHover, config) { next -> animationsHover = next }
        animationsDebugText(animationsHover, animationsToggle, animationsUseInfinite, config)
    }
}

@UiComponent
private fun UiScope.animationsIntro() {
    text("Transforms + Transitions + Keyframes")
    text(
        "Transforms are layout-neutral; hit testing follows transformed geometry.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.animationsControls(
    toggle: Boolean,
    paused: Boolean,
    infinite: Boolean,
    config: AnimationConfig,
    actions: AnimationControlActions,
) {
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (toggle) "Retarget: ON" else "Retarget: OFF", {
            onMouseClick = { actions.onToggle() }
        })
        button(if (paused) "Play" else "Pause", {
            onMouseClick = { actions.onPause() }
        })
        button(if (infinite) "Iterations: inf" else "Iterations: 3", {
            onMouseClick = { actions.onIterations() }
        })
        button("Easing: ${config.easingName}", {
            onMouseClick = { actions.onEasing() }
        })
        button("Dir: ${config.direction.name.lowercase()}", {
            onMouseClick = { actions.onDirection() }
        })
        button("Fill: ${config.fillMode.name.lowercase()}", {
            onMouseClick = { actions.onFill() }
        })
    }
}

@UiComponent
private fun UiScope.animationsDurationSlider(durationMs: Long, duration: Int, onChange: (Long) -> Unit) {
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("duration=$durationMs ms", { style = { color = DEMO_MUTED } })
        input(
            InputType.Range(
                value = duration.toLong(),
                min = MIN_DURATION_MS.toLong(),
                max = MAX_DURATION_MS.toLong(),
                step = 50,
            ),
            {
                key = "animations.duration.slider"
                style = { width = 100.percent }
                onInput = { event ->
                    val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: duration.toLong()
                    onChange(next.coerceIn(MIN_DURATION_MS.toLong(), MAX_DURATION_MS.toLong()))
                }
            },
        )
    }
}

@UiComponent
private fun UiScope.animationsBezierSliders(
    bezier: BezierPoints,
    onX1: (Long) -> Unit,
    onY1: (Long) -> Unit,
    onX2: (Long) -> Unit,
    onY2: (Long) -> Unit,
) {
    bezierSliderRow("Bezier x1=${bezier.x1}", "animations.bezier.x1", bezier.x1, onX1)
    bezierSliderRow("Bezier y1=${bezier.y1}", "animations.bezier.y1", bezier.y1, onY1)
    bezierSliderRow("Bezier x2=${bezier.x2}", "animations.bezier.x2", bezier.x2, onX2)
    bezierSliderRow("Bezier y2=${bezier.y2}", "animations.bezier.y2", bezier.y2, onY2)
}

@UiComponent
private fun UiScope.animationsCards(
    toggle: Boolean,
    hover: Boolean,
    config: AnimationConfig,
    onHoverChange: (Boolean) -> Unit,
) {
    div({
        key = "animations.cards"
        style = {
            width = 100.percent
            padding = 4.px
            gap = 6.px
            backgroundColor = 0xFF222B37.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Row
            alignItems = AlignItems.Center
            justifyContent = JustifyContent.Start
            border {
                width = 1.px
                color = 0xFF3F4D5E.toInt()
            }
        }
    }) {
        animationsTransitionCard(toggle, hover, onHoverChange)
        animationsKeyframesCard(config)
        animationsNestedCard(toggle)
    }
}

@UiComponent
private fun UiScope.animationsTransitionCard(toggle: Boolean, hover: Boolean, onHoverChange: (Boolean) -> Unit) {
    div({
        key = "animations.transition.card"
        onMouseEnter = { onHoverChange(true) }
        onMouseLeave = { onHoverChange(false) }
        style = {
            width = 120.px
            height = 52.px
            backgroundColor = 0xFF2E3C4F.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Column
            transition {
                property(StyleAnimProps.transform, 220, easing = Easings.EASE_IN_OUT)
                property(StyleAnimProps.opacity, 200, easing = Easings.EASE_OUT)
                property(StyleAnimProps.color, 260, easing = Easings.EASE_IN)
            }
            val tx = if (toggle) 20f else 0f
            val lift = if (hover) -8f else 0f
            val scale = if (toggle) 1.08f else 1f
            transform {
                translate(tx, lift)
                scale(scale)
                rotate(if (toggle) 8f else 0f)
            }
            transformOrigin {
                x = 0.5f
                y = 0.5f
            }
            opacity = if (toggle) 0.65f else 1f
            foregroundColor = if (toggle) 0xFFA4F0C2.toInt() else 0xFFEAF3FF.toInt()
            border {
                width = 1.px
                color = 0xFF56677A.toInt()
            }
            padding { all(4.px) }
        }
    }) {
        text("Transition card")
        text("hover + toggle", { style = { color = DEMO_MUTED } })
    }
}

@UiComponent
private fun UiScope.animationsKeyframesCard(config: AnimationConfig) {
    div({
        key = "animations.keyframes.card"
        style = {
            width = 120.px
            height = 52.px
            backgroundColor = 0xFF31313C.toInt()
            display = Display.Flex
            flexDirection = FlexDirection.Column
            animation {
                animation(
                    name = "showcase.spinFade",
                    durationMs = config.duration,
                    easing = config.easing,
                    iterationCount = config.iterations,
                    direction = config.direction,
                    fillMode = config.fillMode,
                    playState = config.playState,
                )
            }
            transformOrigin {
                x = 0.5f
                y = 0.5f
            }
            border {
                width = 1.px
                color = 0xFF5F5F72.toInt()
            }
            padding { all(4.px) }
        }
    }) {
        text("Keyframes card")
        text("spin + fade + color", { style = { color = DEMO_MUTED } })
    }
}

@UiComponent
private fun UiScope.animationsNestedCard(toggle: Boolean) {
    div({
        key = "animations.nested.parent"
        style = {
            width = 110.px
            height = 52.px
            backgroundColor = 0xFF2A3442.toInt()
            padding = 4.px
            transform {
                rotate(if (toggle) 12f else 0f)
            }
            transformOrigin {
                x = 0.5f
                y = 0.5f
            }
            transition {
                property(StyleAnimProps.transform, 260, easing = Easings.EASE_IN_OUT)
            }
            border {
                width = 1.px
                color = 0xFF4C6077.toInt()
            }
        }
    }) {
        div({
            key = "animations.nested.child"
            style = {
                width = 64.px
                height = 22.px
                backgroundColor = 0xFF3F5571.toInt()
                transform {
                    translate(
                        if (toggle) 10f else 0f,
                        if (toggle) 4f else 0f,
                    )
                }
                transition {
                    property(StyleAnimProps.transform, 220, easing = Easings.EASE_OUT)
                }
                border {
                    width = 1.px
                    color = 0xFF7593B8.toInt()
                }
            }
        }) {
            text("Nested", { style = { color = 0xFFEAF3FF.toInt() } })
        }
    }
}

@UiComponent
private fun UiScope.animationsDebugText(
    hover: Boolean,
    toggle: Boolean,
    infinite: Boolean,
    config: AnimationConfig,
) {
    text({
        val debug = StyleAnimationEngine.debugSnapshotForKey("animations.keyframes.card")
        val transitionDebug =
            debug
                ?.activeTransitions
                ?.joinToString(", ")
                .orEmpty()
                .ifBlank { "-" }
        val keyframesDebug =
            debug
                ?.activeKeyframes
                ?.joinToString(", ")
                .orEmpty()
                .ifBlank { "-" }
        val transformDebug =
            debug?.effectiveTransform?.let {
                "tx=${it.translateX},ty=${it.translateY},sx=${it.scaleX},sy=${it.scaleY},rot=${it.rotateDeg}"
            } ?: "-"
        value =
            "debug: hover=$hover toggle=$toggle " +
            "easing=${config.easingName} direction=${config.direction.name} fill=${config.fillMode.name} " +
            "play=${config.playState.name} iterations=${if (infinite) "infinite" else "3"} " +
            "activeTransitions=$transitionDebug activeKeyframes=$keyframesDebug " +
            "effectiveOpacity=${debug?.effectiveOpacity ?: 1f} transform={$transformDebug}"

        style = { color = DEMO_MUTED }
    })
}

/** Resolves the raw control state into the values the cards and the debug line consume. */
private fun animationConfigOf(
    durationMs: Long,
    easingIndex: Int,
    directionIndex: Int,
    fillIndex: Int,
    paused: Boolean,
    infinite: Boolean,
    bezier: BezierPoints,
): AnimationConfig {
    val customBezier =
        cubicBezier(
            bezier.x1.toFloat() / 100f,
            bezier.y1.toFloat() / 100f,
            bezier.x2.toFloat() / 100f,
            bezier.y2.toFloat() / 100f,
        )
    val dynamicEasingOptions =
        easingOptions +
            listOf(
                "custom(${bezier.x1},${bezier.y1},${bezier.x2},${bezier.y2})" to customBezier,
            )
    val resolvedEasing = easingIndex.coerceIn(0, dynamicEasingOptions.lastIndex)
    return AnimationConfig(
        duration = durationMs.toInt().coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
        easing = dynamicEasingOptions[resolvedEasing].second,
        easingName = dynamicEasingOptions[resolvedEasing].first,
        easingOptionCount = dynamicEasingOptions.size,
        direction = directionOptions[directionIndex.coerceIn(0, directionOptions.lastIndex)],
        fillMode = fillModeOptions[fillIndex.coerceIn(0, fillModeOptions.lastIndex)],
        playState = if (paused) AnimationPlayState.Paused else AnimationPlayState.Running,
        iterations = if (infinite) IterationCount.Infinite else IterationCount.Count(3),
    )
}

private fun UiScope.bezierSliderRow(
    label: String,
    key: String,
    value: Long,
    onChange: (Long) -> Unit,
) {
    div({
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text(label, { style = { color = DEMO_MUTED } })
        input(
            InputType.Range(
                value = value,
                min = 0,
                max = 100,
                step = 1,
            ),
            {
                this.key = key
                style = { width = 100.percent }
                onInput = { event ->
                    val next = (event.parsedValue as? Long) ?: event.value.toLongOrNull() ?: value
                    onChange(next.coerceIn(0, 100))
                }
            },
        )
    }
}
