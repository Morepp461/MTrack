# MTrack UI/UX Specification

## 1. Preservation rule

MTrack is a rebrand and technical rebuild, not a product redesign. Preserve the approved Smart GPS Tracker information architecture, interaction flow, screen purpose, data hierarchy, and visual behavior. Do not infer exact layouts from generic fitness-app references. Before pixel-level implementation, capture and inventory the original app screens or supplied design references and record each component, state, and interaction.

## 2. Visual direction

- Dark Minimalist + Light Minimalist + Sporty Black-Red + selective Liquid Glass.
- Base: black, charcoal, and gray.
- Primary accent: red.
- Text: high-contrast white/dark neutral depending on theme.
- Glass effect is selective and must not reduce readability.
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
- Language, theme, units, GPS profile, TTS enable/language/voice/test/spoken fields/pause announcement, auto pause/resume, notification preferences, widget preferences, privacy/data deletion.

### Recovery
- Interrupted session summary and explicit Recover, Finish, Discard actions.
- Explain why a session may have been interrupted.

### Export/share flows
- GPX, CSV, PDF, Share Image; use Android SAF and Sharesheet.
- GPX import includes file selection, validation, route preview, and explicit import confirmation.

### Mountain Mode
- Separate approved extension surface. Show only available, sourced environmental/trip information. Display unavailable states clearly; never manufacture temperature or conditions.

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
