# CLAUDE.md: Breezy Dial (working name)

## Goal
An Android home-screen widget showing a radial weather clock, fed only by Breezy Weather.
The layout idea comes from Elecont's "Barometer and Weather Clock". Use original drawing and icons; copy none of its assets.

## Targets
- Samsung Galaxy S23 Ultra and Galaxy Tab S12 Ultra, not rooted. No root, nothing that trips Knox.
- Build host: Arch Linux. Sideloaded APK, no Play Store.

## Widget layout (v1)
- 4x4 cells minimum, resizable, square dial.
- Outer ring: next 12 hours, one slot per clock-hour position, each with icon and temperature.
- Centre: current temperature, condition, date.
- Pressure sparkline in the centre (hourly pressure, next 24 h).
- Location name above the dial; "updated HH:mm" below.
- Analog hands. No second hand.
- Night slots visually distinct from day slots.
- Tap opens Breezy Weather.

## Stack
- Kotlin, single module, Gradle Kotlin DSL.
- `AppWidgetProvider` + `RemoteViews` (not Glance).
- Dial rendered with `Canvas` to a bitmap in an `ImageView`.
- `AnalogClock` layered on top for the hands, so no per-minute redraw.
- `WorkManager` only as a fallback refresh.

## Data: Breezy content provider
- Available since Breezy Weather 6.1.0. The user must enable data sharing in Breezy and grant the permission.
- Permission: `org.breezyweather.READ_PROVIDER` (debug builds: `org.breezyweather.debug.READ_PROVIDER`). Request it at runtime from a setup activity.
- Authority: `org.breezyweather.provider.weather` (verify in source).
- Locations URI returns locations without weather. Weather URI takes `selection=id=LOCATION_ID`.
- Request only what is drawn: `withDaily=false`, `withMinutely=false`, `withAlerts=false`, `withNormals=false`. Keep daily if sunrise/sunset is needed for night slots.
- Reference: https://github.com/breezy-weather/breezy-weather-data-sharing-lib (LGPL-3.0).
  Its README says it is not ready to be used and may break.

### Before writing data code
Clone the library and read the contract classes. Take URIs, column names, JSON models, version check, the `<queries>` entry and the update notification mechanism from the source. Do not guess them.
Isolate all of it in `data/breezy/` so a contract change touches one package.

## Constraints
- No `INTERNET` or location permission.
- No proprietary dependencies, analytics or Google Play services.
- Handle: Breezy missing, permission denied, sharing disabled, incompatible contract version, stale data, fewer than 12 hourly entries.
- Keep the bitmap within RemoteViews memory limits: size it from the widget options.

## Structure
- `data/breezy/`: provider access and mapping
- `model/`: app-owned weather model
- `render/`: pure drawing code, previewable without a widget
- `widget/`: provider, updates, layouts
- `ui/`: setup activity (permission, location choice)

## Milestones
1. Setup activity: request permission, list Breezy locations, log one weather payload.
2. Renderer with fake data, shown in the activity.
3. Static widget with real data.
4. Clock hands, update triggers, error states.
5. Resize handling on phone and tablet.

## Working rules
- One milestone at a time; build and test on a device with `adb install` before moving on.
- Explain Android-specific choices briefly.
- Ask before adding any dependency or permission.
