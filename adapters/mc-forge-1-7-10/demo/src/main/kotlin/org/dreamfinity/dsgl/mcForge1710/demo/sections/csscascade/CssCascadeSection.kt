package org.dreamfinity.dsgl.mcForge1710.demo.sections.csscascade

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.core.hooks.useState
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.mcForge1710.demo.support.DEMO_MUTED

@UiComponent
fun UiScope.cssCascadeCombinatorsSection(onLogHook: (String, Event, String?) -> Unit) {
    var cascadeParentDark by useState(false)
    var cascadeRuleAEnabled by useState(true)

    div({
        key = "section.cssCascade"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        cssCascadeIntro()
        cssCascadeControls(
            parentDark = cascadeParentDark,
            ruleAEnabled = cascadeRuleAEnabled,
            onToggleParent = { event ->
                cascadeParentDark = !cascadeParentDark
                onLogHook("css.cascade.toggle.parentClass", event, "dark=$cascadeParentDark")
            },
            onToggleRule = { event ->
                cascadeRuleAEnabled = !cascadeRuleAEnabled
                onLogHook("css.cascade.toggle.ruleBlock", event, "ruleA=$cascadeRuleAEnabled")
            },
        )
        cssCascadeDemoRoot(
            parentThemeClass = if (cascadeParentDark) "dark" else "light",
            ruleBlockClass = if (cascadeRuleAEnabled) "rule-a" else "rule-b",
            onLogHook = onLogHook,
        )
        cssCascadeSiblingDemos(onLogHook)
    }
}

@UiComponent
private fun UiScope.cssCascadeIntro() {
    text(
        "CSS-like cascade demo: descendant/child/sibling selectors, specificity, " +
            "source order, !important, inheritance.",
    )
    text(
        "Use the controls to toggle classes, swap siblings, and insert/remove items.",
        { style = { color = DEMO_MUTED } },
    )
}

@UiComponent
private fun UiScope.cssCascadeControls(
    parentDark: Boolean,
    ruleAEnabled: Boolean,
    onToggleParent: (Event) -> Unit,
    onToggleRule: (Event) -> Unit,
) {
    div({
        key = "section.cssCascade.controls"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button(if (parentDark) "Parent class: dark" else "Parent class: light", {
            key = "section.cssCascade.toggleParentClass"
            onMouseClick = { event -> onToggleParent(event) }
        })
        button(if (ruleAEnabled) "Rule block: A" else "Rule block: B", {
            key = "section.cssCascade.toggleRuleBlock"
            onMouseClick = { event -> onToggleRule(event) }
        })
    }
}

@UiComponent
private fun UiScope.cssCascadeDemoRoot(
    parentThemeClass: String,
    ruleBlockClass: String,
    onLogHook: (String, Event, String?) -> Unit,
) {
    div({
        key = "section.cssCascade.demoRoot"
        className = "cascade-demo-root $parentThemeClass $ruleBlockClass"
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("Inheritance target: this text should inherit parent color class '$parentThemeClass'.")
        text(
            "Descendant vs child: direct item should be green, nested item blue, outside item inherited.",
            { style = { color = DEMO_MUTED } },
        )
        cssCascadeDescendantPanel()
        text("outside .panel item (inherit only)", {
            key = "section.cssCascade.outsideItem"
            className = "item outside-item"
        })
        button("Specificity target #primary.btn", {
            key = "section.cssCascade.primaryBtn"
            id = "primary"
            className = "btn"
            onMouseClick = { event ->
                onLogHook("css.cascade.specificity.target", event, null)
            }
        })
        text("Source order target: later '.order-target' rule should win (green).", {
            key = "section.cssCascade.sourceOrder"
            className = "order-target"
        })
        text("Important target: !important should win (orange).", {
            key = "section.cssCascade.important"
            className = "important-target"
        })
        text("Rule block target: toggles between A/B classes on parent.", {
            key = "section.cssCascade.blockToggle"
            className = "toggle-target"
        })
    }
}

@UiComponent
private fun UiScope.cssCascadeDescendantPanel() {
    div({
        key = "section.cssCascade.panel"
        className = "panel"
        style = {
            gap = 2.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("panel > .item (direct)", {
            key = "section.cssCascade.directItem"
            className = "item direct-item"
        })
        div({
            key = "section.cssCascade.nestedWrap"
            style = {
                gap = 1.px
                display = Display.Flex
                flexDirection = FlexDirection.Column
            }
        }) {
            text("panel .item (nested descendant)", {
                key = "section.cssCascade.nestedItem"
                className = "item nested-item"
            })
        }
    }
}

@UiComponent
private fun UiScope.cssCascadeSiblingDemos(onLogHook: (String, Event, String?) -> Unit) {
    div({
        key = "section.cssCascade.siblings"
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        cssCascadeAdjacentDemo(onLogHook)
        cssCascadeGeneralDemo(onLogHook)
        cssCascadeMixedDemo(onLogHook)
    }
}

@UiComponent
private fun UiScope.cssCascadeAdjacentDemo(onLogHook: (String, Event, String?) -> Unit) {
    var cascadeAdjacentSourceEnabled by useState(true)
    var cascadeAdjacentSwapOrder by useState(false)

    text(
        "Adjacent sibling (+): only immediate .adj-target after .adj-source should change.",
        { style = { color = DEMO_MUTED } },
    )
    div({
        key = "section.cssCascade.adj.controls"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        button(if (cascadeAdjacentSourceEnabled) "Source class: ON" else "Source class: OFF", {
            key = "section.cssCascade.adj.toggleSource"
            onMouseClick = { event ->
                cascadeAdjacentSourceEnabled = !cascadeAdjacentSourceEnabled
                onLogHook(
                    "css.cascade.adj.toggleSource",
                    event,
                    "enabled=$cascadeAdjacentSourceEnabled",
                )
            }
        })
        button(if (cascadeAdjacentSwapOrder) "Order: swapped" else "Order: default", {
            key = "section.cssCascade.adj.swap"
            onMouseClick = { event ->
                cascadeAdjacentSwapOrder = !cascadeAdjacentSwapOrder
                onLogHook("css.cascade.adj.swap", event, "swap=$cascadeAdjacentSwapOrder")
            }
        })
    }
    div({
        key = "section.cssCascade.adj.demo"
        className = "cascade-sibling-adj"
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        adjacentOrderOf(cascadeAdjacentSwapOrder).forEach { item ->
            text(item, {
                key = "section.cssCascade.$item"
                className = adjacentClassNamesOf(item, cascadeAdjacentSourceEnabled)
            })
        }
    }
}

@UiComponent
private fun UiScope.cssCascadeGeneralDemo(onLogHook: (String, Event, String?) -> Unit) {
    var cascadeGeneralWarningIndex by useState(1L)
    var cascadeGeneralInsertExtra by useState(false)

    val generalItems = generalItemsOf(cascadeGeneralInsertExtra)
    val effectiveWarningIndex = effectiveWarningIndexOf(cascadeGeneralWarningIndex, generalItems.size)

    text(
        "General sibling (~): all .gen-target after .warning should change.",
        { style = { color = DEMO_MUTED } },
    )
    div({
        key = "section.cssCascade.gen.controls"
        style = {
            gap = 4.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        button("Move warning", {
            key = "section.cssCascade.gen.moveWarning"
            onMouseClick = { event ->
                val size = generalItems.size.coerceAtLeast(1)
                cascadeGeneralWarningIndex = (cascadeGeneralWarningIndex + 1L) % size
                onLogHook(
                    "css.cascade.gen.moveWarning",
                    event,
                    "index=$cascadeGeneralWarningIndex",
                )
            }
        })
        button(if (cascadeGeneralInsertExtra) "Extra sibling: ON" else "Extra sibling: OFF", {
            key = "section.cssCascade.gen.toggleExtra"
            onMouseClick = { event ->
                cascadeGeneralInsertExtra = !cascadeGeneralInsertExtra
                onLogHook(
                    "css.cascade.gen.toggleExtra",
                    event,
                    "extra=$cascadeGeneralInsertExtra",
                )
            }
        })
    }
    div({
        key = "section.cssCascade.gen.demo"
        className = "cascade-sibling-general"
        style = {
            gap = 3.px
            display = Display.Flex
            flexDirection = FlexDirection.Row
        }
    }) {
        generalItems.forEachIndexed { index, keySuffix ->
            text(keySuffix, {
                key = "section.cssCascade.$keySuffix"
                className = if (index == effectiveWarningIndex) "warning gen-item" else "gen-target gen-item"
            })
        }
    }
}

@UiComponent
private fun UiScope.cssCascadeMixedDemo(onLogHook: (String, Event, String?) -> Unit) {
    var cascadeMixedSpacerEnabled by useState(false)

    text(
        "Mixed chain: .cascade-mixed > .header + .body .title",
        { style = { color = DEMO_MUTED } },
    )
    button(if (cascadeMixedSpacerEnabled) "Spacer: ON (break +)" else "Spacer: OFF (adjacent)", {
        key = "section.cssCascade.mixed.toggleSpacer"
        onMouseClick = { event ->
            cascadeMixedSpacerEnabled = !cascadeMixedSpacerEnabled
            onLogHook(
                "css.cascade.mixed.toggleSpacer",
                event,
                "spacer=$cascadeMixedSpacerEnabled",
            )
        }
    })
    div({
        key = "section.cssCascade.mixed.demo"
        className = "cascade-mixed"
        style = {
            gap = 2.px
            display = Display.Flex
            flexDirection = FlexDirection.Column
        }
    }) {
        text("header", {
            key = "section.cssCascade.mixed.header"
            className = "header"
        })
        if (cascadeMixedSpacerEnabled) {
            text("spacer", {
                key = "section.cssCascade.mixed.spacer"
                className = "spacer"
            })
        }
        div({
            key = "section.cssCascade.mixed.body"
            className = "body"
            style = {
                gap = 1.px
                display = Display.Flex
                flexDirection = FlexDirection.Column
            }
        }) {
            text("title", {
                key = "section.cssCascade.mixed.title"
                className = "title"
            })
        }
    }
}

private fun adjacentOrderOf(swapOrder: Boolean): List<String> =
    if (swapOrder) {
        listOf("adj-target-1", "adj-source", "adj-target-2")
    } else {
        listOf("adj-source", "adj-target-1", "adj-target-2")
    }

private fun adjacentClassNamesOf(item: String, sourceEnabled: Boolean): String =
    buildString {
        append("adj-item ")
        when (item) {
            "adj-source" -> {
                if (sourceEnabled) {
                    append("adj-source")
                } else {
                    append("adj-neutral")
                }
            }

            else -> append("adj-target")
        }
    }

private fun generalItemsOf(insertExtra: Boolean): List<String> =
    buildList {
        add("gen-0")
        if (insertExtra) {
            add("gen-extra")
        }
        add("gen-1")
        add("gen-2")
        add("gen-3")
    }

private fun effectiveWarningIndexOf(warningIndex: Long, itemCount: Int): Int =
    if (itemCount == 0) {
        0
    } else {
        (warningIndex.toInt().coerceAtLeast(0)) % itemCount
    }
