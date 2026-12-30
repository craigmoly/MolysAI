# MolysAI Build Runner

Standalone Docker server that clones Android repos (or accepts uploaded local edits straight from MolysAI), compiles APKs with OpenJDK 21 + Android SDK 36, streams live Gradle logs, and serves the finished `.apk` directly to MolysAI—**without GitHub Actions**.

## Quick start (local PC or VPS)

1. Copy `.env.example` to `.env` and set a strong random `BUILD_RUNNER_TOKEN`:

   ```bash
   cp .env.example .env
   openssl rand -hex 32
   ```

2. Build and start the runner:

   ```bash
   docker compose up -d --build
   ```

3. Expose it over HTTPS (for example via Cloudflare Tunnel, Caddy, Tailscale Funnel, Railway, Fly.io, or Google Cloud Run) so your phone can reach it securely.

4. In MolysAI, open **Tools → Connectors → Build Studio → Server**, enter your runner URL and token, and tap **Test connection**.

## API endpoints

- `GET /health` — Public health check (reports JDK/SDK availability and whether a build is running)
- `GET /v1/jobs` — List recent build jobs *(Bearer token required)*
- `POST /v1/builds` — Clone a GitHub HTTPS repo URL and build an APK *(Bearer token required)*
- `POST /v1/builds/upload?name=<name>&branch=<branch>&variant=debug` — Build an APK from a ZIP uploaded directly from MolysAI's local workspace *(Bearer token required)*
- `GET /v1/jobs/:id` — Poll job status and APK metadata *(Bearer token required)*
- `GET /v1/jobs/:id/logs?offset=0` — Stream incremental live build logs *(Bearer token required)*
- `POST /v1/jobs/:id/cancel` — Cancel an active build *(Bearer token required)*
- `GET /v1/jobs/:id/apk` — Download the built `.apk` *(Bearer token required)*
