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
