# MolysAI OpenAI API (Cloudflare Worker)

This Worker keeps the OpenAI API key off Android devices, verifies Firebase Authentication ID tokens, and applies per-user usage limits. It implements the exact `POST /v1/chat/completions` interface expected by the Android app.

## Cloudflare setup

The deployed Worker should be named `molysai-api`.

1. In the Cloudflare Worker, open **Settings → Variables and Secrets**. Keep the existing secret named `OPENAI_API_KEY`; never put its value in GitHub, the Android app, or chat.
2. Add a **Text** variable named `FIREBASE_PROJECT_ID`. Its value is the `project_id` from the Firebase project's `google-services.json`.
3. In Cloudflare, create a Workers KV namespace named `RATE_LIMITS`.
4. Open the Worker **Settings → Bindings**, add a **Workers KV namespace** binding with variable name `RATE_LIMITS`, and select the namespace you created.
5. Replace the Worker code with `src/index.js` from this folder and deploy.
6. The Android app sends requests to `https://molysai-api.craigmoly.workers.dev/v1/chat/completions`. Keep this Worker URL in the GitHub Actions secret `MOLYSAI_API_BASE_URL` (without a trailing slash), or use the default URL in the workflow.
7. Run **Actions → Build Android APK → Run workflow** after the Worker is configured.

## Local Wrangler configuration

Before using Wrangler, replace the Firebase project ID and KV namespace ID placeholders in `wrangler.toml`. Then deploy from this directory. Set the API key as a Cloudflare secret with `npx wrangler secret put OPENAI_API_KEY`; never commit it.

## Security and usage

- Firebase ID tokens are checked for signature, issuer, audience, expiry, and subject.
- The OpenAI key remains a Cloudflare secret and is never sent to Android clients.
- GitHub OAuth requests repository access so authenticated secure endpoints can read and write repositories.
- Requests are limited per signed-in Firebase user to 10 per minute and 100 per day. KV limits are best-effort under simultaneous requests, not a guaranteed billing cap.
- OpenAI API usage may incur charges and is not automatically free. An adult account owner must manage the OpenAI account, key, and any billing; do not add a payment method or increase spending limits without their approval.
- Photo analysis and image generation are not implemented by this text-chat endpoint.
