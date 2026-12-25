# Swyp Launcher

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" alt="Swyp Launcher Icon" width="120"/>
</p>

An Android digital assistant that can be used as an app launcher!
Swyp Launcher is a modern Android assistant application that serves as a launcher to launch apps quickly. The app provides four distinct interaction modes (handwriting, index, keyboard, and voice) optimized for single-handed operation. All UI elements are positioned in the bottom half of the screen for easy thumb access. It's completely free and all four modes run locally without any internet connection.



<table border="0">
  <tr border="0">
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="360" alt="Screenshot 1"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="360" alt="Screenshot 2"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="360" alt="Screenshot 3"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="360" alt="Screenshot 4"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="360" alt="Screenshot 5"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="360" alt="Screenshot 6"/></a></td>
    <td border="0"><a href="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" target="_blank"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" width="360" alt="Screenshot 7"/></a></td>
  </tr>
</table>

## Features

### Four Interaction Modes

- **Handwriting Mode**: Draw letters or gestures to find apps using on-device ML Kit recognition
- **Index Mode**: Browse apps alphabetically with letter-based grid navigation
- **Keyboard Mode**: Traditional text search with real-time filtering and calculator support
- **Voice Mode**: Hands-free app launching with speech recognition

### Smart Features

- **Usage-Based Ranking**: Apps automatically ordered by frequency and recency
- **Magic Words**: Type a word of your own to jump to apps, app shortcuts, links, settings screens, contacts (call, message, WhatsApp, Telegram) or files. No contacts permission needed
- **Hidden Apps**: Hide certain apps from appearing in the main app list, and optionally still find them through search
- **Icon Packs**: Apply any installed third-party icon pack, or pick a custom icon for individual apps from their long-press menu
- **Customizable UI**: Adjust grid size, icon shapes, background blur and sort order (name, usage, category, or newest installed)
- **Home-Screen Widget**: Resizable widget whose layout adapts to its size (mode buttons, search bar, or a bento grid of modes) and follows your system theme
- **System Integration**: Works as Android's default assistant (swipe from corner or long-press power button)
- **Currency Conversion**: Convert from any currency to any at live rate. Popular crypto currencies are also supported
- **Time Zone Conversion**: See the time of any country instantly (Search 'Chile time now', '14:58 in Japan' etc.)
- **Unit Conversion**: Supports 18 types of unit conversion (length, area, speed...)
- **Custom Gestures**: Draw a shape of your own to open the same things
- **App Shortcut Search**: Search within app shortcuts and run actions directly

### Privacy First

- **100% Offline**: All processing happens on-device
- **No Tracking**: Zero data collection or analytics
- **No Network**: No internet permissions required for core functionality
- **Open Source**: Fully transparent codebase

## Requirements

- Android 14 (API 34) or higher
- Approximately 120MB storage space
- Optional: Microphone permission for voice mode

## Installation

### From GitHub Releases

1. Download the latest APK from [Releases](https://github.com/jol333/swyplauncher/releases)
2. Enable "Install from Unknown Sources" in your device settings
3. Install the APK
4. Follow the setup wizard

### From Source

1. Clone the repository:
```bash
git clone https://github.com/jol333/swyplauncher.git
cd swyplauncher
```

2. Build and install:
```bash
./gradlew assembleDebug installDebug
```

3. Launch the app and follow the setup wizard to:
   - Set Swyp Launcher as your default digital assistant
   - Grant usage stats permission for smart app ordering
   - Configure your preferences

## Usage

### Launching the Assistant

- **Gesture**: Swipe diagonally from the bottom corners of your screen
- **Power Button**: Long-press the power button
- **App Icon**: Long-press the app icon and select an interaction mode directly
- **Mode Shortcut**: Add a shortcut to your homescreen & launch from there
- **Home-Screen Widget**: Add the Swyp Launcher widget and tap the search bar or a mode button
- **Quick Settings Tile**: Add a quick setting tile to your control center & launch from there

### Switching Modes

Tap the mode icons or swipe horizontally to switch between handwriting, index, keyboard, and voice modes. Your last-used mode is remembered next time when you open the assistant.

## Project Structure

```
app/src/main/java/com/joyal/swyplauncher/
├── data/              # Repository implementations and data sources
├── di/                # Hilt dependency injection modules
├── domain/            # Business logic, use cases, and models
├── service/           # VoiceInteractionService implementations and Quick Settings tile
├── ui/                # Compose screens, ViewModels, settings, and components
├── util/              # Converters, gestures, icon cache, icon-pack parser, and other utilities
└── widget/            # Glance home-screen widget
```

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines.

### Quick Start for Contributors

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/your-feature`
3. Test thoroughly on Android 14+
4. Submit a pull request

## Adding a New Language

1. Add enum entry in `domain/model/AppLanguage.kt` with language code and display names
   - Use base language codes (e.g., `zh`, `pt`) to match all regional variants
2. Add language code to `supportedLanguageCodes` in `util/LocaleManager.kt` and `localeFilters` in `app/build.gradle.kts` (in `androidResources` block)
3. Create `res/values-{code}/strings.xml` with translated strings. Use `values-zh` for `zh`, `values-pt` for `pt`, etc.
4. Add `<locale android:name="{code}"/>` to `res/xml/locales_config.xml`

## License

This project is licensed under the Apache License, Version 2.0 - see the [LICENSE](LICENSE.md) file for details.

## Privacy Policy

See [PRIVACY_POLICY](PRIVACY_POLICY.md) for our complete privacy policy.

**TL;DR**: We don't collect, store, or transmit any user data. Everything runs offline on your device.

## Support

For issues, questions, or feature requests, please open an issue on GitHub.

## Documentation

- **[CONTRIBUTING.md](CONTRIBUTING.md)** - Contribution guidelines
- **[CHANGELOG.md](CHANGELOG.md)** - Version history
- **[PRIVACY_POLICY.md](PRIVACY_POLICY.md)** - Privacy policy
- **[LICENSE](LICENSE.md)** - Apache License, Version 2.0
