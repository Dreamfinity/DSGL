package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.inspector.InspectorPanelState
import org.dreamfinity.dsgl.core.inspector.inspectorFloatingPanelStyle
import org.dreamfinity.dsgl.core.portal.panel.FloatingPanel
import org.dreamfinity.dsgl.core.portal.system.HookDrivenSystemPortalEntry
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntry
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryId
import org.dreamfinity.dsgl.core.portal.system.SystemPortalEntryState
import org.dreamfinity.dsgl.core.portal.system.SystemPortalFrameContext
import org.dreamfinity.dsgl.core.portal.system.SystemPortalLane
import org.dreamfinity.dsgl.core.style.AlignItems
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.FlexDirection
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import org.dreamfinity.dsgl.core.style.TextWrap

internal class DeclarativeInspectorPortalEntry(
    private val inspectorController: InspectorController,
) : SystemPortalEntry,
    HookDrivenSystemPortalEntry {
    override val state: SystemPortalEntryState =
        SystemPortalEntryState(
            id = SystemPortalEntryId.Inspector,
            order = INSPECTOR_ORDER,
            lane = SystemPortalLane.PanelContent,
        )
    private val floatingPanel: FloatingPanel =
        FloatingPanel(
            ownerId = state.id,
            panelState = state.panelState,
            dragSession = state.dragSession,
        )
    private val scene: InspectorScene = InspectorScene()
    private val viewState: InspectorViewState = InspectorViewState()
    private val inspectorBuild: DomainHookRenderBuild =
        DomainHookRenderBuild(
            rootFactory = {
                ContainerNode(stackLayout = false, key = "dsgl-inspector-hook-root").apply {
                    applyStyle {
                        display = Display.Flex
                        flexDirection = FlexDirection.Column
                        gap = SHELL_GAP.px
                        padding = SHELL_PADDING.px
                    }
                }
            },
            styleScope = StyleApplicationScope.System,
            buildBlock = { declarativeInspectorShell(scene, viewState) },
        )
    private val headerControlsNode: DOMNode = buildInspectorHeaderControls(inspectorController)
    override val node: DOMNode = floatingPanel.node()
    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1
    private var lastContentHeight: Int = -1

    init {
        floatingPanel.setHeaderContent(headerControlsNode)
        floatingPanel.setBodyContent(inspectorBuild.root)
        viewState.onChanged = { inspectorBuild.markDirty() }
    }

    override fun enablesDomInputFallbackRouting(): Boolean = true

    override fun rebuildHooksIfDirty() {
        inspectorBuild.rebuildIfDirty()
    }

    override fun clearHookRefs() {
        inspectorBuild.clearRefs()
    }

    override fun disposeHooks() {
        inspectorBuild.dispose()
    }

    override fun onInputFrame(viewportWidth: Int, viewportHeight: Int) {
        this.viewportWidth = viewportWidth.coerceAtLeast(1)
        this.viewportHeight = viewportHeight.coerceAtLeast(1)
    }

    override fun sync(frame: SystemPortalFrameContext) {
        state.active = inspectorController.active
        if (!state.active) {
            state.panelState.hide()
            state.dragSession.end()
            floatingPanel.syncPanelRect(null)
            return
        }
        updateInspectedScene(scene, inspectorBuild, frame)
        val minimized = inspectorController.panelState == InspectorPanelState.Minimized
        floatingPanel.setBodyContent(if (minimized) null else inspectorBuild.root)
        floatingPanel.configure(
            title = INSPECTOR_TITLE,
            draggable = true,
            resizable = !minimized,
            minWidth = INSPECTOR_MIN_WIDTH,
            minHeight = if (minimized) COLLAPSED_HEIGHT else INSPECTOR_MIN_HEIGHT,
            style = inspectorFloatingPanelStyle(),
        )
        val rect = state.panelState.currentRectOrNull() ?: defaultInspectorPanelRect(viewportWidth, viewportHeight)
        val contentHeight = inspectorBuild.root.bounds.height
        val fitted =
            when {
                minimized -> Rect(rect.x, rect.y, rect.width, COLLAPSED_HEIGHT)
                contentHeight > 0 && (contentHeight != lastContentHeight || rect.height <= COLLAPSED_HEIGHT) -> {
                    lastContentHeight = contentHeight
                    val desired =
                        (panelChromeHeight(floatingPanel) + contentHeight)
                            .coerceIn(INSPECTOR_MIN_HEIGHT, maxAutoPanelHeight(viewportHeight))
                    Rect(rect.x, rect.y, rect.width, desired)
                }
                else -> rect
            }
        state.panelState.updateFromRect(fitted)
        if (state.dragSession.active) {
            floatingPanel.handleMouseMove(frame.cursorX, frame.cursorY, viewportWidth, viewportHeight) { }
        } else {
            floatingPanel.syncPanelRect(state.panelState.currentRectOrNull())
        }
    }

    override fun handleMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
        if (!state.active) return false
        return floatingPanel.handleMouseDown(mouseX, mouseY, button, includeCloseButton = false)
    }

    override fun handleMouseMove(mouseX: Int, mouseY: Int): Boolean {
        if (!state.active) return false
        return floatingPanel.handleMouseMove(mouseX, mouseY, viewportWidth, viewportHeight) { }
    }

    override fun handleMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
        if (!state.active) return false
        return floatingPanel.handleMouseUp(mouseX, mouseY, button, viewportWidth, viewportHeight) { }
    }

    override fun handleKeyDown(keyCode: Int, keyChar: Char): Boolean {
        if (!state.active) return false
        val root = scene.root ?: return false
        val delta =
            when (keyCode) {
                KeyCodes.UP -> -1
                KeyCodes.DOWN -> 1
                else -> {
                    when (keyCode) {
                        KeyCodes.ENTER -> {
                            this.viewState.selectedPath
                                ?.let { this.viewState.toggleExpanded(it) }
                        }
                        KeyCodes.LEFT -> {
                            this.viewState.selectedPath
                                ?.let { this.viewState.collapse(it) }
                        }
                        KeyCodes.RIGHT -> {
                            this.viewState.selectedPath
                                ?.let { this.viewState.expand(it) }
                        }
                    }
                    return false
                }
            }
        val paths = visibleTreeRows(root, viewState.expandedPaths).map { it.path }
        val next = stepSelection(paths, viewState.selectedPath, delta) ?: return false
        viewState.selectedPath = next
        return true
    }
}

