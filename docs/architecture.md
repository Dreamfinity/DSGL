# Architecture

## Core model

- A window (`DsglWindow`) defines UI by returning a DOM tree in `render()`.
- A screen host drives lifecycle, input, rebuild scheduling, layout, and painting.
- The retained DOM tree is reconciled across rebuilds instead of recreated from scratch every frame.
- A per-window hook runtime tracks hook state/effects across rebuilds.

## Main execution path

In MC 1.7.10, the primary loop is in `DsglScreenHost`:

1. `initGui()` installs the host services and, when the screen opens, creates and attaches the window. Minecraft calls
   `initGui()` again on every window resize and fullscreen toggle; that re-init resumes the open screen - the same
   window, hook state, retained tree, inspector and inspector edits. It refreshes the services and the viewport, calls
   `window.onResize`, and closes only the floating Application-portal UI placed against the old layout: the popups
   that dismiss on Escape or an outside press, today the context menu and the select. Panes stay open - the F10 window,
   which has no dismiss policy, and the colour picker, which opts out - and keep their position, pulled back inside a
   smaller window as far as they fit (a pane larger than the window is pinned to its top-left corner). The choice is
   each entry's viewport-change policy, read for every floating controller of the Application portal rather than per
   widget name; open modals are left to the application, which closes them.
   `onGuiClosed()` ends the screen, so the next `initGui()` opens it afresh, with a new window, hook state and
   retained tree.
2. Each frame (`drawScreen`), the host checks whether a rebuild is needed.
3. If needed, the host calls `window.render()` inside a hook render session.
4. The new tree is reconciled into the retained tree (`DomTree.reconcileWith(...)`).
5. Layout commit runs through `DomTree.render(...)`.
6. Paint commands are generated via `DomTree.paint(...)`.
7. The adapter (`Mc1710UiAdapter`) executes render commands.

The host can still paint previously committed commands if rebuild/layout/paint fails in a frame.

## Rebuild and reconcile

Rebuild triggers include:

- window invalidation (`state(...)`, hook state changes)
- viewport/size changes
- hot-reload signal (when enabled)

On rebuild, DSGL:

- builds a fresh tree from the window
- reconciles into the retained tree
- keeps compatible nodes
- cleans up detached subtrees/listeners

This is why stable keys matter for focus/state continuity.

## Style resolution in the runtime

Style data is resolved from:

- inline style DSL on elements/components
- DSS stylesheets loaded by `StylesheetManager`
- inspector overrides (application scope)

`StyleEngine` applies computed styles before layout and also during paint when style revisions or pseudo/selector state
require it.

Style scope is explicit:

- Application root and Application portal trees use application scope
- System root and System portal trees use system scope
- Debug root and Debug portal trees use debug scope

## Layout and paint responsibilities

`DomTree.render(...)`:

- applies styles for current scope
- resolves layout style values
- performs layout
- commits ref bindings

`DomTree.paint(...)`:

- updates style/scroll/sticky visual state if needed
- rebuilds render-command chunks when dirty
- emits final render commands for the frame

So, layout is not a one-time setup step, it is part of the frame pipeline when invalidated.

## Hook runtime integration

The host controls hook session boundaries:

- `beginRenderBuild(...)`
- `endRenderBuild()`
- `commitRenderBuild()` on successful rebuild
- `discardRenderBuild()` on failed/aborted rebuild

This is the basis for DSGL effect semantics (commit-bound effects, discard-safe behaviour). Hook state cleanup is
commit-bound too: the state a render did not reach - components it did not render, hooks a component no longer calls -
is dropped when that render is committed, never when it is discarded. A discarded render instead drops what it created
and keeps the rest, so when the render threw, the previous tree stays on screen with its components' state and effects
intact. A render that is neither committed nor discarded gets its cleanup at the next `beginRenderBuild`. A hot-reload
remount is the exception: it resets its subtree at once, and later rebuilds keep remounting on a changed hook until a
hot-reload rebuild is committed.

When hot-reload mode is active, hook signature mismatches can request subtree remount/reset instead of crashing the
entire rebuild.

## Screen domain model

DSGL screens are composed from domain surfaces. The authoritative surface contract is `ScreenDomainSurfaces`.

The screen domains are:

- Application
- System
- Debug

Every domain has the same pair of surfaces:

- root
- portal

