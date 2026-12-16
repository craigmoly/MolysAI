# MolysAI Groq API (Cloudflare Worker)

This Worker keeps the Groq API key off Android devices and verifies Firebase Authentication ID tokens before forwarding requests.

## Adult account owner setup

1. Create a Cloudflare account and install Wrangler on a computer.
2. From this folder, create the KV namespace:
   `npx wrangler kv namespace create RATE_LIMITS`
3. Copy the returned ID into `wrangler.toml`, replacing `REPLACE_WITH_KV_NAMESPACE_ID`.
4. Open `app/google-services.json` from the Android project and copy its `project_id` value into `FIREBASE_PROJECT_ID` in `wrangler.toml`.
5. Create a free GroqCloud account as the adult account owner, generate an API key, and keep it private. Do not put it in GitHub files, chat messages, or the APK.
6. Groq's Services Agreement requires the account holder to be at least 18. The adult account owner must create and manage the Groq account and API key; the younger app user must not create a Groq developer account.
7. Set the key as a Worker secret:
   `npx wrangler secret put GROQ_API_KEY`
8. Deploy:
   `npx wrangler deploy`
9. Copy the deployed Worker URL (for example, `https://molysai-groq-api.<account-subdomain>.workers.dev`).
10. In GitHub repository Settings → Secrets and variables → Actions, create `MOLYSAI_API_BASE_URL` with that Worker URL. Do not include a trailing slash.
11. Run the **Build Android APK** workflow again.

## Security and limits

- The Worker verifies Firebase ID-token signature, issuer, audience, expiry and subject.
- The Groq key is stored only as a Cloudflare Worker secret.
- Requests are limited per signed-in Firebase user (10/minute and 100/day) using Cloudflare KV.
- The Groq Free plan also applies its own shared organization/model limits. It is not unlimited and may return HTTP 429.
- The app currently supports text and document-based chat through Groq. Photo analysis and Picture generation are not included in this migration.
- Keep the Cloudflare and Groq accounts under the adult account owner's control. Do not upgrade to a paid plan or add a payment method for this setup.
