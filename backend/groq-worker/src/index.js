const GEMINI_MODEL_DEFAULT = "gemini-3.8-flash";
const MAX_BODY_BYTES = 256 * 1024;
const MAX_MESSAGES = 20;
const MAX_TEXT_LENGTH = 18000;
let cachedJwks = null;
let jwksExpiry = 0;

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Cache-Control": "no-store"
  };
}
function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders(), "Content-Type": "application/json; charset=utf-8" }
  });
}
function decodeBase64Url(value) {
  const padded = value.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(value.length / 4) * 4, "=");
  const binary = atob(padded);
  return Uint8Array.from(binary, c => c.charCodeAt(0));
}
async function getJwks() {
  if (cachedJwks && Date.now() < jwksExpiry) return cachedJwks;
  const response = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com", {
    cf: { cacheTtl: 3600, cacheEverything: true }
  });
  if (!response.ok) throw new Error("Could not load Firebase signing keys");
  cachedJwks = await response.json();
  jwksExpiry = Date.now() + 50 * 60 * 1000;
  return cachedJwks;
}
async function verifySignature(parts, jwk) {
  const key = await crypto.subtle.importKey(
    "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]
  );
  return crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", key, decodeBase64Url(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
}
async function verifyFirebaseToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Invalid sign-in token");
  const header = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[0])));
  const claims = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[1])));
  const now = Math.floor(Date.now() / 1000);
  if (header.alg !== "RS256" || !header.kid ||
      claims.iss !== `https://securetoken.google.com/${projectId}` ||
      claims.aud !== projectId || typeof claims.sub !== "string" || !claims.sub ||
      !Number.isFinite(claims.exp) || claims.exp <= now ||
      !Number.isFinite(claims.iat) || claims.iat > now + 60) {
    throw new Error("Invalid or expired sign-in token");
  }
  let jwks = await getJwks();
  let jwk = (jwks.keys || []).find(key => key.kid === header.kid);
  if (!jwk) {
    cachedJwks = null;
    jwksExpiry = 0;
    jwks = await getJwks();
    jwk = (jwks.keys || []).find(key => key.kid === header.kid);
  }
  if (!jwk || !(await verifySignature(parts, jwk))) throw new Error("Invalid sign-in signature");
  return claims;
}
async function checkLimit(kv, uidHash, bucket, limit, seconds) {
  const key = `rl:${bucket}:${uidHash}:${Math.floor(Date.now() / (seconds * 1000))}`;
  const current = Number(await kv.get(key) || "0");
  if (current >= limit) return false;
  await kv.put(key, String(current + 1), { expirationTtl: seconds * 2 });
  return true;
}


async function uidHashFor(uid) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(uid));
  return Array.from(new Uint8Array(digest), b => b.toString(16).padStart(2, "0")).join("");
}
async function firebaseClaims(request, env) {
  if (!env.FIREBASE_PROJECT_ID) throw new Error("Firebase is not configured");
  const match = (request.headers.get("Authorization") || "").match(/^Bearer\s+(.+)$/i);
  if (!match) throw new Error("Sign-in required");
  return verifyFirebaseToken(match[1], env.FIREBASE_PROJECT_ID);
}
async function githubCryptoKey(secret) {
  const raw = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(secret));
  return crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}
