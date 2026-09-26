# Devtools inspector and components

DSGL ships an in-game inspector: a DOM tree, a component tree, and a render profiler, rendered by DSGL itself in the
System portal so it never inherits your application's styling.

## Opening it

- **F12** toggles the inspector on any DSGL screen. Hold **Left Shift** to suppress it, so `Shift+F12` stays free.
- **Escape** closes the topmost thing open, one press at a time. With a field or control focused, it goes to that
  field. Otherwise it closes the inspector's colour picker, or cancels an armed pick, or goes to an open modal or menu.
  A modal or menu closes on it, except a modal set to ignore Escape, which still keeps it. When nothing else claims the
  Escape, it closes the inspector itself, keeping every edit, as F12 does. The next Escape after that closes the screen
  as usual.
- In the demo mod, **J** opens the showcase window, which is the easiest place to explore the inspector.

The panel is draggable and resizable, and can be minimised. A **pick** button next to the tabs lets you click a node
on screen to select it. Pick follows input order: when a modal is open, clicking over it selects the modal's content,
not the page behind it.

## The three tabs

| Tab | Shows |
| --- | --- |
| **Elements** | The retained DOM tree - one row per `DOMNode`, in child order. Selecting a row shows its box model and resolved styles, and highlights it on screen. The application root comes first; below it, a collapsed `[application-portal]` row holds what the application portal mounts - its debug-tint node first, then open modals and the floating window. |
| **Components** | The component tree: which `@UiComponent` functions are currently rendering, their identity, and the hooks each one owns. |
| **Profiler** | The same components as a flat list, sorted by render count so the hottest are first. Not a tree - there is no indentation or expansion here. |

Elements and Components are two different trees over the same UI, and they do not map one-to-one. A component may
emit several DOM nodes, one, or none at all.

## Editing values

The numbers in the Elements tab's box model are editable: click one, type, and the element restyles as you type.
Editing follows browser devtools, except that Enter keeps the field focused, so Enter then Escape means "keep the
value, then leave the field":

| You do | What happens |
| --- | --- |
| Type | The value applies live, one keystroke at a time. |
| **Escape** | Cancels the edit and leaves the field. The property goes back to exactly what it was before you started - if the element had no inspector edit on it, the one you made is removed rather than overwritten with the old number. |
| **Enter** | Keeps the value. The field stays focused, so you can keep adjusting it. |
| Click elsewhere | Keeps the value. |
| Empty the field, then Enter or click elsewhere | Counts as a cancel: the previous value comes back. |

While a field is focused it owns the keyboard: the arrow keys and Enter go to the field rather than moving the
Elements tree selection. The tree navigates by keyboard only when nothing is being edited.

While you type, the field and the element change. The rest of the inspector - the content size, the Styles and
Computed panes - catches up once the edit ends with Enter, Escape or a click elsewhere, as soon as the element has
restyled; sooner if the screen re-renders on its own meanwhile.

These edits are **inspector overrides**. They restyle the running screen only and are never written to your
stylesheets or code.

!!! note "What clears inspector edits"
    Edits live only as long as the screen: closing it clears every inspector override. Resizing the game window or
    toggling fullscreen does not - the screen, the inspector and your edits carry on. A stray Escape while the inspector
    is open does not either: it closes the inspector, not the screen, and your edits stay applied. With the inspector
    closed, the next Escape closes the screen and clears them.

## Reading the Components tree

A row is one **component instance**. Its label is the function name, followed by how that instance is distinguished
from its same-named siblings:

```text
- root
  - contextMenuSection
      contextMenuStatus
    - contextMenuEntryList
        contextMenuEntryTile[fs.docs]
        contextMenuEntryTile[fs.readme]
```

- `name[someKey]` - the instance has an explicit key, so its identity survives reordering.
- `name` alone - no key, so identity is the ordinal position among same-named siblings.
- a dim `inferred` tag - not a declared component. DSGL synthesised a frame for an unannotated helper that calls
  hooks, by walking the call stack, and named it after the helper. Annotating the helper removes the tag.

**DSGL frames** are hidden until you ask for them. Each drag-and-drop hook opens a component frame of its own:
`useDraggable` and `useDroppable` keyed by the node key you passed, `useSortable` a binding row keyed by its container
and node key plus a `useDraggable` and a `useDroppable` of its own, and `useDragDropMonitor` an unkeyed row. A sortable
list would otherwise show several DSGL rows per item. Tick **DSGL frames** above the tree to list them, tagged `dsgl`,
as children of the component that called them (an excerpt):

```text
    - contextMenuEntryList
        useDroppable[section.contextMenu.list]       dsgl
      - contextMenuEntryTile[fs.docs]
          useDraggable[context.fs.tile.fs.docs]      dsgl
          useDroppable[context.fs.tile.fs.docs]      dsgl
```

While they are hidden, anything a DSGL frame would have held is shown under the nearest row that is not hidden.

A selected component's details show how many times it has rendered - the same count as the Profiler tab.

Open modals get rows of their own. While a `modalPortal` has any modal open, a `modalPortal[<portal key>]` row appears
under the nearest component that called it - the `@UiComponent` above the call, or `root` - after the rows of the
portal's own content, holding one
`modal[<ModalSpec.key>]` row per open modal, topmost last. In the demo the whole page is that content:

```text
- root
    modalsSection
    renderEventInspectorPanel
    renderChecklistPanel
  - modalPortal[showcase.modalPortal]
      modal[modal.flow.1]
      modal[modal.flow.2]
```

A modal's row owns its backdrop, dialog and content, and the hooks its content calls (see
[Hooks inside modals](hooks.md#hooks-inside-modals)). Rows appear and disappear as modals open and close.

Selecting a component highlights the DOM node it owns and can reveal it in the Elements tab.

### Row order

Siblings are listed in the order they were entered during the **current** render, so the tree tracks the live UI:
rows reorder when your list reorders, appear when a component mounts, and disappear when it stops rendering.

Two cases where the order cannot mirror the screen exactly, by construction:

- a component that emits no DOM at all - the drag-and-drop hook frames above - has no position on screen, and is
  listed next to the component that entered it;
- a component rendered into a portal - a modal, or a component inside one - has its nodes under
  `[application-portal]`, not under the application root. "Reveal in Elements" still finds them there. A modal's row owns its full-screen backdrop, so its highlight
  covers the whole screen and Reveal selects that backdrop; the dialog is its child.

## Declaring a component

Annotate a `UiScope` extension function:

```kotlin
@UiComponent
fun UiScope.counterCard(title: String) {
    var count by useState(0)
    div({ key = "card.$title" }) {
        text("$title: $count")
        button("+1", { onMouseClick = { count += 1 } })
    }
}
```

The component's name in the tree is the function's own name. The compiler plugin rewrites the body to

```kotlin
enterComponent("counterCard", propsKey)
try { /* original body */ } finally { leaveComponent() }
```

so the frame is always closed, including when the body returns early or throws.

### What can be annotated

- Any extension function on `UiScope`, including `private` and local functions.
- Block bodies and expression bodies, with any return type - the value is passed through unchanged.
- Functions that call hooks, and functions that call none. **Calling hooks is not a reason to leave a component
  unannotated:** hook state is keyed by component identity, and identity is stable across renders, so a component
  keeps its state as long as it keeps its place in the tree.

### What the compiler rejects

Each of these is a compile error prefixed with `[dsgl]`, not a silent skip:

- no `UiScope` receiver, or a different receiver type;
- no body - `abstract`, `expect` and `external` functions;
- anonymous functions, which have no name to use;
- `tailrec` functions, because the component frame would defeat the tail-call optimisation;
- `suspend` functions, because a component frame cannot outlive the synchronous render that opened it.

There is one more, reported once per module: if `@UiComponent` is used but the DSGL runtime bridge cannot be
resolved, the build fails rather than quietly producing an untransformed binary.

## Sibling identity

When the same component renders several times under one parent, DSGL needs to know which instance is which, or hook
state follows the slot instead of the item. Identity comes from one of three sources, in this order:

1. the `key` of a [`ComponentProps`](custom-components.md) object the function receives;
2. a call-site `key(id) { ... }` block;
3. otherwise, the ordinal position - the tree then shows the bare name, with no `[key]` after it.

Lists that reorder, or that can lose an entry from the middle, want a stable key derived from a domain id rather than
the loop index. The Components tab is the fastest way to check you got it right: expand the parent and look for rows
with no `[key]` where you expected one.

## Enabling the plugin in your own module

The transform is a Kotlin K2 compiler plugin, applied per module:

```kotlin
dependencies {
    "kotlinCompilerPluginClasspath"(project(":dsgl-compiler-plugin"))
}
```

It is not published to a repository yet, so this works inside the DSGL build only.

## Limitations

- Experimental, and K2 only.
- The plugin and `:core` must come from the same build - the transform calls into a runtime bridge in `:core`.
- `tailrec` and `suspend` components are unsupported by design (see above).
- Components with no key fall back to positional identity; that is a real behaviour, not a bug to report.
- The inspector renders in the System portal and is deliberately isolated from application styling, so your
  stylesheets do not affect it and it does not affect them.
- The inspector reaches the application root and the application portal only. The System portal (where the inspector
  itself and the system colour picker live) and the Debug surfaces are not inspected: their styling is isolated from
  the application's, so the Styles pane would misreport them, and edits there would not apply.
- Select popups, context menus, the colour-picker popup and drag ghosts are painted directly rather than built as DOM,
  so they have no rows and a pick passes straight through them.
- Style edits are keyed by node key. Every open modal shares keys such as `modal.header`, so an edit on one modal's
  header applies to all of them.
- Opening a modal, stacking one on top of it, or closing the top one moves focus into the modal once, even out of an
  inspector field you were editing. Click the field again to carry on: an open modal does not take focus back while
  you edit.
- IntelliJ does not know about the transform; the generated `enterComponent`/`leaveComponent` calls are invisible in
  the editor and appear only in compiled output.

## Practical checklist

- Annotate the components you want to recognise by name in the tree; the cost is one frame per call.
- Give a stable key to anything rendered in a list.
- Treat `inferred` rows as a hint that a hook-using helper is worth annotating.
- Use the Profiler tab to find components re-rendering more than you expected, then the Components tab to see why.
- Remember the two trees differ: a missing Elements row does not mean a missing component, and vice versa.

Next: [Hot-reload agent setup](hot-reload-agent.md).
