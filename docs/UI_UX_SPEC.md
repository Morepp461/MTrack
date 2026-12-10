# MTrack UI/UX Specification

## 1. Preservation rule

MTrack is a rebrand and technical rebuild, not a product redesign. Preserve the approved Smart GPS Tracker information architecture, interaction flow, screen purpose, data hierarchy, and visual behavior. Do not infer exact layouts from generic fitness-app references. Before pixel-level implementation, capture and inventory the original app screens or supplied design references and record each component, state, and interaction.

## 2. Visual direction

- Dark Minimalist + Light Minimalist + Sporty Black-Red + selective Liquid Glass.
- Base: black, charcoal, and gray.
- Primary accent: red.
- Text: high-contrast white/dark neutral depending on theme.
- Glass effect is selective and must not reduce readability.
- Follow the original Smart GPS Tracker static Liquid Glass primitives: layered translucent gradients, soft card/navigation elevation, specular top reflection, and fine highlight edge. Avoid real-time backdrop blur in the GPS tracking UI to protect performance and readability.
- No excessive neon, decorative animation, or visual effect that competes with tracking data.
- Prioritize legibility, glanceable metrics, and reachable controls during a journey.

## 3. Global navigation

Bottom/primary navigation:
1. Home
2. History
3. Statistics
4. Settings

Language: Bahasa Indonesia and English.  
Theme: Light, Dark, System Default.

## 4. Screen inventory

### Home / Live dashboard
- Idle state: start journey entry point and mode selection.
- Active state: elapsed duration, distance, current/average/maximum speed, moving/stopped time, GPS state, active mode, live map, pause/resume/stop.
- Stop action requires confirmation.
- GPS unavailable/weak/acquiring states must be visible.
- No fake speed or fabricated location.

### Journey mode selection
- Walking, Running, Bicycle, Motorcycle, Car, Bus, Train, Other/Custom.
- A user must select a mode before starting.
- Mode can be changed during a journey without ending it.

### Live map
- Current position, path, start marker, latest marker, and finish marker.
- Camera fits route appropriately.
- Map-loading failure must not stop GPS collection.

### History list
- Completed journey list, newest first.
- Journey title, date, mode summary, distance, duration.
- Empty, loading, and error states.

### Journey detail
- Route map, key metrics, full statistics, segments/modes, notes, timestamps.
- Rename, edit notes, delete, compare, export/share actions.

### Journey comparison
- Compare distance, total duration, moving time, average speed, maximum speed, modes, and dates.

### Statistics
- Speed graph, elevation graph, journey aggregates.
- Unavailable values explicitly shown as unavailable.

### Settings
- Language, theme, GPS profile, Auto Pause/Resume, configurable notification refresh interval (1, 5, 10, 30, or 60 minutes), TTS enable/language/voice/test/spoken fields/pause announcement, battery guidance, and privacy/data deletion. Distance and speed remain metric (km and km/h).

### Recovery
- Interrupted session summary and explicit Recover, Finish, Discard actions.
- Explain why a session may have been interrupted.

### Export/share flows
- GPX, CSV, PDF, Share Image; use Android SAF and Sharesheet.

## 5. Component states

Every screen must define:
- Initial/empty state.
- Loading state.
- Normal state.
- Permission-denied state where relevant.
- GPS/network/provider error state where relevant.
- Partial/unavailable-data state.
- Recovery state where relevant.

## 6. Interaction rules

- Tracking controls remain clear and unambiguous.
- Stop always confirms.
- Mode changes are recorded as journey segments.
- Manual pause and auto pause are visually distinguishable.
- TTS toggle does not disable visual notifications.
- Map failure does not interrupt tracking.
- All destructive actions confirm and explain consequences.
- No control may be decorative or non-functional.
- UI must render from actual engine/database state, never sample or placeholder journey metrics.

## 7. Accessibility and device constraints

Use accessible labels, adequate touch targets, readable contrast, scalable text, and layouts that work on common Android phone sizes. Avoid requiring a desktop workflow for development or app use. Verify screens on physical Android devices and different font/display sizes.

## 8. Visual audit deliverable

Before implementing full Compose screens, create a screen-by-screen comparison checklist against the legacy app/reference screenshots. Record differences and obtain approval for any unavoidable platform-driven change.


## 9. Verified legacy implementation source