Empty roots and empty portals are valid. System root and Debug portal do not require special mechanics just because some
screens currently have no content there. The current Debug pane is mounted as Debug root DOM, and Debug has a real portal
host even when no Debug portal entries are active.

## Domain surface ordering contract

`ScreenDomainSurfaces` defines the render and input ordering:

- paint order: `Application root -> Application portal -> System root -> System portal -> Debug root -> Debug portal`
- input priority: `Debug portal -> Debug root -> System portal -> System root -> Application portal -> Application root`

Any future refactor must preserve these orders unless a deliberate architecture change is explicitly approved.

## Domain surface ownership contract

### `DsglScreenHost` owns

- adapter/backend lifecycle integration
- frame orchestration across domain surfaces
- rebuild/layout/paint guard rails and fallback behaviour
- top-level domain-surface composition and contract-ordered input routing
- global cleanup across host-managed portal services on close

`DsglScreenHost` is the current screen-level orchestrator.

### Domain surface hosts own

- a specific `ScreenDomainSurface`
- viewport-local lifecycle for that surface
- render/paint/input forwarding for that surface
- cleanup of state mounted through that surface
- optionally, an `inspectableRoot`: the DOM root devtools may browse for that surface. When a host offers one, its
  layout must be current whenever the surface is render- or input-enabled, because the inspector highlights and
  hit-tests with its node bounds

Screen/runtime ownership classes now use domain/portal terminology, and their runtime contract is domain-surface-first
through `DomainSurfaceHost`.

### Portal hosts own

- portal entry registration
- active entry paint/input order
- entry lifecycle cleanup
- validation that entries are mounted into their owning domain portal surface
- generic portal-entry policy metadata and evaluation for dismiss, backdrop consumption, focus intent, lifecycle,
  placement, and protected inside regions

Portal hosts are physical mount points for floating UI in their owning domain. They are not separate domains or hidden
widget runtimes.

Portal entry policies are generic. Component-specific behavior remains in the mounted portal DOM subtree or in temporary
helper engines during migration. Outside-pointer policy is evaluated topmost-first against active portal entries. Inside
entry interaction is determined from the entry DOM, entry bounds, or explicit protected bounds; it must not depend on
widget type. Once a portal DOM tree is selected for input, events bubble inside that physical portal tree only, not into
the owning domain root DOM or another domain.

## Shared domain mechanics

The following mechanics should converge into common expectations across all domains:

- explicit per-frame phases (`input frame prep -> sync -> render -> paint -> clear refs`)
- explicit surface input enable/disable gating
- predictable DOM and policy-based input routing for eligible surface content
- screen/domain-aware keyboard targeting: key-down and key-up target the one focused node only when that node belongs to
  the selected physical domain surface tree
- shared DOM-node pointer capture bookkeeping for root and portal DOM dispatch (`PointerCaptureSession`): captured
  nodes continue receiving move/release/cancel until capture ends, and keyed captures can restore across
  retained-DOM reconciliation
- stable portal-entry ownership (`id`, active/open state, placement/drag session ownership where applicable)
- explicit viewport/bounds/coordinate handling with no hidden fallback geometry assumptions

## Domain-specific ownership

- Application root and Application portal share application styling semantics.
- System root and System portal are isolated from application styling.
- Debug root and Debug portal are isolated from application styling.
- Domain-specific behaviour stays in its owning domain or portal service.

## Intentional distinctions vs accidental gaps

Intentional distinctions:

- split between Application, System, and Debug ownership
- split between each domain root and portal surface
- scope-driven ownership for transient portal routing
- explicit Debug domain ownership for debug-only diagnostics and controls

Remaining explicit limits:

- `DsglScreenHost` still owns top-level pointer, hover, and input routing between domain surfaces. DOM-node pointer
  capture bookkeeping is shared between root and portal DOM dispatch. Application-owned DnD drag ghosts now paint through
  an Application portal entry while preserving the existing DnD session model.
- implementation names that describe screen/runtime ownership now use domain/portal terminology.
- system Inspector/color-picker entries still use system-specific manual dispatch plus DOM fallback where text editing
  and panel dragging require it.
- modal focus/session state is still modal-specific through `ModalPortalSessionStore`, but modal focus requests are
  scoped to the mounted modal portal root where available.

## Non-regression invariants for domain refactors

