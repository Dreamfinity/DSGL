package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dom.elements.TextAreaNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.button
import org.dreamfinity.dsgl.core.dsl.div
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.KeyCodes
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.font.FontRegistry
import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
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
import org.dreamfinity.dsgl.core.style.JustifyContent
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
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
    val viewState: InspectorViewState = InspectorViewState()
    private val layout: InspectorLayoutState = InspectorLayoutState()
    private val inspectorBuild: DomainHookRenderBuild =
        DomainHookRenderBuild(
            rootFactory = {
                ContainerNode(stackLayout = false, key = "dsgl-inspector-hook-root").apply {
                    applyStyle {
                        display = Display.Flex
                        flexDirection = FlexDirection.Column
                        gap = SHELL_GAP.px
                        padding = SHELL_PADDING.px
                        fontId = FontRegistry.FONT_JB_MONO
                    }
                }
            },
            styleScope = StyleApplicationScope.System,
            buildBlock = {
                declarativeInspectorShell(scene, viewState, layout) { property ->
                    openInspectorColorPicker(inspectorController, scene, viewState, inspectorBuild.root, property)
                }
            },
        )
    private val headerControlsNode: DOMNode = buildInspectorHeaderControls(inspectorController)
    override val node: DOMNode = floatingPanel.node()
    private var viewportWidth: Int = 1
    private var viewportHeight: Int = 1
    private var lastBodyWidth: Int = -1
    private var lastBodyHeight: Int = -1
    private var pickConsumedDown: Boolean = false
    private var wasMinimized: Boolean = false
    private var expandedHeight: Int = DEFAULT_HEIGHT

    init {
        floatingPanel.setHeaderContent(headerControlsNode)
        floatingPanel.setBodyContent(inspectorBuild.root)
        viewState.onChanged = { inspectorBuild.markDirty() }
        layout.onChanged = { inspectorBuild.markDirty() }
    }

    override fun enablesDomInputFallbackRouting(): Boolean = true

    override fun rebuildHooksIfDirty() {
        // Decided here, just before the rebuild, rather than at sync: a sync can run from the input path, and a
        // keystroke later in the same batch could open an edit before the rebuild.
        refreshAfterOverrideEdit(scene, inspectorBuild, scene.root)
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
            // Deactivating may come with a bulk clear of every override, and not with a focus clear - so a session
            // left open here would let a later Escape resurrect a wiped override. Abandon first, then blur: the blur's
            // commit must find no session to write back. The blur itself is needed too - F12 does not clear focus,
            // and a hidden field that kept it would start its next edit from the baseline of the one just abandoned.
            scene.editSession.abandon()
            FocusManager.blurFocusWithin(inspectorBuild.root)
            pickConsumedDown = false
            viewState.pickActive = false
            viewState.hoveredPath = null
            scene.hookRuntime?.setProfilingEnabled(false)
            state.panelState.hide()
            state.dragSession.end()
            // A splitter drag the hide interrupted must not be resumed, against a released button, on reopen.
            layout.endDrag()
            floatingPanel.syncPanelRect(null)
            return
        }
        scrollToPendingTarget(inspectorBuild.root, viewState)
        if (layout.dragging) {
            applySplitterDrag(inspectorBuild.root, layout, frame.cursorX)
        }
        abandonOrphanedEdit(scene, inspectorBuild.root)
        updateInspectedScene(scene, inspectorBuild, frame)
        scene.hookRuntime?.setProfilingEnabled(true)
        markDirtyWhileColorPickerOpen(inspectorController, inspectorBuild)
        val minimized = inspectorController.panelState == InspectorPanelState.Minimized
        floatingPanel.setBodyContent(if (minimized) null else inspectorBuild.root)
        floatingPanel.configure(
            title = INSPECTOR_TITLE,
            draggable = true,
            resizable = !minimized,
            minWidth =
                if (minimized) {
                    INSPECTOR_MIN_WIDTH
                } else {
                    inspectorPanelMinWidth(inspectorBuild.root, floatingPanel.panelRect())
                },
            minHeight =
                if (minimized) {
                    COLLAPSED_HEIGHT
                } else {
                    inspectorPanelMinHeight(inspectorBuild.root, floatingPanel.panelRect(), floatingPanel.bodyRect())
                },
            style = inspectorFloatingPanelStyle(),
        )
        val rect = state.panelState.currentRectOrNull() ?: defaultInspectorPanelRect(viewportWidth, viewportHeight)
        expandedHeight = nextExpandedHeight(rect, wasMinimized, expandedHeight, INSPECTOR_MIN_HEIGHT)
        val resolved = resolveInspectorPanelRect(rect, minimized, wasMinimized, expandedHeight, COLLAPSED_HEIGHT)
        wasMinimized = minimized
        // A resize keeps the inspector open, so the window can shrink under a panel placed for a larger one. A drag
        // clamps as it goes; between drags the panel is clamped here, keeping its header on screen.
        val dragging = state.dragSession.active
        state.panelState.updateFromRect(
            if (dragging) resolved else floatingPanel.clampPanel(resolved, viewportWidth, viewportHeight),
        )
        if (state.dragSession.active) {
            floatingPanel.handleMouseMove(frame.cursorX, frame.cursorY, viewportWidth, viewportHeight) { }
        } else {
            floatingPanel.syncPanelRect(state.panelState.currentRectOrNull())
        }

        val body = if (minimized) null else floatingPanel.bodyRect()
        if (body != null && (body.width != lastBodyWidth || body.height != lastBodyHeight)) {
            lastBodyWidth = body.width
            lastBodyHeight = body.height
            inspectorBuild.root.applyStyle {
                width = body.width.px
                height = body.height.px
            }
        }
    }

    override fun handleMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
        if (!state.active) return false
        if (button == MouseButton.LEFT && viewState.pickActive) {
            val overPanel =
                state.panelState
                    .currentRectOrNull()
                    ?.contains(mouseX, mouseY) == true
            if (!overPanel) {
                // The pick press is consumed here, so no MOUSEDOWN reaches the DOM and nothing else blurs a field
                // being edited. Blurring first lets that field finish against the element it was editing.
                FocusManager.blurFocusWithin(inspectorBuild.root)
                performInspectorPick(scene, viewState, mouseX, mouseY)
                pickConsumedDown = true
                return true
            }
        }
        if (button == MouseButton.LEFT) {
            val splitter = hitTestSplitter(inspectorBuild.root, mouseX, mouseY)
            if (splitter != null) {
                // Consumed here like the pick, so blur the same way: an edit left open would be reverted by the next
                // Escape, although a press elsewhere is meant to keep it.
                FocusManager.blurFocusWithin(inspectorBuild.root)
                layout.beginDrag(splitter)
                return true
            }
        }
        return floatingPanel.handleMouseDown(mouseX, mouseY, button, includeCloseButton = false)
    }

    override fun handleMouseMove(mouseX: Int, mouseY: Int): Boolean {
        if (!state.active) return false
        if (layout.dragging) return true
        if (viewState.pickActive) {
            val overPanel =
                state.panelState
                    .currentRectOrNull()
                    ?.contains(mouseX, mouseY) == true
            if (!overPanel) {
                viewState.hoveredPath = hoveredPathAt(scene, mouseX, mouseY)
            }
        }
        return floatingPanel.handleMouseMove(mouseX, mouseY, viewportWidth, viewportHeight) { }
    }

    override fun handleMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
        if (!state.active) return false
        if (pickConsumedDown && button == MouseButton.LEFT) {
            pickConsumedDown = false
            return true
        }
        if (layout.dragging) {
            layout.endDrag()
            return true
        }
        return floatingPanel.handleMouseUp(mouseX, mouseY, button, viewportWidth, viewportHeight) { }
    }

    override fun handleKeyDown(keyCode: Int, keyChar: Char): Boolean {
        // This entry is on the manual dispatch path, which runs before the DOM router delivers keys to the focused
        // node - so without the text-editing yield, Up/Down would move the tree selection instead of reaching a field
        // being edited, and Left/Right/Enter would reach both. Global on purpose: application and picker inputs need
        // their keys too while the inspector is open.
        if (!state.active || isTextEditing(FocusManager.focusedNode())) return false
        if (keyCode == KeyCodes.ESCAPE) return cancelPickOnEscape(inspectorController, viewState)
        val trees = scene.trees().ifEmpty { return false }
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
        val paths = inspectedTreeRows(trees, viewState.expandedPaths).map { it.path }
        val next = stepSelection(paths, viewState.selectedPath, delta) ?: return false
        selectElementAndSyncComponent(scene, viewState, next)
        viewState.scrollTargetPath = next
        return true
    }
}

