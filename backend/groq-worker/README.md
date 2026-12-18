# MolysAI Gemini API (Cloudflare Worker)

This Worker keeps the Google Gemini API key off Android devices, verifies Firebase Authentication ID tokens, and applies per-user usage limits. It translates the Android app's existing `POST /v1/chat/completions` format into Google's Gemini `generateContent` API and returns the response shape the app already understands.

## Cloudflare setup

The deployed Worker should be named `molysai-api`.

1. In the Cloudflare Worker, open **Settings → Variables and Secrets**. Create a secret named `GEMINI_API_KEY` using an API key from Google AI Studio. Use a Google AI Studio project on the Free Tier and do not link a Cloud Billing account if you want to avoid paid API usage. Never put the key in GitHub, the Android app, or chat.
2. Add a **Text** variable named `FIREBASE_PROJECT_ID`. Its value is the `project_id` from the Firebase project's `google-services.json`.
3. In Cloudflare, create a Workers KV namespace named `RATE_LIMITS`.
4. Open the Worker **Settings → Bindings**, add a **Workers KV namespace** binding with variable name `RATE_LIMITS`, and select the namespace you created.
5. Add an optional Text variable named `GEMINI_MODEL` with value `gemini-3.8-flash` (the Worker uses this default if omitted).\n6. Replace the Worker code with `src/index.js` from this folder and deploy.
7. The Android app sends requests to `https://molysai-api.craigmoly.workers.dev/v1/chat/completions`. Keep this Worker URL in the GitHub Actions secret `MOLYSAI_API_BASE_URL` (without a trailing slash), or use the default URL in the workflow.
8. Run **Actions → Build Android APK → Run workflow** after the Worker is configured.

## Local Wrangler configuration

Before using Wrangler, replace the Firebase project ID and KV namespace ID placeholders in `wrangler.toml`. Then deploy from this directory. Set the API key as a Cloudflare secret with `npx wrangler secret put GEMINI_API_KEY`; never commit it.

## Security and usage

- Firebase ID tokens are checked for signature, issuer, audience, expiry, and subject.
- The Gemini API key remains a Cloudflare secret and is never sent to Android clients.
- Requests are limited per signed-in Firebase user to 10 per minute and 100 per day. KV limits are best-effort under simultaneous requests, not a guaranteed billing cap.
- Gemini Free Tier quotas are limited, model-specific, and can change. When the free quota is exhausted, requests will return a friendly limit error until the quota resets. Do not link Cloud Billing or switch to a paid project if the goal is to keep API usage free. Google states that content submitted on the free tier may be used to improve its products, so avoid sending sensitive or confidential information. Check the current quota and data-use terms in AI Studio before public launch.
- Photo analysis and image generation are not implemented by this text-chat endpoint.