The authoritative implementation reference is the untouched original repository: [Morepp461/Smart-GPS-Tracker-](https://github.com/Morepp461/Smart-GPS-Tracker-), not generic GPS-app patterns and not the first MTrack Compose draft.

Reference files inspected:
- `app/src/main/java/com/example/ui/screens/HomeTrackingScreen.kt` — complete idle and active Home screen flow.
- `app/src/main/java/com/example/ui/components/GlassComponents.kt` on `fix/smart-gps-final-ci` — exact `LiquidGlassCard` and `LiquidGlassNavigationBar` gradients, shadows, reflection, and highlight treatment; eight-mode selector, mode icons, GPS badge, and metric tiles.
- `app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt`, and `Type.kt` — original palette, shapes, and typography.
- `app/src/main/java/com/example/ui/screens/HistoryScreen.kt`, `JourneyDetailScreen.kt`, `JourneyComparisonScreen.kt`, `StatisticsScreen.kt`, and `SettingsScreen.kt` — remaining screen references.

### Home idle state parity checklist
- [x] Brand header and ready-to-record subtitle.
- [x] Accent-bordered glass configuration card.
- [x] Eight transport modes in a 4×2 icon grid; selected mode uses the red accent.
- [x] Optional custom-mode input appears only for Other / Custom.
- [x] Optional journey title field.
- [x] Multi-mode hint remains visible.
- [x] Legacy liquid-glass gradient and translucent border treatment is restored on the idle configuration card, active telemetry hero, metric tiles, and live route card.
- [x] The same legacy glass treatment now covers the bottom navigation, journey-history cards, and settings panel; dashboard and settings text colors follow the selected Light/Dark theme.
- [x] Home idle and active layouts now follow the original screen hierarchy: transport selector and optional title before start; active mode/GPS badges, duration-distance hero with mode switch, 2-column telemetry rows, route map, and pause/resume/stop controls. Removed the extra active-dashboard average-total tile.
- [x] History restores the original compare-mode flow: comparison is explicitly entered, checkboxes appear only while selecting two journeys, and cancel/compare actions live in the header. The comparison result opens as a full-screen glass page with a top app bar and side-by-side metric values.
- [x] Statistics restores the original aggregate layout: paired metric tiles, calories estimate, speed chart, and transport-mode distance breakdown.
- [x] Settings are separated into legacy-style glass panels for Appearance & Language, GPS & Auto Pause, Notification Frequency, Voice Announcements, and Privacy & Device.
- [x] Restore the original notification interval choices (1, 5, 10, 30, and 60 minutes) and schedule refreshes by journey-duration buckets; TTS remains on its independent one-minute cadence.
- [x] Remove the added Imperial unit selector from Settings; the rebuild's user-facing units remain metric to match the original app and PRD.
- [x] Journey detail is a full-screen page with the original glass metric grid, metadata, speed/elevation charts, transport segments, notes, and export/share actions.
- [x] Route map restores the original online OSM / offline vector fallback, route-break rendering, offline notice, attribution, and recenter control.
- [x] Full-width red Start Journey action.

### Active Home state parity checklist
- [x] Brand/status header and GPS state.
- [x] Current transport mode can be changed without ending the journey.
- [x] Large elapsed-time hero and distance/speed telemetry.
- [x] Moving, stopped, and paused time remain separate.
- [x] Live route map and OSM attribution remain present.
- [x] Pause/Resume and confirmed Stop remain available.

### Remaining visual parity work
- [ ] Compare all MTrack History, Journey Detail, Comparison, Statistics, and Settings screens against their exact legacy implementations.
- [x] Port original typography assets; physical-device font scaling/fallback screenshot verification remains pending.
- [ ] Capture screenshots on matching viewport sizes and resolve spacing, colors, shapes, and icon differences.
- [ ] Verify dark, light, and system themes; Indonesian and English layouts.
- [ ] Run interaction tests for every visible action after visual porting.

A completed checklist item means the source implementation was ported, not that physical-device screenshot QA has passed. The shared MTrack `GlassPanel` and bottom navigation now use the original static glass primitives; physical-device screenshot, theme, font-scale, and interaction verification remain outstanding. Do not close the remaining work without screenshot and interaction evidence.

## 10. Initial-release scope guard

- Keep the initial rebuild limited to features present in the original Smart GPS Tracker source and the supplied PRD.
- GPX import, Mountain Mode, and wearable/smartwatch integrations are not part of the initial-release acceptance scope unless explicitly approved later.
