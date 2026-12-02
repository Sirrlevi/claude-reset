# Claude AutoPilot

A native Android companion for scheduling and managing Claude session-resume prompts.

## Current status

This repository was empty when inspected. The initial commit establishes the Android/Compose project foundation only. It does **not** yet perform Claude UI automation or automatically send messages.

## Planned capabilities

- Detect Claude session-limit and reset-time information from user-visible UI.
- Distinguish session limits from weekly limits and unrelated errors.
- Persist prompts, schedules, and execution state locally.
- Schedule reset checks and recover after reboot.
- Automate the Claude Android UI through an explicitly enabled AccessibilityService, subject to Android foreground/background and lock-screen restrictions.
- Verify the target conversation and submission before reporting success.

## Important limitations

Android does not let an ordinary app reliably bypass a secure lock screen or guarantee launching and controlling another app from the background. If the device is locked and Android blocks interaction, the automation must wait until the device is unlocked. The app must never claim a prompt was sent unless it can verify the submission.

The app will not collect Claude passwords, session cookies, authentication tokens, or use private/undocumented account APIs.

## Build

The GitHub Actions workflow builds the debug APK using Java 17 and Android SDK tooling. Open the project in Android Studio for local development.