async function encryptGithubRecord(record, secret) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const key = await githubCryptoKey(secret);
  const cipher = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, new TextEncoder().encode(JSON.stringify(record)));
  const bytes = new Uint8Array(iv.length + cipher.byteLength);
  bytes.set(iv);
  bytes.set(new Uint8Array(cipher), iv.length);
  return btoa(String.fromCharCode(...bytes));
}
async function decryptGithubRecord(value, secret) {
  const bytes = Uint8Array.from(atob(value), c => c.charCodeAt(0));
  const iv = bytes.slice(0, 12);
  const cipher = bytes.slice(12);
  const key = await githubCryptoKey(secret);
  const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, cipher);
  return JSON.parse(new TextDecoder().decode(plain));
}
async function githubStart(request, env) {
  if (!env.GITHUB_CLIENT_ID || !env.RATE_LIMITS) return json({ error: "GitHub connector is not configured" }, 503);
  let claims;
  try { claims = await firebaseClaims(request, env); }
  catch (error) { return json({ error: error.message }, 401); }
  const state = Array.from(crypto.getRandomValues(new Uint8Array(32)), b => b.toString(16).padStart(2, "0")).join("");
  const uidHash = await uidHashFor(claims.sub);
  await env.RATE_LIMITS.put("gh:state:" + state, JSON.stringify({ uidHash }), { expirationTtl: 600 });
  const callback = new URL("/connect/github/callback", request.url).toString();
  const authorize = new URL("https://github.com/login/oauth/authorize");
  authorize.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
  authorize.searchParams.set("redirect_uri", callback);
  authorize.searchParams.set("state", state);
  authorize.searchParams.set("allow_signup", "false");
  return json({ authorization_url: authorize.toString() });
}
async function githubCallback(request, env) {
  const url = new URL(request.url);
  const code = url.searchParams.get("code");
  const state = url.searchParams.get("state");
  if (!code || !state || !env.GITHUB_CLIENT_ID || !env.GITHUB_CLIENT_SECRET ||
      !env.GITHUB_TOKEN_ENCRYPTION_KEY || !env.RATE_LIMITS) {
    return new Response("GitHub connection could not be completed. Return to MolysAI and try again.", { status: 400, headers: { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" } });
  }
  const stateKey = "gh:state:" + state;
  const stateText = await env.RATE_LIMITS.get(stateKey);
  await env.RATE_LIMITS.delete(stateKey);
  if (!stateText) return new Response("This GitHub sign-in link has expired. Return to MolysAI and try again.", { status: 400 });
  let stateData;
  try { stateData = JSON.parse(stateText); } catch { return new Response("Invalid sign-in state.", { status: 400 }); }
  let tokenResponse;
  try {
    tokenResponse = await fetch("https://github.com/login/oauth/access_token", {
      method: "POST",
      headers: { "Accept": "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ client_id: env.GITHUB_CLIENT_ID, client_secret: env.GITHUB_CLIENT_SECRET, code, redirect_uri: new URL("/connect/github/callback", request.url).toString(), state })
    });
  } catch {
    return new Response("GitHub could not be reached. Return to MolysAI and try again.", { status: 502 });
  }
  const tokenData = await tokenResponse.json().catch(() => ({}));
  if (!tokenResponse.ok || !tokenData.access_token || tokenData.error) {
    return new Response("GitHub authorisation failed. Return to MolysAI and try again.", { status: 400 });
  }
  let userResponse;
  try {
    userResponse = await fetch("https://api.github.com/user", {
      headers: { "Authorization": "Bearer " + tokenData.access_token, "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "MolysAI-Connector" }
    });
  } catch {
    return new Response("Could not verify the GitHub account.", { status: 502 });
  }
  const user = await userResponse.json().catch(() => ({}));
  if (!userResponse.ok || !user.login) return new Response("Could not verify the GitHub account.", { status: 502 });
  const encrypted = await encryptGithubRecord({
    access_token: tokenData.access_token,
    login: user.login,
    scopes: tokenData.scope || "",
    connected_at: new Date().toISOString()
  }, env.GITHUB_TOKEN_ENCRYPTION_KEY);
  await env.RATE_LIMITS.put("gh:token:" + stateData.uidHash, encrypted);
  return new Response('<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>MolysAI connected</title></head><body style="font-family:system-ui;padding:32px;text-align:center"><h2>GitHub connected</h2><p>You can return to MolysAI now.</p><a href="molysai://github/callback?connected=1">Return to MolysAI</a></body></html>', {
    status: 200, headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" }
  });
}
async function githubStatus(request, env) {
  let claims;
  try { claims = await firebaseClaims(request, env); }
  catch (error) { return json({ error: error.message }, 401); }
  if (!env.GITHUB_TOKEN_ENCRYPTION_KEY || !env.RATE_LIMITS) return json({ connected: false });
  const uidHash = await uidHashFor(claims.sub);
  const stored = await env.RATE_LIMITS.get("gh:token:" + uidHash);
  if (!stored) return json({ connected: false });
  try {
    const record = await decryptGithubRecord(stored, env.GITHUB_TOKEN_ENCRYPTION_KEY);
    return json({ connected: true, login: record.login, scopes: record.scopes, connected_at: record.connected_at });
  } catch {
    await env.RATE_LIMITS.delete("gh:token:" + uidHash);
    return json({ connected: false });
  }
}
async function githubDisconnect(request, env) {
  let claims;
  try { claims = await firebaseClaims(request, env); }
  catch (error) { return json({ error: error.message }, 401); }
  const uidHash = await uidHashFor(claims.sub);
  if (env.RATE_LIMITS) await env.RATE_LIMITS.delete("gh:token:" + uidHash);
  return json({ disconnected: true });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders() });
    const url = new URL(request.url);
    if (url.pathname === "/connect/github/start" && request.method === "GET") return githubStart(request, env);
    if (url.pathname === "/connect/github/callback" && request.method === "GET") return githubCallback(request, env);
    if (url.pathname === "/connect/github/status" && request.method === "GET") return githubStatus(request, env);
    if (url.pathname === "/connect/github/disconnect" && request.method === "POST") return githubDisconnect(request, env);
    if (request.method !== "POST" || url.pathname !== "/v1/chat/completions") {
      return json({ error: { message: "Not found" } }, 404);
    }
    if (!env.GEMINI_API_KEY || !env.FIREBASE_PROJECT_ID || !env.RATE_LIMITS) {
      return json({ error: { message: "AI service configuration is incomplete" } }, 503);
    }
    const authorization = request.headers.get("Authorization") || "";
    const tokenMatch = authorization.match(/^Bearer\s+(.+)$/i);
    if (!tokenMatch) return json({ error: { message: "Sign-in required" } }, 401);

    let claims;
    try {
      claims = await verifyFirebaseToken(tokenMatch[1], env.FIREBASE_PROJECT_ID);
    } catch {
      return json({ error: { message: "Sign-in could not be verified" } }, 401);
    }

    let rawBody;
    try { rawBody = await request.text(); }
    catch { return json({ error: { message: "Invalid request body" } }, 400); }
    if (new TextEncoder().encode(rawBody).byteLength > MAX_BODY_BYTES) {
      return json({ error: { message: "Request is too large" } }, 413);
    }

    let payload;
    try { payload = JSON.parse(rawBody); }
    catch { return json({ error: { message: "Invalid JSON" } }, 400); }
    if (!Array.isArray(payload.messages) || payload.messages.length < 1 || payload.messages.length > MAX_MESSAGES) {
      return json({ error: { message: "Invalid conversation" } }, 400);
    }
    let total = 0;
    for (const message of payload.messages) {
      if (!message || !["system", "user", "assistant"].includes(message.role) ||
          typeof message.content !== "string" || message.content.length > MAX_TEXT_LENGTH) {
        return json({ error: { message: "Invalid message format" } }, 400);
      }
      total += message.content.length;
    }
    if (total > 50000) return json({ error: { message: "Conversation is too long" } }, 413);

    const uidDigest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(claims.sub));
    const uidHash = Array.from(new Uint8Array(uidDigest), byte => byte.toString(16).padStart(2, "0")).join("");
    if (!(await checkLimit(env.RATE_LIMITS, uidHash, "minute", 10, 60)) ||
        !(await checkLimit(env.RATE_LIMITS, uidHash, "day", 100, 86400))) {
      return json({ error: { message: "Free MolysAI usage limit reached. Try again later." } }, 429);
    }

    const systemText = payload.messages
      .filter(message => message.role === "system")
      .map(message => message.content)
      .join("\n\n");
    const contents = payload.messages
      .filter(message => message.role !== "system")
      .map(message => ({
        role: message.role === "assistant" ? "model" : "user",
        parts: [{ text: message.content }]
      }));
    if (contents.length === 0) {
      return json({ error: { message: "A user message is required" } }, 400);
    }

    const model = (env.GEMINI_MODEL || GEMINI_MODEL_DEFAULT).trim();
    const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    let upstream;
    try {
      upstream = await fetch(endpoint, {
        method: "POST",
        headers: {
          "x-goog-api-key": env.GEMINI_API_KEY,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          ...(systemText ? { systemInstruction: { parts: [{ text: systemText }] } } : {}),
          contents,
          generationConfig: { maxOutputTokens: 2048, temperature: 0.6 }
        })
      });
    } catch {
      return json({ error: { message: "Could not reach Google Gemini" } }, 502);
    }

    const responseText = await upstream.text();
    if (!upstream.ok) {
      let providerMessage = "Google Gemini returned an error";
      try { providerMessage = JSON.parse(responseText)?.error?.message || providerMessage; } catch {}
      const status = upstream.status === 429 ? 429 : (upstream.status === 401 || upstream.status === 403 ? 503 : 502);
      return json({ error: { message: status === 429 ? "Gemini free-tier usage limit reached. Please try again later." : providerMessage } }, status);
    }
    let data;
    try { data = JSON.parse(responseText); }
    catch { return json({ error: { message: "Google Gemini returned an invalid response" } }, 502); }
    const content = (data?.candidates?.[0]?.content?.parts || [])
      .map(part => typeof part.text === "string" ? part.text : "")
      .join("");
    if (!content.trim()) {
      return json({ error: { message: "Google Gemini returned an empty response" } }, 502);
    }
    // Preserve the OpenAI-compatible response shape expected by the Android app.
    return json({
      id: data.responseId || "molysai-gemini",
      object: "chat.completion",
      choices: [{ index: 0, message: { role: "assistant", content }, finish_reason: "stop" }]
    });
  }
};
