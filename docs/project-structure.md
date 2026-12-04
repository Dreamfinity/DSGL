# Project Structure

## Top-level modules

- `core/`
  DSGL runtime and public DSL that is not Minecraft-version-specific.

- `adapters/mc-forge-1-7-10/`
  Minecraft 1.7.10 screen host and renderer adapter integration on top of `core`.

- `adapters/mc-forge-1-7-10/demo/`
  Demo mod and showcase window/sections used as real usage examples and manual playground.

- `dsgl-compiler-plugin/`
  Kotlin K2 compiler plugin that wraps `@UiComponent` functions in a component frame. See
  [Devtools inspector and components](devtools-inspector.md).

- `dsgl-hot-reload-agent/`
  Native Rust JVMTI agent submodule for hot-reload signaling. Built with Cargo, not with Gradle module tasks.

## `core/` structure

- `src/main/kotlin/org/dreamfinity/dsgl/core/dsl/`
  Public DSL surface (`ui`, `UiScope`, element/component builders, `StyleScope`, `ComponentProps`,
  `@UiComponent`).

- `src/main/kotlin/org/dreamfinity/dsgl/core/DsglWindow.kt`
  Window contract and hook render-session lifecycle bridge for hosts.

- `src/main/kotlin/org/dreamfinity/dsgl/core/DomTree.kt`
  Retained DOM tree: reconcile, layout, paint command generation, ref commit.

- `src/main/kotlin/org/dreamfinity/dsgl/core/hooks/`
  Hook runtime and hook APIs (`useState`, `useEffect`, `useMemo`, etc.).

- `src/main/kotlin/org/dreamfinity/dsgl/core/style/`
  DSS parsing, stylesheet loading, style registry/model, computed style application.

- `src/main/kotlin/org/dreamfinity/dsgl/core/dom/`
  DOM node implementations, layout models, reconcile helpers, overflow/positioning behaviour.

- `src/main/kotlin/org/dreamfinity/dsgl/core/inspector/declarative/`
  The in-game devtools inspector, itself written in the DSGL DSL and rendered in the System portal.

- `src/main/kotlin/org/dreamfinity/dsgl/core/portal/`
  Domain-surface and portal runtime contracts, portal hosts, and floating UI helpers.

- `src/main/kotlin/org/dreamfinity/dsgl/core/components/`, `select/`, `contextmenu/`, `colorpicker/`, `dnd/`
  Higher-level public helpers and advanced interaction systems.

- `src/test/kotlin/...`
  Main regression coverage (hooks, layout, style, domain/portal input, helper systems).

## `adapters/mc-forge-1-7-10/` structure

- `src/main/kotlin/org/dreamfinity/dsgl/mc1710/DsglScreenHost.kt`
  Main runtime host path for lifecycle, rebuild, input routing, and layer composition.

- `src/main/kotlin/org/dreamfinity/dsgl/mc1710/Mc1710UiAdapter.kt`
  Executes `RenderCommand` output against MC/LWJGL 1.7.10 APIs.

- `src/main/kotlin/org/dreamfinity/dsgl/mc1710/text/`
  MSDF runtime text rendering integration.

- `src/main/kotlin/org/dreamfinity/dsgl/mc1710/scissorsHelper/`
  Scissor/clipping helper code for backend rendering.

## `adapters/mc-forge-1-7-10/demo/` structure

- `src/main/kotlin/.../demo/ShowcaseWindow.kt`
  Main demo window.

- `src/main/kotlin/.../demo/sections/`
  Focused examples by feature area (layout, hooks, stylesheets, DnD, modal/select/context menu, etc.).

- `build.gradle.kts` + `gradle.properties`
  Demo run configuration, including optional hot-reload agent wiring.

## Build and release structure

- `settings.gradle.kts`
  Includes the Gradle multi-module build (`:core`, `:adapters:mc-forge-1-7-10`, `:adapters:mc-forge-1-7-10:demo`).

- `build.gradle.kts` (root)
  Shared tasks (font atlas generation/compression, module bump tasks, convenience aliases).

- `build-logic/src/main/kotlin/*.conventions.gradle.kts`
  Internal Gradle convention plugins used by modules.

- `core/gradle.properties`, `adapters/mc-forge-1-7-10/gradle.properties`, `adapters/mc-forge-1-7-10/demo/gradle.properties`
  Module-level version/build flags and run properties.

## Docs and site

- `docs/`
  MkDocs content pages.

- `mkdocs.yml`
  Site nav and MkDocs configuration.

- `theme/`
  MkDocs Material overrides.

## Assets/tooling directories

- `fonts/`
  Source font assets.

- `precompiled_fonts*` directories
  Generated/prebuilt font artefacts consumed during resource packaging.

## Where should I change X?

- DSL/API behaviour: start in `core/.../dsl/` and relevant `core/hooks` or component package.
- Runtime frame behaviour: start in `adapters/mc-forge-1-7-10/.../DsglScreenHost.kt` and `core/DomTree.kt`.
- Style parsing/application: start in `core/style/`.
- Domain/portal routing and ordering: start in `core/portal/` plus host integration in `DsglScreenHost`.
- Demo regressions/examples: `adapters/mc-forge-1-7-10/demo/src/main/kotlin/.../demo/sections`.
