# Mengi G

A clean, modern Android Gallery built with Kotlin and Jetpack Compose.

## Features
- **Two-Tab Navigation**: Simple **Photos** and **Albums** tabs (adapts to a navigation rail on tablets).
- **Automatic Phone Storage Sync**: Queries `MediaStore` with live `ContentObserver` updates and supports 1-tap persistent folder scanning (`DCIM`, `Pictures`, `Movies`, `Download`, or custom/SD folders).
- **Android System Integration**: Supports `VIEW`, `SEND`, `SEND_MULTIPLE`, `GET_CONTENT`, and `PICK` intents for photos and videos.
- **Photo Editor (10 Filters)**: Includes **Vivid**, **Golden**, **Sunset**, **Cool**, **Emerald**, **Vintage**, **Sepia**, **Cinema**, **Noir**, and **Fade**, plus brightness, contrast, saturation, crop aspect ratios, rotate, and flip.
- **In-App Video Player & Zoom Viewer**: Pinch-to-zoom photos and play videos directly inside the app.
- **Trash Without Auto-Delete Limit**: Deleted items move to Trash first and stay there until you restore or permanently delete them.
- **Light, Dark & System Themes**: Follows Android System Default with manual Light and Dark overrides.
- **Android 15 Material You Icon & System Authority**: Adaptive + monochrome themed launcher icon, System Wallpaper setter (Home/Lock/Both), Camera, and Update Notifications.
- **Automatic GitHub Releases Upgrade System**: Checks GitHub Releases automatically, displays APK size and release notes, notifies on new versions, and launches APK installation.

## Releasing on GitHub

1. **Push to GitHub**: Open the settings menu in AI Studio and choose **Push to GitHub** (or push this repository to your GitHub account).
2. **Create a Release**:
   - **Option A (Tag Push)**:
     ```bash
     git tag v1.1.0
     git push origin v1.1.0
     ```
   - **Option B (GitHub UI)**: Open your repository on GitHub → **Actions** → **Release Mengi G on GitHub** → **Run workflow**.
3. GitHub Actions (`.github/workflows/release.yml`) will automatically build `MengiG-debug.apk` and publish it under **Releases** on GitHub.

### Optional: Signed Play Store Release (`APK` & `AAB`)
To also attach a signed `MengiG-release.apk` and `MengiG-release.aab` to your GitHub Release, add these repository secrets under **Settings → Secrets and variables → Actions**:
- `RELEASE_KEYSTORE_BASE64`: Base64-encoded contents of your upload keystore (`.jks` with alias `upload`)
- `STORE_PASSWORD`: Your keystore password
- `KEY_PASSWORD`: Your key password

## Local Build
```bash
gradle assembleDebug
```