private fun updateInspectedScene(
    scene: InspectorScene,
    build: DomainHookRenderBuild,
    frame: SystemPortalFrameContext,
) {
    scene.root = frame.inspectedRoot
    if (frame.inspectedLayoutRevision != scene.layoutRevision) {
        scene.layoutRevision = frame.inspectedLayoutRevision
        build.markDirty()
    }
}

private fun panelChromeHeight(panel: FloatingPanel): Int {
    val panelRect = panel.panelRect()
    val bodyRect = panel.bodyRect()
    if (panelRect != null && bodyRect != null && bodyRect.height > 0) {
        val chrome = (bodyRect.y - panelRect.y) + ((panelRect.y + panelRect.height) - (bodyRect.y + bodyRect.height))
        if (chrome > 0) {
            return chrome
        }
    }
    return FALLBACK_CHROME_HEIGHT
}

private fun maxAutoPanelHeight(viewportHeight: Int): Int =
    MAX_AUTO_HEIGHT.coerceAtMost((viewportHeight - MIN_INSET * 2).coerceAtLeast(INSPECTOR_MIN_HEIGHT))

private fun buildInspectorHeaderControls(controller: InspectorController): DOMNode {
    val container = ContainerNode(stackLayout = false, key = "dsgl-inspector-header-controls")
    container.applyStyle {
        display = Display.Flex
        flexDirection = FlexDirection.Row
        alignItems = AlignItems.Center
        gap = HEADER_GAP.px
    }
    val scope = UiScope(container)
    scope.text(INSPECTOR_TITLE, {
        key = "dsgl-inspector-header-title"
        style = {
            color = HEADER_TEXT_COLOR
            fontSize = HEADER_FONT.px
            textWrap = TextWrap.NoWrap
        }
    })
    scope.div({
        key = "dsgl-inspector-header-spacer"
        style = { flexGrow = HEADER_SPACER_GROW }
    })
    scope.headerButton(MINIMIZE_GLYPH, "dsgl-inspector-header-minimize") { controller.onPanelMinimizeTogglePressed() }
    scope.headerButton(CLOSE_GLYPH, "dsgl-inspector-header-close") { controller.toggle() }
    return container
}

private fun UiScope.headerButton(label: String, nodeKey: String, onPress: () -> Unit) {
    button(label, {
        key = nodeKey
        style = {
            backgroundColor = HEADER_BUTTON_BG
            color = HEADER_TEXT_COLOR
            border {
                width = 1.px
                color = HEADER_BUTTON_BORDER
            }
            fontSize = HEADER_FONT.px
            padding(HEADER_BUTTON_PADDING_H.px, HEADER_BUTTON_PADDING_V.px)
        }
    }) {
        onClick { onPress() }
    }
}

private fun defaultInspectorPanelRect(viewportWidth: Int, viewportHeight: Int): Rect {
    val width = DEFAULT_WIDTH.coerceAtMost((viewportWidth - DEFAULT_MARGIN * 2).coerceAtLeast(INSPECTOR_MIN_WIDTH))
    val height = DEFAULT_HEIGHT.coerceAtMost((viewportHeight - DEFAULT_MARGIN * 2).coerceAtLeast(INSPECTOR_MIN_HEIGHT))
    val x = DEFAULT_MARGIN.coerceAtMost((viewportWidth - width - DEFAULT_MARGIN).coerceAtLeast(MIN_INSET))
    val y = DEFAULT_MARGIN.coerceAtMost((viewportHeight - height - DEFAULT_MARGIN).coerceAtLeast(MIN_INSET))
    return Rect(x = x, y = y, width = width, height = height)
}

private const val INSPECTOR_ORDER: Int = 100
private const val INSPECTOR_TITLE: String = "Inspector"
private const val MINIMIZE_GLYPH: String = "-"
private const val CLOSE_GLYPH: String = "x"
private const val INSPECTOR_MIN_WIDTH: Int = 240
private const val INSPECTOR_MIN_HEIGHT: Int = 160
private const val COLLAPSED_HEIGHT: Int = 64
private const val MAX_AUTO_HEIGHT: Int = 600
private const val FALLBACK_CHROME_HEIGHT: Int = 64
private const val DEFAULT_WIDTH: Int = 360
private const val DEFAULT_HEIGHT: Int = 320
private const val DEFAULT_MARGIN: Int = 40
private const val MIN_INSET: Int = 2
private const val SHELL_GAP: Int = 6
private const val SHELL_PADDING: Int = 4
private const val HEADER_GAP: Int = 4
private const val HEADER_FONT: Int = 18
private const val HEADER_BUTTON_PADDING_H: Int = 8
private const val HEADER_BUTTON_PADDING_V: Int = 4
private const val HEADER_SPACER_GROW: Float = 1f
private const val HEADER_BUTTON_BG: Int = 0x3346596E
private const val HEADER_BUTTON_BORDER: Int = 0x775E738C
private const val HEADER_TEXT_COLOR: Int = 0xFFE6EDF6.toInt()
