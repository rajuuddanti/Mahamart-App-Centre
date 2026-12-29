# Mahamart App Centre

Android APK catalogue and user-initiated installer for Mahamart POS devices (Android 7+).

## Publish apps
1. Create a GitHub Release in this repository.
2. Attach every APK you want to remain available to the **latest release**, using the exact asset filename in `catalogue/apps.json` (sample: `billing.apk`).
3. Edit `catalogue/apps.json` with each app's name, version, release asset URL, filename and SHA-256 checksum.
4. Commit the catalogue change. The Android app reads the raw JSON from the default branch when opened or when Refresh is tapped.

The sample catalogue contains one placeholder app. Add more objects to its `apps` array for more apps. The `releases/latest/download/<asset>` URL resolves assets from the repository's latest published release. Therefore, if apps are released independently, either attach all currently supported APKs to each latest release, or use a version-specific URL (`releases/download/<tag>/<asset>`) and update that app's URL in the catalogue.

Do not commit APK binaries into Git history.

## Build
Open this repository in Android Studio with JDK 17 and Android SDK Platform 35 installed. Allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The output is under `app/build/outputs/apk/debug/`.

Minimum Android: 7.0 (API 24). The installer is user-initiated; Android 8+ may require enabling “Install unknown apps” for Mahamart App Centre and confirming each package installation. Silent installation is not provided.

## Important
- APKs must be signed. Updates must use the same package name and signing certificate, with a higher version code.
- Set a correct SHA-256 value in the catalogue to enable integrity verification. An empty value skips checksum verification.
- Public repository/release assets are downloadable by anyone.
- Test on actual POS models before wide deployment.
- This is an initial starter implementation; no APK has been compiled or device-tested yet.
