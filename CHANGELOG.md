# Changelog

All notable changes to Swyp Launcher will be documented in this file.

## [1.9.1] - 2026-12-31

### Fixed
- The keyboard no longer covers part of a calculation's or conversion's result: the sheet moves up just enough to show it
- Cards side by side in the gesture list now have the same height

---

## [1.9.0] - 2026-12-31

### Added
- Rename categories: tap a category's name to change it in place. Using another category's name merges the two, with Undo
- Swipe down to close the magic word and gesture editor; it asks first if there are unsaved changes
- Telegram contacts now work with unofficial Telegram clients

### Changed
- Much faster search
- "Auto-open app" no longer opens an app when you enter only numbers, so it doesn't interrupt calculations
- Searching only numbers no longer brings up unrelated app shortcuts
- Voice mode keeps listening after each phrase
- "Usage" sorting takes effect once usage access is granted, and goes back to "Name" if it is revoked
- Clearer messages when something a magic word or gesture opens needs a fix

### Fixed
- Swiping back in settings pages could get stuck halfway
- The widget and shortcuts now open straight in the chosen mode, and rotating the screen keeps it
- Hiding an app no longer clears the other results of a magic word or gesture
- Wrong error messages in voice mode
- Decimals in the currency and unit converters in regions that use a decimal comma
- Several settings cards couldn't be used with TalkBack
- Selection circles cut off in the first row in Index mode

---

## [1.8.0] - 2026-12-28

### Added
- Welcome for new users: a short story that shows what Swyp does, then helps set up a way to open it. Can be replayed from "Ways to open"
- Magic words and custom gestures can now also open links, settings screens, contacts (call, message, WhatsApp, Telegram) and files, with no contacts permission
- When something a magic word or gesture opens is no longer available, Swyp says why and offers a fix
- Multi-select: pick several apps to hide, move to a category, or give a magic word or gesture, with Undo for hiding and moving
- "All Apps" header with a quick sort menu
- "Gesture" in an app's long-press menu in handwriting mode
- "Launch directly from app icon" option under Ways to open: tapping the Swyp icon opens the launcher instead of settings (off by default)
- "Don't ask again" on the "Set as default assistant" prompt
- Settings, hidden apps, magic words and gestures are included in Android's own backup, and come back when you reinstall or move to a new phone

### Changed
- Redesigned long-press menu, with frosted glass when background blur is on
- One full-screen editor for magic words and gestures
- "Ways to open" pop-up redesigned as illustrated tiles that show which ways are already set up, now including the widget and the shortcut
- With "Load entire app list on open" off, handwriting and voice modes use the whole space
- "Launch now" in settings is now "Try it now"

### Fixed
- ANRs (app not responding) on low-end phones while the app starts or the widget updates
- Dismissing the keyboard no longer expands the sheet to full screen

---

## [1.7.0] - 2026-11-19

### Added
- Icon pack support: apply any installed third-party icon pack (ADW/Nova format), with pack previews, coverage stats and fallback styling (mask, background, scale) for apps the pack doesn't cover
- Per-app custom icons: long-press an app and choose "Change icon" to pick an icon from any installed pack
- "Newest" sort order that lists recently installed apps first
- Option to include hidden apps and shortcuts in search results, with an unhide action in their context menu
- Redesigned home-screen widget with responsive layouts (compact, button row, search bar, column and bento grid) that follow the system light/dark theme and update when the enabled modes change

### Changed
- Much faster assistant cold start: apps are shown from an on-disk snapshot in the first frame, rendered icons are cached on disk, and app scanning, usage stats, ML Kit setup and icon decoding run off the main thread
- Release builds are now optimized and shrunk with R8 and ship a baseline profile, making the app smaller and quicker to start
- Custom gestures that match no visible app now fall back to a handwriting text search
- Search-related toggles are grouped under a new "Search results" section in settings
- Polished icon picker, context menus (now kept within screen bounds and scrollable) and handwriting layout
- Upgraded build tools, Kotlin, Compose, Material 3 and AndroidX libraries

