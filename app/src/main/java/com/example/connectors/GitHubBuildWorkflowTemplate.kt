package com.example.connectors

/**
 * Ready-to-commit GitHub Actions workflow template for building Android APKs directly from
 * any connected Android repository and publishing them to GitHub Releases.
 */
object GitHubBuildWorkflowTemplate {
    const val WORKFLOW_PATH = ".github/workflows/build-apk.yml"

    val YAML_CONTENT: String = """
name: Build Android APK

on:
  workflow_dispatch:
  push:
    branches:
      - main
      - master

permissions:
  contents: write

jobs:
  build:
    runs-on: ubuntu-22.04
    timeout-minutes: 45

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 21
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'

      - name: Set up Android SDK
        uses: android-actions/setup-android@v3
        with:
          packages: 'platform-tools platforms;android-36 build-tools;36.0.0'

      - name: Accept Android SDK licenses
        run: yes | sdkmanager --licenses > /dev/null 2>&1 || true

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Build debug APK
        run: |
          chmod +x gradlew
          ./gradlew assembleDebug

      - name: Publish APK to GitHub Release
        env:
          GH_TOKEN: ${'$'}{{ github.token }}
          REPO: ${'$'}{{ github.repository }}
        run: |
          set -euo pipefail
          TAG="latest-apk"
          APK_FILE="${'$'}(find app/build/outputs/apk/debug -name '*.apk' | head -n 1)"
          if [ -z "${'$'}APK_FILE" ]; then
            echo "::error::No debug APK was generated."
            exit 1
          fi
          NOTES="Built from commit ${'$'}{GITHUB_SHA:0:7} (workflow run #${'$'}{GITHUB_RUN_NUMBER})."
          if gh release view "${'$'}TAG" --repo "${'$'}REPO" >/dev/null 2>&1; then
            gh release upload "${'$'}TAG" "${'$'}APK_FILE" --repo "${'$'}REPO" --clobber
            gh release edit "${'$'}TAG" --repo "${'$'}REPO" --title "Latest Android APK" --notes "${'$'}NOTES"
          else
            gh release create "${'$'}TAG" "${'$'}APK_FILE" \
              --repo "${'$'}REPO" \
              --target "${'$'}GITHUB_SHA" \
              --title "Latest Android APK" \
              --notes "${'$'}NOTES"
          fi
""".trimStart()
}