/**
 * Drops an edit session whose field no longer holds focus.
 *
 * A normal blur closes the session itself, through the field's focus-loss handler. This catches the ways focus can
 * leave without that event - being re-resolved onto another node by key, or its tree going away - so a stale session
 * can never be cancelled or committed later from somewhere it does not belong.
 */
private fun abandonOrphanedEdit(scene: InspectorScene, inspectorRoot: DOMNode) {
    if (!scene.editSession.isOpen) return
    val focusedKey = FocusManager.focusedNodeWithin(inspectorRoot)?.key
    if (!scene.editSession.isOpenFor(focusedKey)) scene.editSession.abandon()
}

/**
 * Escape with nothing focused cancels an armed pick - the inspector's own topmost interaction. Any other Escape is left
 * to the surfaces below, so an open modal or menu still closes; one nobody claims reaches the screen host, which hides
 * the inspector instead of closing the screen. With anything focused it is left to that node.
 */
private fun cancelPickOnEscape(controller: InspectorController, viewState: InspectorViewState): Boolean {
    if (!controller.active || !viewState.pickActive || FocusManager.focusedNode() != null) return false
    viewState.pickActive = false
    viewState.hoveredPath = null
    return true
}

/** A focused node that consumes arrow keys, Home/End and Enter itself, so the tree's shortcuts must yield to it. */
private fun isTextEditing(node: DOMNode?): Boolean = node is SingleLineInputNode || node is TextAreaNode