### Fixed
- ANR (app not responding) on low-end phones while drawing the mode buttons for the first time

---

## [1.6.0] - 2026-07-06

### Added
- App shortcut search: find and run app shortcuts directly from search results, with icons and a context menu
- App shortcuts can be added to shortcut groups, hidden, and assigned to custom gestures
- Time zone conversion (e.g. "Chile time now", "14:58 in Japan")
- Option to load all apps when the assistant opens
- Swipe between adjacent letters in Index mode when it is the only enabled mode
- Shimmer loading grid in Index mode

### Fixed
- Memory leaks and ANRs; debug logs are stripped from release builds

---

## [1.5.0] - 2026-06-03

### Added
- Custom gestures: draw your own shapes in handwriting mode to show chosen apps
- Currency conversion at live rates, including popular cryptocurrencies
- Unit conversion across 18 categories, with settings to choose which conversion categories are enabled
- Background blur for the assistant and settings screens

### Changed
- The assistant bottom sheet now respects navigation-bar and keyboard insets
- Faster app-change observation and voice interaction service startup

---

## [1.4.1] - 2026-02-24

### Added
- Implemented copy and share options for empty search, with localization updates
- Added responsive widget layouts and improved dialog scrollability

### Changed
- Standardized secondary text color and adjusted default app icon corner radius
- Reorganized settings cards layout and refined spatial animations

---

## [1.4.0] - 2026-02-12

### Added
- Added home screen widget and quick settings tile support

---

## [1.3.0] - 2026-02-09

### Added
- Added multi-language support (Portuguese, Spanish, Chinese, Hindi, German, Malayalam)
- Implemented per-app language selection with a dedicated settings UI

### Changed
- Implemented app caching layer and optimized app list retrieval, including cache invalidation on language change
- Upgraded Gradle, AGP, Kotlin, and KSP versions

---

## [1.2.0] - 2026-01-08

### Added
- Added dynamic jelly wobble effect and morph effect for pop-ups in settings screen
- Added baseline profile generation module to optimize build performance

### Changed
- Refactored blur effect handling and improved dynamic layout sizing

---

## [1.1.0] - 2025-12-30

### Changed
- Removed restrictions on landscape mode for digital assistant bottom sheet
- Digital assistant bottom sheet UI is now optimized for landscape mode
- Changed the color of dynamic shortcut icons to make it visible on both dark and light color context menu

---

## [1.0.0] - 2025-12-24

### Initial Release

#### Added
- **Four Interaction Modes**
  - Handwriting Mode with ML Kit Digital Ink Recognition
  - Index Mode with alphabetical grid navigation
  - Keyboard Mode with real-time text search and calculator support
  - Voice Mode with speech recognition
- **Smart Features**
  - Usage-based app ranking (frequency and recency)
  - App shortcuts via long-press
  - Hidden apps configuration
  - Customizable grid size and layout
- **System Integration**
  - Android assistant service integration
  - Launch via gesture (swipe from corner) or power button
  - System-wide app launcher functionality
- **Privacy & Performance**
  - 100% offline operation
  - On-device ML processing
  - No data collection or tracking
  - Optimized with ProGuard/R8
- **Customization**
  - Material 3 theming with Expressive design
  - Adjustable icon shapes and sizes
  - Blur effects configuration
  - Default mode selection

#### Technical Details
- Minimum SDK: Android 14 (API 34)
- Target SDK: Android 14+ (API 36)
- Architecture: Clean Architecture with MVVM
- Dependency Injection: Hilt
- UI Framework: Jetpack Compose
- ML Processing: Google ML Kit

#### Known Issues
- Shortcut Editor may require double-tap after swipe-down dismissal
- Full-screen flick scroll may initially scroll in opposite direction

---

## Future Releases

### Planned Features
- Additional ML model languages
- Tablet-optimized layouts

### Under Consideration
- App usage statistics dashboard
- Accessibility improvements

---

For detailed technical changes, see the [commit history](https://github.com/jol333/swyplauncher/commits/main).