- preserve domain-surface ordering for both paint and input
- preserve ownership separation between Application, System, and Debug domains
- preserve application/system/debug scope separation and style isolation boundaries
- preserve inspector drag behaviour and pointer-capture semantics
- preserve transient portal ownership as owner-token/session based, not cursor-derived ownership
- preserve anti-click-through behaviour: once a higher-priority surface consumes input, lower surfaces do not receive it
- preserve pointer-sequence ownership: when a higher-priority surface consumes pointer-down, the matching pointer-up
  remains owned by that higher surface sequence and must not synthesize an Application root click if the portal state
  changes before release
- preserve central pointer-capture cleanup: captured DOM nodes receive move/release/cancel until capture ends, consumed
  pointer events do not arm lower-root DnD, and active modal portals must not leak Application-root DnD ghosts
- preserve DnD ghost portal ownership: Application-owned drag ghosts paint through Application portal entries without
  adding another root/portal/widget capture bookkeeping path

Public helper APIs such as modal/select/context-menu/color picker sit on top of this model; low-level domain/portal
internals are not a stable app extension API.

Keyboard events follow DOM-like targeting. A screen still has one active focused element. The focused element belongs to
a domain through its mounted DOM tree, and key-down/key-up dispatch selects a domain surface before posting the event to
that focused node. Bubbling then stays inside that node's physical DOM tree. Screen/global shortcuts such as debug
toggles and style reloads remain explicit screen-host dispatcher behavior.

Focus is dropped and re-resolved by rules that belong to the library, not to any one domain. A node loses focus when a
press resolves to no focusable ancestor, when a press inside its surface resolves to no node at all, when Escape
reaches that surface without the focused node cancelling it, and when a floating panel's own chrome consumes a press
to start a move or resize, or to close the panel. The last three are surface-scoped: a press or a panel drag only blurs
focus that belongs to the surface it happened in, so one panel's chrome cannot blur an editor somewhere else. Closing a
panel or popup always drops focus held inside it, since the content it unmounts can no longer hold focus meaningfully.

The inspector's tree navigation handles keys on the System portal's manual path, which runs before the DOM router
delivers a key to the focused node. It yields whenever a text input or text area is focused, on any surface, so arrow
keys and Enter reach the field being edited instead of moving the tree selection.

Escape with nothing focused closes one thing at a time, topmost first, following the surface order. On the System
portal, the inspector's colour picker closes itself, and an armed pick is cancelled. Anything else goes on down, so an
Application-portal modal or menu still gets it first. A focused input inside a modal comes before the modal: its Escape
blurs it, like any focused input's, and only the next one reaches the modal. Only an Escape that no surface claims reaches the screen host's close
point, and there an open inspector is closed instead of the screen, because closing the screen clears every inspector
edit.

Retention is part of finishing a reconcile, because reconciliation is what invalidates node identity.
`DomTree.reconcileWith` re-resolves focus for the tree it just reconciled — by node key first, then by recorded
position — so focus follows a node that was replaced and is cleared when that node is gone from the next template. It
is scoped to the tree that owns focus: a surface reconciling its own tree never disturbs an editor on another one, and
a path recorded in one tree is not resolved against a different one. **Give focusable nodes stable keys.** Key-based
retention is exact; the positional fallback is only as stable as the surrounding child indices.

Select popup ownership is scope-aware: application-owned selects route through the application portal service, and
system-owned selects route through the system portal service. The select popup is mounted as a portal entry with a real
portal DOM node. Pointer and wheel input for the popup routes through that portal DOM tree first; outside pointer
dismissal uses generic portal-entry policy evaluation before lower-priority surfaces can receive the same pointer
sequence. `SelectEngine` remains a temporary helper for select state, measurement, placement, animation, keyboard
navigation, and paint primitives rather than an independent screen-level runtime owner.

Modal presentation is mounted as application portal DOM while `modalPortal` keeps regular content in the application root.
Modal pointer-down containment, backdrop dismissal, consume-only static backdrop behavior, and anti-click-through use
generic portal-entry policies. The screen coordinator also preserves higher-surface pointer sequence ownership so a
portal-consumed backdrop press cannot release into an Application root click after modal state changes.
`ModalPortalSessionStore` owns the modal-specific stack/focus/trap/restore session state as a bounded implementation
detail, with focus restores scoped to the modal portal DOM root where available.

