# Privacy Policy for Swyp Launcher

**Last Updated**: December 28, 2026

## Overview

Swyp Launcher ("the App") is committed to protecting your privacy. This privacy policy explains our approach to data collection and usage.

## Our Privacy Commitment

**We do not collect, store, transmit, or share any personal data.**

Swyp Launcher is designed with privacy as a core principle. The app does its work on your device and sends us nothing. The only copy of your settings that can leave your device is the one Android's own backup makes for you (see [Android Backup](#android-backup)).

## Data Collection

### What We DON'T Collect

- ❌ Personal information (name, email, phone number, etc.)
- ❌ Device identifiers (IMEI, Android ID, advertising ID, etc.)
- ❌ Location data
- ❌ Usage analytics or statistics
- ❌ Crash reports
- ❌ App usage patterns
- ❌ Search queries or voice recordings
- ❌ Installed apps list
- ❌ Any other personal or non-personal data

### What Stays on Your Device

The following information is stored locally on your device and never sent to us:

- **App Preferences**: Your settings (grid size, theme, default mode, etc.)
- **Hidden Apps List**: Apps you've chosen to hide from the launcher
- **Magic Words and Gestures**: What you chose for them to open, including links, file names, and the name and number of contacts you picked
- **Usage Statistics**: App launch frequency for smart ordering (accessed via Android's UsageStatsManager API)
- **ML Models**: Downloaded handwriting recognition models (stored in app cache)

This data is deleted from your device when you uninstall the app.

### Android Backup

If backup is turned on in your phone's settings, Android includes Swyp Launcher's settings in it, so that they come back when you reinstall the app or move to a new phone. This covers your preferences, hidden apps list, magic words and gestures. It does not include usage statistics or ML models.

- The backup is made by Android and kept in your own account with your phone's backup provider (usually Google). We have no access to it.
- With Google's backup, it is also encrypted with your screen lock (PIN, pattern or password) if you have one.
- To leave it out, turn off backup, or backup for Swyp Launcher, in your phone's settings. Where no backup service is available, nothing is copied.

## Permissions Explained

The app requests the following permissions for functionality:

### Required Permissions

- **QUERY_ALL_PACKAGES**: To display your installed apps in the launcher
- **PACKAGE_USAGE_STATS**: To provide smart app ordering based on your usage patterns (processed locally)

### Optional Permissions

- **RECORD_AUDIO**: Only used for voice mode if you choose to enable it. Audio is processed on-device by Google ML Kit and never transmitted.

### System Permissions

- **REQUEST_DELETE_PACKAGES**: To allow you to uninstall apps from the launcher
- **BIND_VOICE_INTERACTION**: To function as Android's assistant service

## Third-Party Services

### Google ML Kit

The app uses Google ML Kit for:
- **Digital Ink Recognition** (handwriting mode)
- **Speech Recognition** (voice mode)

ML Kit processes all data **on-device**. Recognition models are downloaded to your device and run locally. No data is sent to Google servers during recognition.

**ML Kit Privacy**: https://developers.google.com/ml-kit/terms

### No Other Third Parties

Apart from the currency rate services listed under [Internet Access](#internet-access), the app does not integrate with:
- Analytics services (Google Analytics, Firebase Analytics, etc.)
- Crash reporting services
- Advertising networks
- Social media platforms
- Any other third-party services

## Internet Access

**The app does not require internet access** for core functionality. The only network activity by the app itself is:

- **One-time ML model download**: When you first use handwriting mode, the recognition model is downloaded from Google's servers.
- **Currency rates**: Currency conversion fetches the latest rates from fxratesapi.com or open.er-api.com. Only the public list of rates is requested; what you type is not sent.

## Data Security

Since no data is collected by us:
- There are no servers to breach
- There are no databases to hack
- There are no accounts to compromise

Your data is protected by Android's security model and your device's lock screen.

## Changes to This Policy

If we ever change our privacy practices, we will update this policy and the "Last Updated" date. However, our core commitment to not collecting data will not change.

## Open Source Transparency

Swyp Launcher is open source. You can review the entire codebase to verify our privacy claims:

https://github.com/jol333/SwypLauncher

## Your Rights

Since we don't collect any data:
- There is no data to access
- There is no data to delete
- There is no data to export
- There is no data to correct

Simply uninstalling the app removes all local data from your device. A copy in your Android backup can be deleted in your backup provider's settings.

## Contact

If you have questions about this privacy policy, please:
- Open an issue on GitHub: https://github.com/jol333/SwypLauncher/issues

## Summary

**Swyp Launcher is a privacy-respecting app that:**
- ✅ Uses the internet only for the handwriting model and currency rates
- ✅ Processes all data on your device
- ✅ Never transmits personal information
- ✅ Never tracks your behavior
- ✅ Never shares data with third parties
- ✅ Is fully open source and transparent

Your privacy is not just protected, it's guaranteed by design.
