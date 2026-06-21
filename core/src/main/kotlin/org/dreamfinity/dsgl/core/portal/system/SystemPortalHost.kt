package org.dreamfinity.dsgl.core.portal.system

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.colorpicker.*
import org.dreamfinity.dsgl.core.colorpicker.internal.ColorPickerPopupMount
import org.dreamfinity.dsgl.core.colorpicker.internal.ColorPickerPopupPortalNode
import org.dreamfinity.dsgl.core.colorpicker.internal.SystemColorPickerPortalService
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.elements.SingleLineInputNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.hooks.DomainHookRenderBuild
import org.dreamfinity.dsgl.core.hooks.HookOwner
import org.dreamfinity.dsgl.core.inspector.InspectorController
import org.dreamfinity.dsgl.core.inspector.InspectorPanelState
import org.dreamfinity.dsgl.core.inspector.declarative.DeclarativeInspectorPortalEntry
import org.dreamfinity.dsgl.core.inspector.declarative.InspectorHighlightOverlayEntry
import org.dreamfinity.dsgl.core.inspector.inspectorFloatingPanelStyle
import org.dreamfinity.dsgl.core.inspector.internal.SystemInspectorPortalNode
import org.dreamfinity.dsgl.core.portal.DomainPortalServices
import org.dreamfinity.dsgl.core.portal.DomainSurfaceHost
import org.dreamfinity.dsgl.core.portal.PortalFrameContext
import org.dreamfinity.dsgl.core.portal.PortalHost
import org.dreamfinity.dsgl.core.portal.ScreenDomainId
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.input.SurfaceDomInputRouter
import org.dreamfinity.dsgl.core.portal.input.dispatchManualThenDomFallback
import org.dreamfinity.dsgl.core.portal.panel.FloatingPanel
import org.dreamfinity.dsgl.core.portal.panel.FloatingPanelStyle
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.select.SelectPortalController
import org.dreamfinity.dsgl.core.style.StyleApplicationScope

