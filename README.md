# Pause — Milestone 2

Kotlin + Jetpack Compose Android app. This version adds:
- Custom reminder schedules: add multiple times and select weekdays.
- Personal reminder messages (one per line).
- Built-in motivational messages, mixed with personal messages when enabled.
- Local preferences; reminder text and schedules stay on device.
- GitHub Actions debug APK build.

## Build
Push all project files to the `main` branch. GitHub Actions runs `.github/workflows/build-apk.yml`.
Download the `Pause-milestone-2-apk` artifact from a successful run, extract it, and install `app-debug.apk`.

## Scheduling note
Reminders use WorkManager one-time work with a calculated delay. Android may defer background work due to battery optimisation; this is not an exact-alarm guarantee. If you change schedules, the next reminder is recalculated. Reboot-rescheduling and exact alarm support are not included in this milestone.

## Privacy and limitations
Personal promise, schedules, and message text are stored in local SharedPreferences. No screen capture, image detection, account, or network upload is implemented. This is not yet the visual trigger detection engine.
