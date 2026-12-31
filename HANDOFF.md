# Mahamart App Centre — Project Handoff

**Last updated:** 31 December 2026  
**Purpose:** Carry this file into a new ChatGPT conversation to continue the project without repeating decisions or setup.

## 1. Project goal

Build **Mahamart App Centre**, a private Android APK distribution centre for 50+ company POS devices. Today, developers send APKs and the user distributes them through WhatsApp; operators download via WhatsApp Web and install manually, taking roughly 30 minutes per POS.

### Requirements
- Support multiple apps, not only billing.
- POS devices run mixed Android versions, including Android 7, 10, 11 and 13.
- APKs can be large. The tested APK is about 124.4 MB; earlier planning allowed up to around 180 MB.
- User publishes APKs manually.
- Show currently available APKs; no operational version-history feature is needed.
- Display the exact APK filename. Version information is already in the filename.
- One app per Google Drive folder, with exactly one APK in each app folder.
- Adding a new app folder with one APK should automatically add it to the catalogue.
- No separate version-name field.
- Do not use “update” or “upgrade” in the UI. The operator is simply downloading an APK; it could be a higher or lower version.
- Avoid login/device registration/tracking/database/background polling if possible. Current implementation uses a shared initial code and temporary session token.
- This is a company project, not a personal project.

### Company ownership and billing
All accounts, storage, credentials, and billing must remain company-owned. The user does not want personal payment details used or personal charges continuing if they leave.
- Keep Google Cloud and Cloudflare accounts under company ownership.
- Use company billing, never an employee's personal card.
- Ensure at least two company admins have access to project and billing.
- Do not ask the user to use a personal payment method.

## 2. Architecture decisions

Chosen architecture:
1. **Google Drive** — private APK storage.
2. **Google Cloud service account + Drive API** — backend access to list/download APKs.
3. **Cloudflare Worker** — secure API/proxy between Android app and Google Drive.
4. **Cloudflare Pages/static frontend** — landing page (currently only a setup placeholder).
5. **Android app** — logs in, retrieves catalogue, displays apps and exact filenames, downloads APKs.

Important decisions:
- **Do not use GitHub Releases for APK hosting.** User rejected this due to company APK exposure concerns.
- GitHub may be used for Android source code, but not APK distribution.
- Cloudflare R2 was rejected because it asked for payment credentials. User chose Google Drive. Do not reintroduce R2 unless user asks.
- Cloudflare Pages is public by default and is only for frontend. **Never upload APKs or private catalogue data to Pages.**
- APKs stay in Google Drive; Worker mediates access.
- Do not use public Google Drive sharing links.

Production caveat: One successful ~124 MB download proves the basic path, not that concurrency, quota, throughput, or limits are sufficient for 50+ devices. Test realistic concurrent downloads and monitor Google Drive API quota and Cloudflare Worker limits before rollout.

## 3. Google Cloud and Drive setup

### Company Workspace
- Domain: `mahamartco.in`
- `admin@mahamartco.in` is Workspace Admin/Super Admin and Google Cloud Organization Administrator.
- `itteam@mahamartco.in` created/owns the Google Cloud project and has project Owner (Legacy) access.

### Project
- Name: `Mahamart App Distribution`
- Project ID: `mahamart-app-distribution`
- Created under company organization `mahamartco.in`.
- Google Drive API enabled.

### Service account
- Email: `mahamart-apk-access@mahamart-app-distribution.iam.gserviceaccount.com`
- JSON key generated successfully.
- JSON key is highly sensitive: never paste into chat, put in Android APK, commit to GitHub, or upload to public Pages.
- Store only as Cloudflare Worker secret.
- If exposed, revoke under Google Cloud IAM → Service Accounts → Keys and generate a replacement.

### Drive folder access and structure
- Service account was granted access to the Drive folder containing app folders.
- Viewer permission initially caused `403 cannotDownloadFile`; granting Editor access resolved the earlier download issue.
- APKs were moved from a Shared Drive to My Drive during troubleshooting.
- Current `APPS_FOLDER_ID` in Worker: `1qnshqKbt2PsVCo2b02UF2NMFOWS7s3aN`
- Another folder ID appeared earlier: `1zXVr3mpioT4RYUodp6hGcUoCWFRwqCAj`. Do not assume this second ID is currently configured.
- Structure: Apps parent folder → one subfolder per app → exactly one APK in each subfolder.
- Current confirmed app: `PranaLite`.
- Planned folders include `Denomination`, `GRN Calculator`, `AnyDesk`, and future apps. Latest catalogue only confirmed PranaLite.