A modal never moves focus into itself: the user picks the control, and nothing focused is a valid state inside a
modal. What it does is keep focus off the page it covers. When a modal becomes the top one - opened, or stacked on
another - it clears focus held anywhere behind it; a modal with `trapFocus` does the same on every frame. Focus is
only ever cleared, never moved in, and three places are left alone: its own top dialog and those of modal portals
painted above it (a modal covers the modals of portals below it, as it covers the page); a node under the System portal
root or the Debug root - an inspector field, the colour picker's inputs; and nothing focused. Those two roots name their surface through
`DomainSurfaceRoot`; Application trees are unclaimed on purpose. **Any tree above the Application portal that can hold
focusable controls must have a root that implements `DomainSurfaceRoot`** - including a future Debug-portal entry,
whose node is the top of its own tree - or an open modal will clear its focus. Closing a modal gives focus back to what
held it when the modal opened (`restoreFocus`), except that focus on a higher surface is neither remembered nor taken.

A press on a modal's backdrop blurs an input focused in it, as a press outside an input does anywhere. Keys follow the
same rule as everywhere else: focus inside the top dialog gets them first, so an input there takes its Escape and
blurs. Any other Escape reaches the modal - a `keyboard` modal closes, one with `keyboard = false` swallows it - and
any other key typed with nothing focused is swallowed by the Application portal after its DOM and popups had their turn,
so the page behind a modal stays as inert to the keyboard as it is to the pointer.

Inspector and system color picker UI are system portal entries. They keep system style isolation and may still use
system-domain manual dispatch plus DOM fallback internally where native Inspector/color-picker DOM editing requires it.

The inspector browses more than the application root. The screen host passes it every surface whose host offers an
`inspectableRoot` and is render- or input-enabled - today the Application portal, which holds open modals and the
floating window. The System portal and Debug surfaces are deliberately not offered: their styling is isolated from the
application's, so the inspector's style panes and edits would not describe or reach them. Pick mode asks surfaces in
input-priority order, so an open modal, which consumes every press, is picked over the page behind it. Pick is
geometric - the topmost node containing the point, on any offered surface - while input goes to interactive targets
on input-enabled surfaces, so the two can differ at the edges: a panel's drop shadow, or a surface whose input is
switched off in the debug toggles. Nodes that only mount or position a surface's content - the application portal
root and its debug tint, modal roots, the floating-window host, floating-panel roots - are viewport-sized and would
contain every point, so they set `DOMNode.isSurfaceScaffold` and pick sees through them. **Any new full-surface mount
node on an inspected surface must set it**, or it will swallow every pick there. The System and Debug mount nodes are
not flagged, because those surfaces are not inspected; they must be before they are offered.

DnD drag visuals are floating UI. Application-owned drag ghosts are represented as Application portal entries and are
painted as part of the Application portal surface, after Application root content and before later higher-domain
surfaces. The DnD engine still owns drag session state, smoothing, source hiding, drop target tracking, and preview
command production. Portal ownership only decides where the visual ghost is mounted and staged (`ApplicationDndGhostPortalController`
in `ApplicationPortalHost.kt` implements this entry). While an Application
modal portal is active, lower Application-root DnD ghost output remains suppressed so modal-owned pointer sequences do
not leak stale root ghosts. System/Debug-owned drag visuals are reserved for the owning domain portal when such drag
sources exist.

## Where to inspect next

- Runtime host path: `adapters/mc-forge-1-7-10/src/main/kotlin/org/dreamfinity/dsgl/mcForge1710/DsglScreenHost.kt`
- Retained tree + reconcile/layout/paint: `core/src/main/kotlin/org/dreamfinity/dsgl/core/DomTree.kt`
- Style runtime: `core/src/main/kotlin/org/dreamfinity/dsgl/core/style/StyleEngine.kt`
- Stylesheet loading: `core/src/main/kotlin/org/dreamfinity/dsgl/core/style/StylesheetManager.kt`
- Hook lifecycle runtime: `core/src/main/kotlin/org/dreamfinity/dsgl/core/hooks/ComponentHookRuntime.kt`
- `@UiComponent` transform: `dsgl-compiler-plugin/src/main/kotlin/org/dreamfinity/dsgl/compiler/`
- Devtools inspector (written in the DSGL DSL): `core/src/main/kotlin/org/dreamfinity/dsgl/core/inspector/declarative/`
- Portal input capture: `core/src/main/kotlin/org/dreamfinity/dsgl/core/portal/input/PointerCaptureSession.kt`
- Application portal host + DnD ghost controller: `core/src/main/kotlin/org/dreamfinity/dsgl/core/portal/ApplicationPortalHost.kt`
