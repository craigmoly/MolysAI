# MolysAI (Android)

An Android AI chat studio built with Kotlin, Jetpack Compose, Material 3, Firebase Authentication (Google Sign-In), Cloud Firestore, and Firebase AI Logic, featuring **Ask**, **Picture**, **Voice**, and **App** modes.

## Features

- **Google Sign-In & Cloud Sync**: Authenticates users with Google via Jetpack Credential Manager and syncs threads, generated pictures, and voice preferences per account in Cloud Firestore, alongside JSON export/import (`molysai-chat-export` v1) in Settings.
- **Ask mode**: Streaming multi-turn conversations with Gemini (`gemini-4-hydrogen` with automatic failover to `gemini-3.5-flash-lite`), rich Markdown rendering (headings, code blocks, tables, lists, blockquotes, links), and multimodal photo/document attachments (JPEG/PNG/WebP/GIF, text/code files, PDFs, and `.zip` archives).
- **Picture mode**: Text-to-image generation (`gemini-nano-banana-2.1`) with full-screen preview, PNG/JPEG export, and system sharing.
- **Voice mode**: Hands-free voice dictation (`SpeechRecognizer`) and configurable read-aloud (`TextToSpeech`) with multiple voice profiles (`Narrator`, `Eve`, `Ara`, `Atlas`, `Aurora`, `Celeste`) and an optional auto-speak toggle.
- **App mode**: Generates self-contained interactive HTML/CSS/JS pages from prompts or `.zip` project bundles and runs them in a sandboxed, network-isolated `WebView` with expand, full-screen, and `.html` export options.

## Build

```bash
./gradlew assembleDebug
```

## Firebase & Google Sign-In setup

The Android project uses **Firebase Authentication (Google Sign-In)**, **Cloud Firestore**, **Firebase AI Logic**, and **Firebase App Check**. A valid Firebase Android app configuration (`app/google-services.json`, excluded from git if not committed) is required.

1. Create or select a Firebase project and register the Android app with application ID `com.aistudio.molysai.qxkrmp`.
2. In Firebase Console, open **Authentication → Sign-in method** and enable the **Google** provider (this generates the Web OAuth `client_type: 3` entry that produces `R.string.default_web_client_id`).
3. Register the **SHA-1** and **SHA-256** fingerprints of your signing keystore in Firebase **Project Settings → Your apps → `com.aistudio.molysai.qxkrmp`**:
   - For CI builds, provide the base64-encoded keystore in the `MOLYSAI_DEBUG_KEYSTORE_BASE64` GitHub Actions secret (or copy the SHA-1/SHA-256 printed by the workflow logs).
   - For local builds, extract them with `keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android`.
4. Download the updated `google-services.json` (confirming it contains both `client_type: 1` with your SHA-1 `certificate_hash` and `client_type: 3` for the Web client).
5. In GitHub, open **Settings → Secrets and variables → Actions → New repository secret**:
   - `FIREBASE_GOOGLE_SERVICES_JSON`: paste the complete contents of `google-services.json`.
   - `MOLYSAI_DEBUG_KEYSTORE_BASE64` *(recommended)*: base64 of your `debug.keystore` so APKs built in CI keep the same signing certificate registered in Firebase.
6. Ensure Cloud Firestore (`firestore_database_id` in `app/src/main/res/values/firebase_applet_config.xml`), `firestore.rules`, Firebase AI Logic, and App Check are configured, then run the **Build Android APK** workflow from the Actions tab.

The workflow validates the Google Sign-In configuration, runs unit tests and Android lint, and builds debug and release APKs uploaded as the `MolysAI-Android-APKs` artifact.

**Note:** The release APK currently uses a generated debug signing key for testing and installation. It is not a production release signature. A production distribution build needs a private release keystore stored in GitHub Actions secrets.

## Personal Connect

Personal Connect is being introduced as a permission-controlled service layer.

- GitHub connection remains server-side; access tokens are encrypted by the Cloudflare Worker.
- The Android browser now supports up to 100 private, on-device HTTPS bookmarks. Bookmarks are stored only in the app's private preferences and are not imported from another browser.
- The Worker exposes an authenticated connector catalogue, per-user permission preferences, and a connector activity history.
- Read, search and draft are the default grants. Write, send and delete are disabled by default, and write approvals remain mandatory.
- Google Drive, Google Calendar, Gmail and additional cloud providers are listed as setup-required/planned until their own OAuth clients and provider-specific scopes are configured.

### Personal Connect Worker configuration

Use Cloudflare Worker secrets (not `[vars]`) for provider credentials:

```bash
npx wrangler secret put GITHUB_CLIENT_ID
npx wrangler secret put GITHUB_CLIENT_SECRET
npx wrangler secret put GITHUB_TOKEN_ENCRYPTION_KEY
```

Google and other providers must use separate OAuth credentials and the narrowest scopes required. Never commit provider tokens, client secrets, encryption keys, or personal browsing data to this repository.