### Organization policy change — security follow-up
To create the service account JSON key, organization policy `iam.managed.disableServiceAccountKeyCreation` was changed from enforced to inactive at the **organization level** for `mahamartco.in`.
This may have weakened security for the whole organization. Strongly recommend restoring the organization-level restriction to enforced and, if needed, using a narrowly scoped project-level exception for only `Mahamart App Distribution` if supported. Do not leave the broad organization-level exception in place without IT/security approval.

### IAM notes
- `admin@mahamartco.in` initially could not see the project.
- It was granted `roles/serviceusage.serviceUsageViewer` on the project after an API page reported missing `serviceusage.services.list`.
- `itteam@mahamartco.in` has project Owner (Legacy) access.
- Keep at least two company admins able to access the project.

## 4. Cloudflare setup

### Pages
- Starter static site deployed successfully.
- Observed project/hostname: `empty-pond-d86d.itteam-39a.workers.dev`
- Displays “Mahamart App Centre” and “Setup in progress”.
- It was deployed through a static-assets Worker flow.
- This is not the APK API. Do not put APKs or secrets here.

### API Worker
- Name: `mahamart-app-api`
- Base URL: `https://mahamart-app-api.itteam-39a.workers.dev`
- `/health` was tested successfully.
- Latest Worker code was deployed and showed Active Latest.

### Worker secrets/variables

| Name | Type | Purpose |
|---|---|---|
| `GOOGLE_SERVICE_ACCOUNT_JSON` | Secret | Full service account JSON for Drive API access |
| `APP_ACCESS_CODE` | Secret | Shared operator initial login code; currently four characters |
| `SESSION_SIGNING_SECRET` | Secret | Long random secret used to sign/verify session tokens |
| `APPS_FOLDER_ID` | Plain variable | Apps parent folder ID `1qnshqKbt2PsVCo2b02UF2NMFOWS7s3aN` |

Legacy:
- `APP_ACCESS_TOKEN` was an older static bearer token secret. The newest Worker no longer uses it.
- An old static token was pasted into chat and is considered exposed. After confirming the new session flow, remove the old `APP_ACCESS_TOKEN` secret if it still exists. Do not repeat or reuse it.
- Do not confuse old `APP_ACCESS_TOKEN` with current `APP_ACCESS_CODE`.

## 5. Current Worker API behavior

The latest Worker uses a shared access code to issue a temporary session token.

### Routes
- `GET /health`: public health endpoint; previously successful.
- `POST /login`: expects JSON `{"code":"<APP_ACCESS_CODE>"}`. Exact match against `env.APP_ACCESS_CODE`; returns token and expiry on success. Session lasts 12 hours. Wrong code returns `{"error":"Invalid access code"}`.
- `GET /apps`: requires `Authorization: Bearer <session-token>`.
- `GET /download?fileId=...`: requires session token; Worker re-discovers catalogue and checks that the file ID belongs to an APK currently listed before streaming it from Drive.

### Catalogue behavior
- Lists child folders under `APPS_FOLDER_ID`.
- Looks for APK files in each app folder.
- Exactly one APK per folder is expected.
- Returns app folder name, APK file ID, exact APK filename, size, modified time, and download URL.
- Folders with zero APKs or more than one APK are skipped.
- New app folder with exactly one APK should automatically appear.
- No separate version field.

### Authentication details and caveats
- Session duration: `12 * 60 * 60` seconds.
- Session token is HMAC-signed using `SESSION_SIGNING_SECRET`.
- `/login` checks exact equality of `body.code` and `env.APP_ACCESS_CODE`.
- `/apps` and `/download` verify the session token.
- No rate limiting is currently implemented for `/login`; add rate limiting/brute-force mitigation before production.
- A four-character shared code is weak and easy to guess. It is currently only a development test. Strengthen before production.
- Shared code is not device identity. Anyone who knows it can obtain a session. Do not claim per-device authentication or tracking.

### CORS and streaming
- Worker currently has no CORS handling. Native Android HTTP clients do not need browser CORS. If Pages frontend later calls Worker from a browser, configure CORS.
- Drive API download uses `alt=media`.
- `supportsAllDrives=true` and `includeItemsFromAllDrives=true` are included in listing logic.
- Worker streams the file.
- Validate large-file and concurrent-download behavior; do not infer 50+ device scalability from one test.

