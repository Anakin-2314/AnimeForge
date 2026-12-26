# Building & Installing AnimeForge on Android

## 1. Build APK Automatically on GitHub Actions
1. Push this project to a GitHub repository (use the **GitHub** button in AI Studio or `git push`).
2. Open the repository's **Actions** tab.
3. Select **Build Android APK & AAB** (runs automatically on every push to `main`/`master` or manually via **Run workflow**).
4. Wait ~2–4 minutes for the green checkmark, then download **`AnimeForge-Debug-APK`** from the **Artifacts** section.
5. Unzip it to get `AnimeForge-debug-<sha>.apk`.

### Optional: Signed Release APK / AAB for Google Play
Add these repository secrets under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64` — base64-encoded contents of your upload `.jks` keystore (alias `upload`)
- `STORE_PASSWORD` — keystore password
- `KEY_PASSWORD` — key password
- `GOOGLE_SERVICES_JSON` (optional) — override `app/google-services.json` if using a different Firebase project

Then push a tag like `v1.0.0` or run **Build Android APK & AAB** with **`build_release` = true**.

## 2. Sideload the APK on Android
1. Copy the `.apk` file to your Android phone.
2. Tap it in the **Files** app.
3. If prompted, allow **Install unknown apps** for your file manager.
4. Tap **Install**, then launch **AnimeForge**.
5. Unlock the studio with password: `123kiyotaka`.

## 3. Build Locally (Command Line)
```bash
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```