@Suppress("TooManyFunctions")
class SystemPortalHost(
    private val inspectorController: InspectorController,
) : DomainSurfaceHost {
    override val surface: ScreenDomainSurface = ScreenDomainSurfaces.SystemPortal

    private val rootNode: SystemPortalRootNode = SystemPortalRootNode()

    private val inspectorDeclarative: Boolean =
        System.getProperty("dsgl.inspector.declarative")?.toBooleanStrictOrNull() ?: true
    private val declarativeInspectorEntry: DeclarativeInspectorPortalEntry? =
        if (inspectorDeclarative) DeclarativeInspectorPortalEntry(inspectorController) else null
    private val inspectorEntry: SystemPortalEntry =
        declarativeInspectorEntry ?: InspectorPortalEntry(inspectorController)
    private val inspectorHighlightOverlayEntry: SystemPortalEntry? =
        declarativeInspectorEntry?.let { InspectorHighlightOverlayEntry(inspectorController, it.viewState) }
    private val colorPickerEntry: ColorPickerPortalEntry = ColorPickerPortalEntry()
    private val colorPickerTransientEntry: SystemPortalEntry = ColorPickerTransientPortalEntry(colorPickerEntry)
    private val entryRegistry: SystemPortalEntryRegistry =
        SystemPortalEntryRegistry(
            listOfNotNull(inspectorHighlightOverlayEntry, inspectorEntry, colorPickerEntry, colorPickerTransientEntry),
        )
    private val portalHost: PortalHost =
        PortalHost(ScreenDomainSurfaces.SystemPortal)
    private val portalEntries: List<SystemPortalEntryAdapter> =
        entryRegistry.allEntries().map(::SystemPortalEntryAdapter)
    private val transientOwnershipRegistry: SystemPortalTransientOwnershipRegistry =
        SystemPortalTransientOwnershipRegistry()
    private val systemSelectPortal: SelectPortalController =
        SelectPortalController(
            engine = DomainPortalServices.systemSelectEngine,
            ownerDomain = ScreenDomainId.System,
            entryId = "system.select",
        )
    private val tree: DomTree =
        DomTree(
            root = rootNode,
            styleScope = StyleApplicationScope.System,
        )
    private val hookBuild: DomainHookRenderBuild =
        DomainHookRenderBuild(
            rootFactory = { ContainerNode(stackLayout = true).also { it.key = "dsgl-system-hook-root" } },
            styleScope = StyleApplicationScope.System,
            buildBlock = { systemHookCanary() },
        )
    private val hookDrivenEntries: List<HookDrivenSystemPortalEntry> =
        entryRegistry.allEntries().filterIsInstance<HookDrivenSystemPortalEntry>()
    private var frameContext: SystemPortalFrameContext =
        SystemPortalFrameContext(
            inspectedRoot = null,
            inspectedLayoutRevision = 0L,
            inspectedHookOwner = null,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )
    private var knownViewportWidth: Int = 1
    private var knownViewportHeight: Int = 1
    private val domInputRouter: SurfaceDomInputRouter =
        SurfaceDomInputRouter(
            rootProvider = {
                if (activeEntriesTopFirst().any { it.enablesDomInputFallbackRouting() }) rootNode else null
            },
        )

    init {
        portalEntries.forEach(portalHost::register)
        rootNode.setHookRoot(hookBuild.root)
    }

    fun systemInspectorColorPickerService(): SystemColorPickerPortalService = colorPickerEntry

    fun isDeclarativeInspectorActive(): Boolean =
        inspectorEntry is DeclarativeInspectorPortalEntry && inspectorController.active

    fun declarativeInspectorContainsPoint(mouseX: Int, mouseY: Int): Boolean {
        if (!isDeclarativeInspectorActive()) return false
        val rect =
            inspectorEntry.state.panelState
                .currentRectOrNull() ?: return false
        return rect.contains(mouseX, mouseY)
    }

    fun isSystemColorPickerOpen(): Boolean = colorPickerEntry.isOpen()

    fun captureSystemColorPickerEyedropperSample() {
        colorPickerEntry.captureEyedropperSample()
    }

    fun syncPortalFrame(
        measureContext: UiMeasureContext,
        viewportWidth: Int,
        viewportHeight: Int,
        viewportScale: Float,
    ) {
        systemSelectPortal.onFrame(
            measureContext = measureContext,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewportScale = viewportScale,
        )
    }

    fun appendFloatingPortalCommands(
        measureContext: UiMeasureContext,
        viewportWidth: Int,
        viewportHeight: Int,
        out: MutableList<RenderCommand>,
    ) {
        systemSelectPortal.appendCommands(
            measureContext = measureContext,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            out = out,
        )
    }

    fun hasOpenPortal(): Boolean = systemSelectPortal.isOpen()

    fun handlePortalKeyDown(keyCode: Int, keyChar: Char): Boolean = systemSelectPortal.handleKeyDown(keyCode, keyChar)

    fun handlePortalKeyUp(keyCode: Int, keyChar: Char): Boolean = systemSelectPortal.handleKeyUp(keyCode, keyChar)

    fun handlePortalMouseMove(mouseX: Int, mouseY: Int): Boolean = systemSelectPortal.handleMouseMove(mouseX, mouseY)

    fun handlePortalMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean =
        systemSelectPortal.handleMouseDown(mouseX, mouseY, button)

    fun handlePortalMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean =
        systemSelectPortal.handleMouseUp(mouseX, mouseY, button)

    fun handlePortalMouseWheel(mouseX: Int, mouseY: Int, delta: Int): Boolean =
        systemSelectPortal.handleMouseWheel(mouseX, mouseY, delta)

    override fun onInputFrame(viewportWidth: Int, viewportHeight: Int) {
        knownViewportWidth = viewportWidth.coerceAtLeast(1)
        knownViewportHeight = viewportHeight.coerceAtLeast(1)
        rootNode.setViewportBounds(knownViewportWidth, knownViewportHeight)
        portalHost.onInputFrame(PortalFrameContext(Rect(0, 0, knownViewportWidth, knownViewportHeight)))
        entryRegistry.allEntries().forEach { entry ->
            entry.onInputFrame(viewportWidth, viewportHeight)
        }
    }

    fun syncFrame(
        inspectedRoot: DOMNode?,
        inspectedLayoutRevision: Long,
        inspectedHookOwner: HookOwner? = null,
        cursorX: Int,
        cursorY: Int,
        inspectorPointerCaptured: Boolean,
    ) {
        frameContext =
            SystemPortalFrameContext(
                inspectedRoot = inspectedRoot,
                inspectedLayoutRevision = inspectedLayoutRevision,
                inspectedHookOwner = inspectedHookOwner,
                cursorX = cursorX,
                cursorY = cursorY,
                inspectorPointerCaptured = inspectorPointerCaptured,
            )
        rootNode.setViewportBounds(knownViewportWidth, knownViewportHeight)
        entryRegistry.allEntries().forEach { entry ->
            entry.sync(frameContext)
        }
        portalEntries.forEach { entry ->
            entry.syncPlacement(knownViewportWidth, knownViewportHeight)
        }
        reconcileMountedEntries()
    }

    override fun render(ctx: UiMeasureContext, width: Int, height: Int) {
        knownViewportWidth = width.coerceAtLeast(1)
        knownViewportHeight = height.coerceAtLeast(1)
        rootNode.setViewportBounds(width, height)
        hookBuild.rebuildIfDirty()
        hookDrivenEntries.forEach { it.rebuildHooksIfDirty() }
        tree.render(ctx, width, height)
    }

    override fun paint(ctx: UiMeasureContext): List<RenderCommand> = tree.paint(ctx, applyStyles = true)

    override fun handleMouseMove(mouseX: Int, mouseY: Int): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleMouseMove(mouseX, mouseY) } },
            domFallbackDispatch = { domInputRouter.handleMouseMove(mouseX, mouseY) },
        )

    override fun handleMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleMouseDown(mouseX, mouseY, button) } },
            domFallbackDispatch = { domInputRouter.handleMouseDown(mouseX, mouseY, button) },
        )

    override fun handleMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleMouseUp(mouseX, mouseY, button) } },
            domFallbackDispatch = { domInputRouter.handleMouseUp(mouseX, mouseY, button) },
        )

    override fun handleMouseWheel(mouseX: Int, mouseY: Int, delta: Int): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleMouseWheel(mouseX, mouseY, delta) } },
            domFallbackDispatch = { domInputRouter.handleMouseWheel(mouseX, mouseY, delta) },
        )

    override fun handleKeyDown(keyCode: Int, keyChar: Char): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleKeyDown(keyCode, keyChar) } },
            domFallbackDispatch = { domInputRouter.handleKeyDown(keyCode, keyChar) },
        )

    override fun handleKeyUp(keyCode: Int, keyChar: Char): Boolean =
        dispatchManualThenDomFallback(
            manualDispatch = { dispatchManualInput { entry -> entry.handleKeyUp(keyCode, keyChar) } },
            domFallbackDispatch = { domInputRouter.handleKeyUp(keyCode, keyChar) },
        )

    override fun clearRefs() {
        tree.clearRefs()
        hookBuild.clearRefs()
        hookDrivenEntries.forEach { it.clearHookRefs() }
        transientOwnershipRegistry.clear()
        colorPickerEntry.close()
        systemSelectPortal.close()
        portalEntries.forEach { it.syncPlacement(knownViewportWidth, knownViewportHeight) }
        domInputRouter.clear()
    }

    fun disposeHookRuntime() {
        hookBuild.dispose()
        hookDrivenEntries.forEach { it.disposeHooks() }
    }

    internal fun debugEntryState(id: SystemPortalEntryId): SystemPortalEntryState? = entryRegistry.entry(id)?.state

    internal fun debugEntryNode(id: SystemPortalEntryId): DOMNode? = entryRegistry.entry(id)?.node

    internal fun debugRegisteredEntryIds(): List<SystemPortalEntryId> = entryRegistry.allEntries().map { it.state.id }

    internal fun debugRegisteredPortalEntryIds(): List<String> = portalEntries.map { it.state.id.value }

    internal fun debugActivePortalEntryIds(): List<String> = portalHost.entriesInPaintOrder().map { it.state.id.value }

    internal fun debugMountedEntryIds(): List<SystemPortalEntryId> {
        val entriesByNode = portalEntries.associateBy { it.node }
        val mountedNodes =
            buildList {
                addAll(rootNode.mountedLaneNodes(SystemPortalLane.PanelContent))
                addAll(rootNode.mountedLaneNodes(SystemPortalLane.Transient))
            }
        return mountedNodes.mapNotNull { node ->
            entriesByNode[node]
                ?.systemEntry
                ?.state
                ?.id
        }
    }

    internal fun resolveTransientSession(ownerToken: Any): SystemPortalTransientSession =
        transientOwnershipRegistry.resolve(ownerToken)

    internal fun resolveTransientSession(ownerToken: Any, cursorX: Int, cursorY: Int): SystemPortalTransientSession =
        transientOwnershipRegistry.resolve(ownerToken, cursorX, cursorY)

    internal fun releaseTransientSession(ownerToken: Any): Boolean = transientOwnershipRegistry.release(ownerToken)

    internal fun debugTransientSessionCount(): Int = transientOwnershipRegistry.activeSessions().size

    internal fun debugSystemColorPickerHeaderRect(): Rect? = colorPickerEntry.debugHeaderRect()

    internal fun debugSystemColorPickerCloseRect(): Rect? = colorPickerEntry.debugCloseRect()

    internal fun debugSystemColorPickerBodyLayout(): ColorPickerLayout? = colorPickerEntry.debugBodyLayout()

    internal fun debugSystemColorPickerState(): ColorPickerState? = colorPickerEntry.debugState()

    internal fun debugSystemColorPickerPopupOwnerDomain(): ScreenDomainId? = colorPickerEntry.debugOwnerDomain()

    internal fun debugRootBounds(): Rect = rootNode.bounds

    private fun reconcileMountedEntries() {
        val activeEntries =
            portalHost.entriesInPaintOrder().mapNotNull {
                (it as? SystemPortalEntryAdapter)?.systemEntry
            }
        val panelNodes =
            activeEntries
                .filter { it.state.lane == SystemPortalLane.PanelContent }
                .map { it.node }
        val transientNodes =
            activeEntries
                .filter { it.state.lane == SystemPortalLane.Transient }
                .map { it.node }
        rootNode.setLaneChildren(
            panelNodes = panelNodes,
            transientNodes = transientNodes,
        )
    }

    private fun activeEntriesTopFirst(): List<SystemPortalEntry> =
        portalHost
            .entriesInInputOrder()
            .mapNotNull { (it as? SystemPortalEntryAdapter)?.systemEntry }

    private inline fun dispatchManualInput(handler: (SystemPortalEntry) -> Boolean): Boolean =
        activeEntriesTopFirst()
            .asSequence()
            .filter { entry -> !entry.participatesInDomInput() }
            .any(handler)

    private class InspectorPortalEntry(
        private val inspectorController: InspectorController,
    ) : SystemPortalEntry {
        override val state: SystemPortalEntryState =
            SystemPortalEntryState(
                id = SystemPortalEntryId.Inspector,
                order = 100,
                lane = SystemPortalLane.PanelContent,
            )
        private val floatingPanel: FloatingPanel =
            FloatingPanel(
                ownerId = state.id,
                panelState = state.panelState,
                dragSession = state.dragSession,
            )
        override val node: SystemInspectorPortalNode =
            SystemInspectorPortalNode(
                controller = inspectorController,
                floatingPanel = floatingPanel,
            )
        private var viewportWidth: Int = 1
        private var viewportHeight: Int = 1

        override fun participatesInDomInput(): Boolean = true

        override fun onInputFrame(viewportWidth: Int, viewportHeight: Int) {
            this.viewportWidth = viewportWidth.coerceAtLeast(1)
            this.viewportHeight = viewportHeight.coerceAtLeast(1)
        }

        override fun sync(frame: SystemPortalFrameContext) {
            node.syncInputBounds(viewportWidth, viewportHeight)
            node.bindInspectedTree(frame.inspectedRoot, frame.inspectedLayoutRevision)
            node.updateCursor(frame.cursorX, frame.cursorY, frame.inspectorPointerCaptured)
            frame.inspectedRoot?.let { root ->
                inspectorController.onLayoutCommitted(root, frame.inspectedLayoutRevision)
            }
            state.active = inspectorController.active
            inspectorController.setFloatingPanelAuthorityEnabled(state.active)
            if (!state.active) {
                state.panelState.hide()
                state.dragSession.end()
                floatingPanel.syncPanelRect(null)
                inspectorController.onFloatingPanelPointerCaptureChanged(false)
                return
            }
            if (inspectorController.panelState == InspectorPanelState.Expanded) {
                floatingPanel.configure(
                    title = "Inspector",
                    draggable = true,
                    resizable = true,
                    minWidth = 240,
                    minHeight = 160,
                    style = inspectorFloatingPanelStyle(),
                    onClose = inspectorController::onPanelMinimizeTogglePressed,
                )
                val panelRect = inspectorController.floatingExpandedPanelRect()
                if (panelRect != null) {
                    inspectorController.onFloatingPanelRectChanged(panelRect, viewportWidth, viewportHeight)
                    floatingPanel.syncPanelRect(inspectorController.floatingExpandedPanelRect())
                } else {
                    state.panelState.show()
                    floatingPanel.syncPanelRect(state.panelState.currentRectOrNull())
                }
                val dragUpdatedByDomInput = node.consumeFloatingPanelDomDragUpdate()
                if (!dragUpdatedByDomInput) {
                    floatingPanel.handleMouseMove(
                        mouseX = frame.cursorX,
                        mouseY = frame.cursorY,
                        viewportWidth = viewportWidth,
                        viewportHeight = viewportHeight,
                    ) { rect ->
                        inspectorController.onFloatingPanelRectChanged(rect, viewportWidth, viewportHeight)
                    }
                }
            } else {
                state.panelState.hide()
                state.dragSession.end()
                floatingPanel.syncPanelRect(null)
                inspectorController.onFloatingPanelPointerCaptureChanged(false)
            }
        }
    }

    private class ColorPickerPortalEntry :
        SystemPortalEntry,
        SystemColorPickerPortalService {
        override val state: SystemPortalEntryState =
            SystemPortalEntryState(
                id = SystemPortalEntryId.ColorPickerPopup,
                order = 200,
                lane = SystemPortalLane.PanelContent,
            )
        private val popupMount: ColorPickerPopupMount =
            ColorPickerPopupMount(
                ownerId = state.id,
                panelState = state.panelState,
                dragSession = state.dragSession,
            )
        override val node: ColorPickerPopupPortalNode = popupMount.node
        private var draggable: Boolean = true
        private var viewportWidth: Int = 1
        private var viewportHeight: Int = 1
        private var domDelegatedBodyPressActive: Boolean = false

        override fun enablesDomInputFallbackRouting(): Boolean = true

        override fun sync(frame: SystemPortalFrameContext) {
            node.updateCursor(frame.cursorX, frame.cursorY)
            state.active = popupMount.popupEngine.isOpenFor(popupMount.ownerToken)
            if (!state.active) {
                state.panelState.hide()
                state.dragSession.end()
                node.resetDomInputRoutingReadiness()
                domDelegatedBodyPressActive = false
                return
            }
            popupMount.floatingPanel.configure(
                title = popupMount.popupEngine.debugTitle(popupMount.ownerToken) ?: "Color Picker",
                draggable = draggable,
                style =
                    popupMount.popupEngine
                        .debugStyle(popupMount.ownerToken)
                        ?.let { toFloatingPanelStyle(it) }
                        ?: FloatingPanelStyle(),
                onClose = ::close,
            )
            val panelRect = popupMount.popupEngine.debugPanelRect(popupMount.ownerToken)
            if (panelRect != null) {
                popupMount.floatingPanel.syncPanelRect(panelRect)
            } else {
                state.panelState.show()
                popupMount.floatingPanel.syncPanelRect(state.panelState.currentRectOrNull())
            }
            if (popupMount.floatingPanel.handleMouseMove(
                    mouseX = frame.cursorX,
                    mouseY = frame.cursorY,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                ) { rect ->
                    popupMount.popupEngine.forcePanelRect(popupMount.ownerToken, rect)
                }
            ) {
                popupMount.popupEngine.onCursorPosition(frame.cursorX, frame.cursorY)
            }
            node.syncInputFocusForDomEditing()
        }

        override fun onInputFrame(viewportWidth: Int, viewportHeight: Int) {
            this.viewportWidth = viewportWidth
            this.viewportHeight = viewportHeight
            popupMount.popupEngine.onFrame(viewportWidth, viewportHeight)
        }

        override fun handleMouseMove(mouseX: Int, mouseY: Int): Boolean {
            if (!state.active) return false
            if (domDelegatedBodyPressActive) return false
            popupMount.popupEngine.onCursorPosition(mouseX, mouseY)
            if (popupMount.floatingPanel.handleMouseMove(
                    mouseX = mouseX,
                    mouseY = mouseY,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                ) { rect ->
                    popupMount.popupEngine.forcePanelRect(popupMount.ownerToken, rect)
                }
            ) {
                popupMount.popupEngine.onCursorPosition(mouseX, mouseY)
                return true
            }
            return popupMount.popupEngine.handleMouseMove(mouseX, mouseY)
        }

        override fun handleMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
            if (!state.active) return false
            if (button != MouseButton.LEFT) {
                domDelegatedBodyPressActive = false
            }
            if (popupMount.floatingPanel.handleMouseDown(mouseX, mouseY, button)) {
                return true
            }
            if (popupMount.popupEngine.shouldRouteSystemInputSlotMouseDownToDom(mouseX, mouseY, button)) {
                return popupMount.popupEngine.focusSystemInputSlotForDomEditing(mouseX, mouseY) { index ->
                    node.focusInputSlot(index, mouseX, mouseY)
                }
            }
            if (
                node.isDomInputRoutingReady() &&
                popupMount.popupEngine.shouldRouteSystemBodyIntentMouseDownToDom(mouseX, mouseY, button)
            ) {
                domDelegatedBodyPressActive = true
                return false
            }
            return popupMount.popupEngine.handleMouseDown(mouseX, mouseY, button)
        }

        override fun handleMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean {
            if (!state.active) return false
            if (domDelegatedBodyPressActive && button == MouseButton.LEFT) {
                domDelegatedBodyPressActive = false
                return false
            }
            if (popupMount.floatingPanel.handleMouseUp(
                    mouseX = mouseX,
                    mouseY = mouseY,
                    button = button,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                ) { rect ->
                    popupMount.popupEngine.forcePanelRect(popupMount.ownerToken, rect)
                }
            ) {
                return true
            }
            return popupMount.popupEngine.handleMouseUp(mouseX, mouseY, button)
        }

        override fun handleMouseWheel(mouseX: Int, mouseY: Int, delta: Int): Boolean {
            if (!state.active) return false
            return popupMount.popupEngine.handleMouseWheel(mouseX, mouseY, delta)
        }

        override fun handleKeyDown(keyCode: Int, keyChar: Char): Boolean {
            if (!state.active) return false
            if (shouldRouteSystemTextInputKeyDownToDom()) {
                return false
            }
            return popupMount.popupEngine.handleKeyDown(keyCode, keyChar)
        }

        private fun shouldRouteSystemTextInputKeyDownToDom(): Boolean {
            if (popupMount.popupEngine.debugOwnerDomain(popupMount.ownerToken) != ScreenDomainId.System) return false
            val focused = FocusManager.focusedNode() ?: return false
            if (focused !is SingleLineInputNode) return false
            val key = focused.key as? String ?: return false
            return key.startsWith("dsgl-system-color-picker-input-value-")
        }

        override fun open(
            anchorRect: Rect,
            title: String,
            state: ColorPickerState,
            style: ColorPickerStyle,
            width: Int,
            draggable: Boolean,
            closeOnOutsideClick: Boolean,
            onPreview: ((RgbaColor) -> Unit)?,
            onChange: ((RgbaColor) -> Unit)?,
            onCommit: ((RgbaColor) -> Unit)?,
            onClose: (() -> Unit)?,
        ) {
            this.draggable = draggable
            popupMount.popupEngine.open(
                ColorPickerPopupRequest(
                    owner = popupMount.ownerToken,
                    ownerDomain = ScreenDomainId.System,
                    anchorRect = anchorRect,
                    title = title,
                    state = state,
                    style = style,
                    width = width,
                    draggable = false,
                    closeOnOutsideClick = closeOnOutsideClick,
                    onPreview = onPreview,
                    onChange = onChange,
                    onCommit = onCommit,
                    onClose = onClose,
                ),
            )
        }

        override fun close() {
            popupMount.popupEngine.close(popupMount.ownerToken)
            state.dragSession.end()
            state.panelState.hide()
            state.active = false
            node.resetDomInputRoutingReadiness()
            domDelegatedBodyPressActive = false
        }

        override fun isOpen(): Boolean = popupMount.popupEngine.isOpenFor(popupMount.ownerToken)

        fun transientPortalNode(): DOMNode = popupMount.transientNode

        fun isTransientActive(): Boolean {
            val controller = popupMount.popupEngine.debugController(popupMount.ownerToken) ?: return false
            return controller.viewModeDropdownOpen() || controller.isEyedropperActive()
        }

        fun debugHeaderRect(): Rect? = popupMount.floatingPanel.headerRect()

        fun debugCloseRect(): Rect? = popupMount.floatingPanel.closeRect()

        fun debugBodyLayout(): ColorPickerLayout? = popupMount.popupEngine.debugBodyLayout(popupMount.ownerToken)

        fun debugState(): ColorPickerState? =
            popupMount.popupEngine
                .debugController(popupMount.ownerToken)
                ?.snapshot()

        fun captureEyedropperSample() {
            if (popupMount.popupEngine.captureEyedropperSample()) {
                popupMount.node.invalidateColorState()
                popupMount.transientNode.invalidateColorState()
            }
        }

        fun debugOwnerDomain(): ScreenDomainId? = popupMount.popupEngine.debugOwnerDomain(popupMount.ownerToken)
    }

    private class ColorPickerTransientPortalEntry(
        private val panelEntry: ColorPickerPortalEntry,
    ) : SystemPortalEntry {
        override val state: SystemPortalEntryState =
            SystemPortalEntryState(
                id = SystemPortalEntryId.ColorPickerTransient,
                order = 210,
                lane = SystemPortalLane.Transient,
            )
        override val node: DOMNode = panelEntry.transientPortalNode()

        override fun sync(frame: SystemPortalFrameContext) {
            state.active = panelEntry.state.active && panelEntry.isTransientActive()
        }
    }

    private companion object {
        private fun toFloatingPanelStyle(style: ColorPickerStyle): FloatingPanelStyle =
            FloatingPanelStyle(
                panelBackgroundColor = style.panelBackgroundColor,
                panelBorderColor = style.panelBorderColor,
                panelShadowColor = style.panelShadowColor,
                headerBackgroundColor = style.buttonBackgroundColor,
                headerBorderColor = style.inputBorderColor,
                closeButtonBackgroundColor = style.buttonBackgroundColor,
                closeButtonBorderColor = style.inputBorderColor,
                textColor = style.textColor,
                fontSize = style.fontSize,
            )
    }
}
