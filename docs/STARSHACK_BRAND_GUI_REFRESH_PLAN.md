# Starshack Brand & GUI Refresh Plan

## Goal
Refresh Starshack's brand mark, ClickGUI, and HUD to match the approved dark graphite / restrained blue concept while preserving Minecraft 1.8.9 Forge behavior and existing module functionality.

## Fixed visual direction
- Graphite and deep-neutral surfaces; avoid large translucent/glass layers.
- One restrained cool-blue accent; no competing blue-to-cyan gradient system.
- Clear typography hierarchy; avoid using the thinnest font weight for every label.
- Consistent spacing, borders, radii, and control sizes.
- A compact geometric S mark that remains recognizable at small sizes.
- Selected, hovered, enabled, and disabled states must remain visually distinct.

## Implementation stages

### 0. Baseline and scope
- Inspect current ClickGUI, HUD renderers, logo assets, font helpers, and render utilities.
- Record current branch/base and identify existing behavior that must not change.
- Keep all work on `design/brand-and-clickgui-refresh`; never write to `main`.

**Exit criteria:** affected files and dependencies are known; baseline build/test commands are identified.

### 1. Brand mark and assets
- Replace the oversized/transparent legacy mark with a clean geometric S mark.
- Prepare appropriately sized assets for GUI and other UI surfaces.
- Verify resource paths, alpha edges, and scaling.

**Exit criteria:** no excessive transparent padding; mark remains legible at small sizes.

### 2. ClickGUI visual system
- Simplify the window surface, shadow, borders, and corner radii.
- Establish a graphite sidebar, neutral module list, and clearly separated settings panel.
- Apply consistent typography and spacing.
- Preserve search, category navigation, scrolling, resizing, dragging, key binding, and all setting controls.

**Exit criteria:** all existing interactions remain present; visual states are local and unambiguous.

### 3. HUD visual system
- Audit HUD, potion, target, and editor renderers.
- Apply the same typography, spacing, graphite surfaces, and restrained blue accent where appropriate.
- Preserve current HUD toggles, positioning, scaling, and data.

**Exit criteria:** HUD elements are visually consistent and existing settings continue to work.

### 4. Verification and polish
- Compile using the repository's supported build environment.
- Check Java 8 bytecode/runtime compatibility and Forge 1.8.9 constraints.
- Review changed-file diff and resource references.
- Test in Minecraft where a runnable game environment is available; distinguish compile success from in-game verification.

**Exit criteria:** build result, automated checks, manual test status, remaining issues, and commit IDs are documented.

## Non-negotiable constraints
- Do not modify `main`.
- Do not create a pull request unless explicitly requested.
- Do not remove modules, settings, or existing interactions as part of a visual refresh.
- Keep Java 8 / Minecraft Forge 1.8.9 compatibility.
- Commit in small, reversible stages.
- Never claim a build or in-game test passed unless it was actually run and its result was observed.

## Initial acceptance checklist
- [ ] Logo is clean at 16px, 24px, and 48px.
- [ ] Only the intended module row receives selected-row styling.
- [ ] Hover styling follows the current pointer only.
- [ ] Enabled state is not confused with selected state.
- [ ] Search, category switching, scroll, resize, drag, keybind, and settings controls still work.
- [ ] HUD visuals share the same design language.
- [ ] Build and compatibility checks are recorded.
