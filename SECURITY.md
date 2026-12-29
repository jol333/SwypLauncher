# Security Policy

Swyp Launcher runs as your phone's assistant and handles things like your app list, magic words and hidden apps, so security reports are taken seriously. Thank you for helping to keep its users safe.

## Supported Versions

Only the latest release gets security fixes. They ship as a new version and are not backported.

| Version | Supported |
| --- | --- |
| [Latest release](https://github.com/jol333/SwypLauncher/releases/latest) | Yes |
| Older releases | No, please update |

## Reporting a Vulnerability

**Please don't report security vulnerabilities in public issues, discussions or pull requests.**

Report them privately on GitHub instead:

### [Report a vulnerability](https://github.com/jol333/SwypLauncher/security/advisories/new)

Only you and the maintainer can see the report. You need a GitHub account to send one.

Please include as much of this as you can:

- What the problem is, and what an attacker could do with it
- Steps to reproduce it, or a proof of concept
- The app version, and whether it came from Google Play, GitHub or your own build
- Your phone model and Android version
- What an attacker needs first, such as another installed app, a permission or the unlocked phone
- Relevant logs or screenshots, with personal information removed

A partial report is better than none. For bugs that aren't security problems, please [open an issue](https://github.com/jol333/SwypLauncher/issues/new/choose).

## What to Expect

Swyp Launcher is maintained by one person in their free time. These are goals, not guarantees:

| Step | Goal |
| --- | --- |
| Confirm that the report was received | Within 7 days |
| First assessment: accepted, declined or more details needed | Within 14 days |
| Progress updates on accepted reports | At least every 30 days |
| Fix released | Within 90 days, sooner for serious problems |

If a report is declined, you'll be told why. If you hear nothing for 14 days, please add a comment to your report as a reminder.

## Coordinated Disclosure

Please keep the details private until a fix is released, or until 90 days after your report, whichever comes first. If a fix needs more time, or the problem is already being exploited, we'll agree on a date together.

When a fix is out, confirmed vulnerabilities are published as a [security advisory](https://github.com/jol333/SwypLauncher/security/advisories), with a CVE where appropriate. You'll be credited unless you prefer to stay anonymous.

There is no bug bounty program, so reports are not paid.

## Scope

This policy covers the code in this repository and the official releases on Google Play and GitHub.

**In scope**, for example:

- Another app misusing Swyp Launcher's activities, services, widget or intents to do something it isn't allowed to do itself
- Leaks of data the app holds, such as hidden apps, magic words, gestures, contacts, links or access to files you picked
- Getting past the fingerprint, face or screen lock check that protects the hidden apps screen
- Using Swyp Launcher to get past the phone's lock screen
- Harm caused by a malicious icon pack, a tampered currency rate response or restored settings, beyond a simple crash
- Network requests or data collection that the [privacy policy](PRIVACY_POLICY.md) doesn't mention

**Out of scope:**

- Hidden apps being visible outside Swyp Launcher, for example in Android's settings or another launcher, or in its search when "Include hidden apps" is turned on. Hiding an app doesn't lock it
- Attacks that need a rooted or already compromised phone, or a modified build of the app
- Problems in Android, a phone maker's software, Google Play services or other apps. Please report those to their developers
- Known vulnerabilities in a dependency, unless you can show that they affect Swyp Launcher
- Scanner output without a working scenario, and missing hardening with no practical impact
- Social engineering, spam, denial-of-service attacks, and attacks on the currency rate services or other third parties

Not sure whether something counts? Report it privately anyway.

## Safe Harbor

Research done in good faith and in line with this policy is welcome. The maintainer considers it authorized and won't take or support legal action against you for it. Please:

- Test only on devices and accounts that you own or have permission to use
- Avoid accessing, changing or deleting other people's data, and stop and report if you come across any
- Go no further than needed to show that the problem exists

This can't authorize testing of third-party services or systems, which have their own rules.

## Staying Safe as a User

- Install Swyp Launcher only from Google Play or this repository's [releases page](https://github.com/jol333/SwypLauncher/releases), and keep it up to date
- Compare an APK downloaded from GitHub with the SHA-256 checksum shown next to it on the releases page
- Install icon packs only from developers you trust