## 6. Android source repository and implementation status

GitHub repository for Android source:
`https://github.com/rajuuddanti/Mahamart-App-Centre.git`

The initial Android project was committed, but its implementation is obsolete and not yet updated to use Google Drive + Cloudflare Worker.

Earlier project details:
- Kotlin package: `com.mahamart.appcentre`
- `compileSdk 35`
- `minSdk 24`
- `targetSdk 28`
- Kotlin `2.0.21`
- Android Gradle Plugin `8.7.3`

Obsolete behavior to replace:
- Initial `MainActivity` reads `catalogue/apps.json` from raw GitHub and downloads APKs from GitHub Releases.
- Replace this with Worker session login, catalogue, and download endpoints.

Android install behavior:
- Android prompts the operator to allow installs from this app if unknown-app installation permission is not granted.
- Operator must confirm installation.
- Ordinary apps cannot silently install APKs; that generally requires device-owner/managed-device privileges or privileged system access.
- To install over an existing app, package name and signing certificate must match; incoming `versionCode` must be acceptable to Android. Otherwise installation may fail or require uninstalling, potentially risking app data.
- Test on the oldest Android devices, especially Android 7.

Implementation goals:
1. Login UI for shared access code (or decide on a stronger deployment authentication model).
2. Call `POST /login`.
3. Store session token securely on device; never log it.
4. Call `GET /apps` with bearer session token.
5. Display app name/folder name and exact APK filename.
6. Download selected APK using returned `downloadUrl` and bearer token.
7. Show progress and handle interruption/retry.
8. Launch Android package installer after successful download.
9. Handle Android 7 through current supported Android versions.
10. Never embed service-account JSON or `SESSION_SIGNING_SECRET` in the Android app.

## 7. Successful tests so far

### Earlier download test
A prior dynamic catalogue/download test (before the current session-auth flow) downloaded:
- Filename: `PRANALITE_1.3.0.184_Version.apk`
- Size: `130,470,698` bytes (~124.4 MiB)
- SHA-256: `0E373902848188A2E923E36D8DED520D1167EB37BEBFB5CEEA1378891CC5C4D7`

That hash matched the original APK at the time. It has not yet been rechecked for the latest authenticated download flow.

### Latest session-auth test — successful
PowerShell login was initially failing because the `Read-Host` prompt was misunderstood. Correct sequence:

```powershell
$body = @{ code = Read-Host "Enter your 4-digit access code" } | ConvertTo-Json -Compress
```

At the prompt, type only the four-character access code and press Enter. Do not paste another PowerShell command at the prompt.

Then:

```powershell
$login = Invoke-RestMethod -Uri "https://mahamart-app-api.itteam-39a.workers.dev/login" -Method POST -ContentType "application/json" -Body $body
```

Check without printing token:

```powershell
if ($login.token) { "LOGIN SUCCESS" } else { "LOGIN FAILED" }
```

**Latest result: `LOGIN SUCCESS`.**

Then catalogue request:

```powershell
$result = Invoke-RestMethod -Uri "https://mahamart-app-api.itteam-39a.workers.dev/apps" -Headers @{ Authorization = "Bearer $($login.token)" }
```

Display:

```powershell
$result.apps | Format-Table name, fileName, size
```

**Latest confirmed output:**

```text
name      fileName                        size
----      --------                        ----
PranaLite PRANALITE_1.3.0.184_Version.apk 130470698
```

This confirms login, session-token authorization, Drive access, and catalogue discovery are working. Catalogue currently contains one app.

## 8. Immediate next step — test authenticated APK download

This is the exact stopping point. The user has **not yet reported the result** of this latest download test.

Run these in the same PowerShell session where `$login` and `$result` are still defined:

```powershell
$app = $result.apps[0]
$downloadUrl = "https://mahamart-app-api.itteam-39a.workers.dev" + $app.downloadUrl
```

Then download:

```powershell
Invoke-WebRequest -Uri $downloadUrl -Headers @{ Authorization = "Bearer $($login.token)" } -OutFile "$env:USERPROFILE\Downloads\$($app.fileName)"
```

A ~124 MB file may take a few minutes.

Check file:

