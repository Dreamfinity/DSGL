package org.dreamfinity.dsgl.core.inspector

import org.dreamfinity.dsgl.core.colorpicker.ColorPickerState
import org.dreamfinity.dsgl.core.colorpicker.ColorPickerStyle
import org.dreamfinity.dsgl.core.colorpicker.RgbaColor
import org.dreamfinity.dsgl.core.colorpicker.internal.SystemColorPickerPortalService
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleExpression
import org.dreamfinity.dsgl.core.style.StyleProperty
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class InspectorControllerTests {
    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
    }

    @Test
    fun `toggle activates and deactivating resets panel state and closes the picker`() {
        val pickerService = RecordingSystemColorPickerPortalService()
        val controller = InspectorController(colorPickerManager = pickerService)
        assertFalse(controller.active)

        controller.toggle()
        assertTrue(controller.active)

        controller.onPanelMinimizeTogglePressed()
        assertEquals(InspectorPanelState.Minimized, controller.panelState)

        controller.openColorPicker(selectedNode(), StyleProperty.BACKGROUND_COLOR, Rect(120, 80, 16, 16))
        assertTrue(controller.isColorPickerOpen())

        controller.deactivate()
        assertFalse(controller.active)
        assertEquals(InspectorPanelState.Expanded, controller.panelState)
        assertFalse(pickerService.isOpen())
    }

    @Test
    fun `installing a new picker service closes the previous one`() {
        val first = RecordingSystemColorPickerPortalService()
        val second = RecordingSystemColorPickerPortalService()
        val controller = InspectorController(colorPickerManager = first)
        controller.toggle()
        controller.openColorPicker(selectedNode(), StyleProperty.BACKGROUND_COLOR, Rect(120, 80, 16, 16))
        assertTrue(first.isOpen())

        controller.installColorPickerPortalService(second)
        assertFalse(first.isOpen())
        assertFalse(second.isOpen())
    }

    @Test
    fun `opening the picker for a color property applies preview change and commit literals`() {
        val pickerService = RecordingSystemColorPickerPortalService()
        val controller = InspectorController(colorPickerManager = pickerService)
        controller.toggle()

        val selected = selectedNode()
        StyleEngine.setInspectorOverrideLiteral(selected, StyleProperty.BACKGROUND_COLOR, "#FF112233").getOrThrow()

        controller.openColorPicker(selected, StyleProperty.BACKGROUND_COLOR, Rect(120, 80, 16, 16))

        val opened = pickerService.lastOpen
        assertNotNull(opened)
        assertTrue(pickerService.isOpen())

        opened.onPreview?.invoke(RgbaColor(0.25f, 0.5f, 0.75f, 1f))
        assertEquals("#FF4080BF", overrideLiteral(selected, StyleProperty.BACKGROUND_COLOR))

        opened.onChange?.invoke(RgbaColor(0f, 1f, 0f, 1f))
        assertEquals("#FF00FF00", overrideLiteral(selected, StyleProperty.BACKGROUND_COLOR))

        opened.onCommit?.invoke(RgbaColor(1f, 0f, 0f, 1f))
        assertEquals("#FFFF0000", overrideLiteral(selected, StyleProperty.BACKGROUND_COLOR))
    }

    @Test
    fun `opening the picker without an override still opens from the computed literal`() {
        val pickerService = RecordingSystemColorPickerPortalService()
        val controller = InspectorController(colorPickerManager = pickerService)
        controller.toggle()

        controller.openColorPicker(selectedNode(), StyleProperty.BACKGROUND_COLOR, Rect(120, 80, 16, 16))

        assertNotNull(pickerService.lastOpen)
        assertTrue(pickerService.isOpen())
    }

    private fun overrideLiteral(node: ContainerNode, property: StyleProperty): String? =
        (StyleEngine.inspectorOverrideFor(node, property) as? StyleExpression.Literal)?.value

    private fun selectedNode(): ContainerNode =
        ContainerNode(key = "selected-target").apply {
            bounds = Rect(980, 120, 180, 120)
        }

    private class RecordingSystemColorPickerPortalService : SystemColorPickerPortalService {
        var lastOpen: OpenCall? = null
        private var open: Boolean = false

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
            lastOpen =
                OpenCall(
                    anchorRect = anchorRect,
                    title = title,
                    state = state,
                    onPreview = onPreview,
                    onChange = onChange,
                    onCommit = onCommit,
                    onClose = onClose,
                )
            open = true
        }

        override fun close() {
            if (!open) return
            open = false
            lastOpen?.onClose?.invoke()
        }

        override fun isOpen(): Boolean = open
    }

    private data class OpenCall(
        val anchorRect: Rect,
        val title: String,
        val state: ColorPickerState,
        val onPreview: ((RgbaColor) -> Unit)?,
        val onChange: ((RgbaColor) -> Unit)?,
        val onCommit: ((RgbaColor) -> Unit)?,
        val onClose: (() -> Unit)?,
    )
}
