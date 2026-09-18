package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

import net.minecraft.init.Items
import net.minecraft.item.ItemStack
import org.dreamfinity.dsgl.core.dnd.DndListeners
import org.dreamfinity.dsgl.core.dnd.Draggable
import org.dreamfinity.dsgl.core.dnd.Sortable
import org.dreamfinity.dsgl.core.dsl.ComponentProps
import org.dreamfinity.dsgl.core.event.Event
import org.dreamfinity.dsgl.mcForge1710.McItemStackRef

internal data class DndDemoItem(
    val id: String,
    val label: String,
    val stack: McItemStackRef,
)

internal enum class DndLaneIndicator {
    NONE,
    BEFORE,
    AFTER,
}

internal data class DndSectionState(
    val items: List<DndDemoItem> = defaultDndItems(),
    val hoverZone: String = "none",
    val lastAction: String = "none",
    val transferTypes: String = "-",
    val dropEffect: String = "none",
    val activeItem: String = "none",
    val dragTickCount: Int = 0,
    val ghostEnabled: Boolean = true,
    val hideSourceWhileDragging: Boolean = false,
    val smoothFactor: Double = DEFAULT_SMOOTHING,
    val reorderHoverTargetId: String? = null,
    val reorderHoverInsertAfter: Boolean = false,
    val reorderHoverLaneAppend: Boolean = false,
    val debugOverId: String = "none",
    val debugOverContainerId: String = "none",
    val debugCandidatesCount: Int = 0,
    val debugInsertPosition: String = "none",
    val debugExcludesActiveCard: Boolean = true,
    val boxes: Map<String, List<DndDemoItem>> =
        linkedMapOf(
            "box-a" to emptyList(),
            "box-b" to emptyList(),
            "box-c" to emptyList(),
        ),
)

internal data class LaneHoverIntent(
    val targetId: String?,
    val insertAfter: Boolean,
    val append: Boolean,
)

/**
 * Carries the section's single `useState` cell to the handler and view functions that live in sibling files.
 *
 * It holds the **accessors**, never a copy of the value: `useState`'s delegate binds by property name, so passing
 * the delegate itself and re-`by`-ing it elsewhere would register a second hook under a different name and corrupt
 * hook identity. Because only the accessors cross the file boundary, a handler that writes [state] and then reads it
 * back still observes its own write, exactly as it did when every handler was a local closure.
 */
internal class DndStore(
    private val read: () -> DndSectionState,
    private val write: (DndSectionState) -> Unit,
    val onInfo: (String) -> Unit,
    val onLogHook: (String, Event, String?) -> Unit,
) {
    var state: DndSectionState
        get() = read()
        set(value) {
            write(value)
        }

    /** Read-modify-write against the live cell, for the common `state = state.copy(...)` shape. */
    fun update(block: (DndSectionState) -> DndSectionState) {
        write(block(read()))
    }

    fun log(name: String, event: Event, note: String? = null) = onLogHook(name, event, note)
}

internal fun defaultDndItems(): List<DndDemoItem> =
    listOf(
        DndDemoItem(
            id = "apple",
            label = "Apple",
            stack = McItemStackRef(ItemStack(Items.apple, 1, 0)),
        ),
        DndDemoItem(
            id = "bread",
            label = "Bread",
            stack = McItemStackRef(ItemStack(Items.bread, 1, 0)),
        ),
        DndDemoItem(
            id = "carrot",
            label = "Carrot",
            stack = McItemStackRef(ItemStack(Items.carrot, 1, 0)),
        ),
        DndDemoItem(
            id = "diamond",
            label = "Diamond",
            stack = McItemStackRef(ItemStack(Items.diamond, 1, 0)),
        ),
    )

/**
 * Props for [cardWithItem]. Extending [ComponentProps] means the inherited `key` seeds the component's sibling
 * identity as well as the root DOM node's key, so one value drives both - no `key(id) {}` wrap needed at the call
 * site. [dragDescriptor] cannot be called `draggable`: [ComponentProps] already declares a `draggable: Boolean`.
 */
internal data class CardWithItemProps(
    val item: DndDemoItem,
    val dragDescriptor: Draggable? = null,
    val sortDescriptor: Sortable? = null,
    val draggableEnabled: Boolean = true,
    val highlighted: Boolean = false,
    val insertionIndicator: DndLaneIndicator = DndLaneIndicator.NONE,
    val extraListeners: DndListeners = DndListeners(),
) : ComponentProps()
