# Mahamart App Centre

Android APK catalogue and user-initiated installer for Mahamart POS devices (Android 7+).

## Publish an app
1. Create a GitHub Release in this repository.
2. Attach the APK using the exact asset filename in `catalogue/apps.json` (for the sample: `billing.apk`).
3. Edit `catalogue/apps.json` with the app name, version, release download URL and SHA-256 checksum.
4. Commit the catalogue change. The Android app reads the raw file from the default branch when opened or when Refresh is tapped.

Use a distinct release tag per publishing event. Do not commit APK binaries into Git history.

## Build
Open this repository in Android Studio (JDK 17, Android Gradle Plugin 8.7.3), allow Gradle sync, then Build > Build APK(s).

Minimum Android: 7.0 (API 24). The installer is user-initiated; Android may require enabling “Install unknown apps” for Mahamart App Centre and confirming the package installation. Silent installation is not provided.

## Important
- APKs must be signed and updates must use the same package name and signing certificate, with a higher version code.
- Public repository/release assets are downloadable by anyone.
- Test on actual POS models before wide deployment.