```powershell
Get-Item "$env:USERPROFILE\Downloads\$($app.fileName)" | Select-Object Name, Length
```

Optional integrity check if original APK is available locally:

```powershell
Get-FileHash "$env:USERPROFILE\Downloads\$($app.fileName)" -Algorithm SHA256
```

Compare with original APK hash.

If PowerShell was closed or token expired (12 hours), log in again. Never ask the user to paste access code or session token into chat.

## 9. Troubleshooting notes

### PowerShell formatting
Run commands separately. Earlier, multiple commands were accidentally placed on one line, causing a `ConvertTo-Json` positional parameter error.

### Read-Host prompt
Correct:

```powershell
$body = @{ code = Read-Host "Enter your 4-digit access code" } | ConvertTo-Json -Compress
```

When prompted, type only the code, then Enter. Do not paste the next command at the prompt.

### `Invalid access code`
- Check `APP_ACCESS_CODE` exists as a Secret on the correct Worker `mahamart-app-api`.
- Check it is configured for the active environment/deployment.
- Ensure typed code matches exactly and has no extra spaces.
- Ensure updated Worker configuration is active after changing secret.
- Never ask the user to disclose the secret.

### `Unauthorized` on `/apps`
The latest code uses the session token from `/login`, not old `APP_ACCESS_TOKEN`. Use:

```powershell
-Headers @{ Authorization = "Bearer $($login.token)" }
```

### Drive `403 cannotDownloadFile`
This occurred when the service account had Viewer access. Granting Editor access to the relevant Drive folder resolved the previous issue. Revisit only if the new download fails with Drive permission errors; consider whether narrower permissions can work.

## 10. Production security and readiness checklist

- [ ] Restore organization-level service-account-key-creation restriction, or document and approve a narrowly scoped exception.
- [ ] Confirm Cloudflare and Google Cloud accounts/billing are company-owned.
- [ ] Ensure two company admins have access to project and billing.
- [ ] Remove exposed old `APP_ACCESS_TOKEN` secret if it remains.
- [ ] Replace four-character shared code with stronger access protection before production.
- [ ] Add `/login` rate limiting/brute-force protection.
- [ ] Consider session revocation and expiry strategy.
- [ ] Never embed service-account credentials or `SESSION_SIGNING_SECRET` in Android.
- [ ] Confirm APKs are not publicly shared in Drive.
- [ ] Confirm service account has minimum required access.
- [ ] Complete authenticated large APK download test.
- [ ] Test interruption/retry.
- [ ] Test multiple concurrent downloads representative of 50+ POS devices.
- [ ] Monitor Cloudflare Worker limits and Google Drive API quota/throughput.
- [ ] Verify downloaded APK hash against source.
- [ ] Test Android 7, 10, 11, 13 and actual POS models.
- [ ] Verify package name/signing certificate/versionCode compatibility.
- [ ] Add clear operator-facing errors and install instructions.
- [ ] Confirm new app folder with one APK appears automatically.
- [ ] Add CORS only if browser-based Pages frontend needs it.
- [ ] Do not claim silent installs or device identity unless separately implemented.

## 11. How to continue in the next chat

- User prefers casual, friendly language (“bro”).
- Give concise, step-by-step instructions, ideally one action/screen at a time.
- User sends screenshots and terminal output; inspect them and guide the next step.
- Do not restart the project explanation or ask the user to repeat known details.
- Do not switch back to GitHub APK hosting or Cloudflare R2.
- Be precise about what is tested. Android app is not yet integrated, built, or device-tested.
- Current priority: finish authenticated Worker download test, then connect/build/test Android app.
- Keep company ownership and no-personal-billing requirement central.

## 12. Quick status table

| Component | Status |
|---|---|
| Google Cloud project | Created |
| Drive API | Enabled |
| Service account | Created; JSON key generated |
| Drive folder access | Catalogue works; earlier download worked |
| Cloudflare Pages starter | Deployed; placeholder only |
| Cloudflare API Worker | Deployed |
| `/health` | Previously successful |
| `/login` session authentication | **Latest test successful** |
| `/apps` catalogue | **Latest test successful; PranaLite listed** |
| Authenticated download using latest session flow | **Not yet confirmed** |
| Android app integration with Worker | Not yet done |
| Android build/device testing | Not yet done |
| Production security/concurrency validation | Not yet done |

**Resume from Section 8: test the authenticated APK download.**
