# MolysAI (Android)

MolysAI is an Android AI chat studio built with Kotlin, Jetpack Compose, Firebase Authentication (Google Sign-In), Cloud Firestore, and a secure Groq API gateway.

## Features

- **Google Sign-In & Cloud Sync**: Authenticates users and syncs conversations and voice preferences to Cloud Firestore.
- **Ask mode**: Multi-turn AI chat with Markdown replies and document/text attachments.
- **Voice mode**: Voice dictation and read-aloud using Android speech services.
- **App mode**: Creates self-contained HTML/CSS/JavaScript pages in a sandboxed, network-isolated WebView.
- **Chat backup**: JSON export and import.

Gemini and Picture generation have been removed. Photo analysis is not currently supported by the Groq text endpoint. Older saved picture messages remain visible in existing chat history.

## Build

The Android build requires the deployed Groq gateway URL:

```bash
./gradlew assembleDebug -PmolysaiApiBaseUrl="https://YOUR-WORKER-URL"
```

## Firebase & Google Sign-In

1. Register the Android app with application ID `com.aistudio.molysai.qxkrmp`.
2. Enable Google and Email/Password providers in Firebase Authentication.
3. Add the debug signing SHA-1 and SHA-256 fingerprints to Firebase Project Settings.
4. Store the Firebase `google-services.json` contents in the GitHub Actions secret `FIREBASE_GOOGLE_SERVICES_JSON`.
5. Keep the existing `MOLYSAI_DEBUG_KEYSTORE_BASE64` secret so CI builds use the same debug signing key.

Firestore remains the chat-history store. Firebase AI Logic is no longer used.

## Secure Groq gateway

The Android app sends Firebase ID tokens to a Cloudflare Worker. The Worker verifies the token and calls Groq. The Groq API key is stored as a Cloudflare Worker secret and is never included in the APK or repository.

Follow [backend/groq-worker/README.md](backend/groq-worker/README.md) to configure the Worker. Once deployed, add its URL as the GitHub Actions secret `MOLYSAI_API_BASE_URL`. The APK workflow validates this secret, runs unit tests and lint, then builds debug and release APKs.

Groq Free plan quotas are shared at the provider-organisation level and can change. The Worker also applies per-user request limits. This is a limited free service, not unlimited use. Do not upgrade to a paid plan or add a payment method for this setup.

## Signing note

The release APK currently uses the CI debug signing key for testing and installation. It is not a production Play Store signing configuration.