internal fun performInspectorPick(
    scene: InspectorScene,
    viewState: InspectorViewState,
    mouseX: Int,
    mouseY: Int,
): Boolean {
    val picked = pickInspectedNode(scene.trees(), mouseX, mouseY) ?: return false
    viewState.expandedPaths = viewState.expandedPaths + ancestorPathsToReveal(picked.path)
    viewState.selectedPath = picked.path
    viewState.scrollTargetPath = picked.path
    syncComponentSelection(scene, viewState, picked.node.ownerComponent)
    viewState.hoveredPath = null
    viewState.pickActive = false
    return true
}

internal fun selectElementAndSyncComponent(scene: InspectorScene, viewState: InspectorViewState, path: String) {
    viewState.selectedPath = path
    val owner = resolveInspectedPath(scene.trees(), path)?.ownerComponent
    syncComponentSelection(scene, viewState, owner)
}

private fun syncComponentSelection(scene: InspectorScene, viewState: InspectorViewState, owner: ComponentInstanceId?) {
    viewState.selectComponent(owner?.debugPath(), owner)
    val path = owner?.debugPath() ?: return
    val components =
        scene.hookRuntime
            ?.inspectComponentTree()
            ?.components ?: return
    val ancestors = ancestorComponentPaths(components, path)
    if (ancestors.isNotEmpty()) {
        viewState.componentExpandedPaths = viewState.componentExpandedPaths + ancestors
    }
}

internal fun revealComponentInElements(
    scene: InspectorScene,
    viewState: InspectorViewState,
    component: ComponentSnapshot,
) {
    val id = component.instanceId ?: return
    val owned = primaryOwnedInspectedNode(scene.trees(), id) ?: return
    viewState.expandedPaths = viewState.expandedPaths + ancestorPathsToReveal(owned.path)
    viewState.selectedPath = owned.path
    viewState.scrollTargetPath = owned.path
    viewState.activeTab = InspectorTab.Elements
}

internal fun hoveredPathAt(scene: InspectorScene, mouseX: Int, mouseY: Int): String? =
    pickInspectedNode(scene.trees(), mouseX, mouseY)?.path

internal fun updateInspectedScene(
    scene: InspectorScene,
    build: DomainHookRenderBuild,
    frame: SystemPortalFrameContext,
) {
    scene.root = frame.inspectedRoot
    scene.surfaces = frame.inspectedSurfaces
    scene.hookRuntime = frame.inspectedHookOwner?.hookRuntime()
    // The layout revision only moves with the application root; a surface changing shape - a modal mounting, the
    // floating window opening - has to be noticed on its own.
    val shapeChanged = !surfaceShapeMatches(frame.inspectedSurfaces, scene.surfaceShape)
    if (frame.inspectedLayoutRevision != scene.layoutRevision || shapeChanged) {
        scene.layoutRevision = frame.inspectedLayoutRevision
        if (shapeChanged) scene.surfaceShape = surfaceShapeOf(frame.inspectedSurfaces)
        build.markDirty()
    }
}

