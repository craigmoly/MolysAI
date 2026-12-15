# MolysAI (Android)

An Android AI chat studio built with Kotlin, Jetpack Compose, Material 3, Room, and Firebase AI Logic, featuring **Ask**, **Picture**, **Voice**, and **App** modes.

## Features

- **Ask mode**: Streaming multi-turn conversations with Gemini (`gemini-4-hydrogen` with automatic failover to `gemini-3.5-flash-lite`), rich Markdown rendering (headings, code blocks, tables, lists, blockquotes, links), and multimodal photo/document attachments (JPEG/PNG/WebP/GIF, text/code files, PDFs, and `.zip` archives).
- **Picture mode**: Text-to-image generation (`gemini-nano-banana-2.1`) with full-screen preview, PNG export, and system sharing.
- **Voice mode**: Hands-free voice dictation (`SpeechRecognizer`) and configurable read-aloud (`TextToSpeech`) with multiple voice profiles (`Narrator`, `Eve`, `Ara`, `Atlas`, `Aurora`, `Celeste`) and an optional auto-speak toggle.
- **App mode**: Generates self-contained interactive HTML/CSS/JS pages from prompts or `.zip` project bundles and runs them in a sandboxed, network-isolated `WebView` with expand, full-screen, and `.html` export options.
- **On-device storage & backup**: Conversations and preferences stay locally on the device (Room + DataStore), with JSON export/import backups (`molysai-chat-export` v1) in Settings.

## Build

```bash
./gradlew assembleDebug
```


## Firebase setup

The Android project uses Firebase AI Logic and Firebase App Check. A valid Firebase Android app configuration is required; the repository intentionally does not contain `google-services.json`.

1. Create or select a Firebase project and register the Android app with application ID `com.aistudio.molysai.qxkrmp`.
2. Download that app's `google-services.json`.
3. In GitHub, open **Settings → Secrets and variables → Actions → New repository secret**.
4. Name the secret `FIREBASE_GOOGLE_SERVICES_JSON` and paste the complete contents of `google-services.json`.
5. Configure Firebase AI Logic and App Check for the registered Android app, then run the **Build Android APK** workflow from the Actions tab.

The workflow runs unit tests and Android lint before building debug and release APKs. APKs are uploaded as the `MolysAI-Android-APKs` workflow artifact.

**Note:** The release APK currently uses a generated debug signing key for testing and installation. It is not a production release signature. A production distribution build needs a private release keystore stored in GitHub Actions secrets.