/**
 * Rebuilds the readouts once an inspector override edit has reached the page. An override bumps nothing the layout
 * revision tracks, and the application restyles for it only when painted - which a screen does after syncing this
 * portal - so rebuilding on the edit itself would read the node from before it. Instead the rebuild waits until the
 * application root has been restyled with the current overrides, whatever the order within a frame; and never while an
 * edit is open, since it would rewrite the text being typed with the value last applied.
 */
private fun refreshAfterOverrideEdit(scene: InspectorScene, build: DomainHookRenderBuild, root: DOMNode?) {
    val revision = StyleEngine.inspectorOverridesRevision
    if (revision == scene.overridesRevision || root == null) return
    if (scene.editSession.isOpen || !StyleEngine.inspectorOverridesAppliedTo(root)) return
    scene.overridesRevision = revision
    build.markDirty()
}

private fun hitTestSplitter(root: DOMNode, x: Int, y: Int): InspectorSplitter? {
    if (findNodeByKey(root, "dsgl-inspector-splitter-h")?.bounds?.contains(x, y) == true) {
        return InspectorSplitter.Tree
    }
    return null
}

private fun applySplitterDrag(root: DOMNode, layout: InspectorLayoutState, x: Int) {
    when (layout.activeSplitter) {
        InspectorSplitter.Tree -> {
            val container = findNodeByKey(root, "dsgl-inspector-split-row")?.bounds ?: return
            if (container.width > 0) {
                layout.treeRatio = (x - container.x).toFloat() / container.width
            }
        }

        null -> Unit
    }
}

/**
 * Scrolls the tree to [InspectorViewState.scrollTargetPath] and drops the request. It stays pending while the tree
 * pane or the row is not built yet - a pick or a reveal creates the row in the next rebuild - and a selection that has
 * moved elsewhere cancels it.
 */
private fun scrollToPendingTarget(root: DOMNode, viewState: InspectorViewState) {
    val target = viewState.scrollTargetPath ?: return
    if (target != viewState.selectedPath) {
        viewState.scrollTargetPath = null
        return
    }
    val pane = findNodeByKey(root, "dsgl-inspector-tree-pane") ?: return
    val row = findNodeByKey(root, "row:$target") ?: return
    val scroll = pane.scrollContainerState()
    val newScrollY =
        scrollOffsetToReveal(
            rowTop = row.bounds.y,
            rowHeight = row.bounds.height,
            viewportTop = scroll.viewportRect.y,
            viewportHeight = scroll.viewportRect.height,
            currentScrollY = scroll.scrollY,
            maxScrollY = scroll.maxScrollY,
        )
    pane.setScrollOffsets(scroll.scrollX, newScrollY)
    viewState.scrollTargetPath = null
}

private fun buildInspectorHeaderControls(controller: InspectorController): DOMNode =
    ui {
        div({
            overlapChildren = false
            key = "dsgl-inspector-header-controls"
            style = {
                display = Display.Flex
                flexDirection = FlexDirection.Row
                alignItems = AlignItems.Center
                justifyContent = JustifyContent.SpaceBetween
                gap = HEADER_GAP.px
                padding = 8.px
                width = 100.percent
                fontId = FontRegistry.FONT_JB_MONO
            }
        }) {
            text(INSPECTOR_TITLE, {
                key = "dsgl-inspector-header-title"
                style = {
                    fontSize = HEADER_FONT.px
                    textWrap = TextWrap.NoWrap
                }
            })
            div({
                style = {
                    display = Display.Flex
                    flexDirection = FlexDirection.Row
                    alignItems = AlignItems.Center
                    gap = HEADER_GAP.px
                }
            }) {
                headerButton(
                    MINIMIZE_GLYPH,
                    "dsgl-inspector-header-minimize",
                ) { controller.onPanelMinimizeTogglePressed() }
                headerButton(CLOSE_GLYPH, "dsgl-inspector-header-close") { controller.toggle() }
            }
        }
    }.root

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

private fun inspectorPanelMinWidth(root: DOMNode, panelRect: Rect?): Int {
    val tabBar = findNodeByKey(root, INSPECTOR_TAB_BAR_KEY) ?: return INSPECTOR_MIN_WIDTH
    if (panelRect == null) return INSPECTOR_MIN_WIDTH
    val contentWidth = inspectorTabBarContentWidth(tabBar)
    if (contentWidth <= 0) return INSPECTOR_MIN_WIDTH
    val leftInset = tabBar.bounds.x - panelRect.x
    return inspectorMinWidthFor(contentWidth, leftInset, INSPECTOR_MIN_WIDTH)
}

internal fun inspectorTabBarContentWidth(tabBar: DOMNode): Int {
    if (tabBar.children.isEmpty()) return tabBar.bounds.width
    val contentRight = tabBar.children.maxOf { it.bounds.x + it.bounds.width }
    return (contentRight - tabBar.bounds.x).coerceAtLeast(0)
}

internal fun inspectorMinWidthFor(tabBarWidth: Int, leftInset: Int, floor: Int): Int =
    if (tabBarWidth <= 0) floor else maxOf(floor, tabBarWidth + leftInset.coerceAtLeast(0) * 2)

internal fun resolveInspectorPanelRect(
    current: Rect,
    minimized: Boolean,
    wasMinimized: Boolean,
    expandedHeight: Int,
    collapsedHeight: Int,
): Rect =
    when {
        minimized -> Rect(current.x, current.y, current.width, collapsedHeight)
        wasMinimized -> Rect(current.x, current.y, current.width, expandedHeight)
        else -> current
    }

private fun nextExpandedHeight(
    current: Rect,
    wasMinimized: Boolean,
    expandedHeight: Int,
    floor: Int,
): Int = if (wasMinimized) expandedHeight else current.height.coerceAtLeast(floor)

private fun markDirtyWhileColorPickerOpen(controller: InspectorController, build: DomainHookRenderBuild) {
    if (controller.isColorPickerOpen()) build.markDirty()
}

private fun inspectorPanelMinHeight(root: DOMNode, panelRect: Rect?, bodyRect: Rect?): Int {
    if (panelRect == null || bodyRect == null) return INSPECTOR_MIN_HEIGHT
    val chrome = (panelRect.height - bodyRect.height).coerceAtLeast(0)
    val tabBarHeight = findNodeByKey(root, INSPECTOR_TAB_BAR_KEY)?.bounds?.height ?: TAB_BAR_FALLBACK_HEIGHT
    val needed = chrome + tabBarHeight + CONTENT_MIN_HEIGHT + SHELL_PADDING * 2 + SHELL_GAP
    return maxOf(INSPECTOR_MIN_HEIGHT, needed)
}

private fun openInspectorColorPicker(
    controller: InspectorController,
    scene: InspectorScene,
    viewState: InspectorViewState,
    hookRoot: DOMNode,
    property: StyleProperty,
) {
    val node = resolveInspectedPath(scene.trees(), viewState.selectedPath) ?: return
    val anchor = findNodeByKey(hookRoot, "style-color-swatch:${property.key}")?.bounds ?: node.bounds
    controller.openColorPicker(node, property, anchor)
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
private const val INSPECTOR_MIN_WIDTH: Int = 360
private const val INSPECTOR_MIN_HEIGHT: Int = 200
private const val CONTENT_MIN_HEIGHT: Int = 180
private const val TAB_BAR_FALLBACK_HEIGHT: Int = 36
private const val COLLAPSED_HEIGHT: Int = 64
private const val DEFAULT_WIDTH: Int = 680
private const val DEFAULT_HEIGHT: Int = 460
private const val DEFAULT_MARGIN: Int = 40
private const val MIN_INSET: Int = 2
private const val SHELL_GAP: Int = 6
private const val SHELL_PADDING: Int = 4
private const val HEADER_GAP: Int = 4
private const val HEADER_FONT: Int = 24
private const val HEADER_BUTTON_PADDING_H: Int = 8
private const val HEADER_BUTTON_PADDING_V: Int = 4
private const val HEADER_BUTTON_BG: Int = 0x3346596E
private const val HEADER_BUTTON_BORDER: Int = 0x775E738C
private const val HEADER_TEXT_COLOR: Int = 0xFFE6EDF6.toInt()
