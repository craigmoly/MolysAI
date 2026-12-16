const GROQ_URL = "https://api.groq.com/openai/v1/chat/completions";
const MODEL = "openai/gpt-oss-20b";
const MAX_BODY_BYTES = 256 * 1024;
const MAX_MESSAGES = 20;
const MAX_TEXT_LENGTH = 18000;
let cachedJwks = null;
let jwksExpiry = 0;

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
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
async function verifyFirebaseToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Invalid sign-in token");
  const header = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[0])));
  const claims = JSON.parse(new TextDecoder().decode(decodeBase64Url(parts[1])));
  if (header.alg !== "RS256" || !header.kid) throw new Error("Invalid token algorithm");
  const now = Math.floor(Date.now() / 1000);
  if (claims.iss !== `https://securetoken.google.com/${projectId}` ||
      claims.aud !== projectId || typeof claims.sub !== "string" || !claims.sub ||
      !Number.isFinite(claims.exp) || claims.exp <= now ||
      !Number.isFinite(claims.iat) || claims.iat > now + 60) {
    throw new Error("Invalid or expired sign-in token");
  }
  const jwks = await getJwks();
  const jwk = (jwks.keys || []).find(key => key.kid === header.kid);
  if (!jwk) {
    cachedJwks = null;
    jwksExpiry = 0;
    const refreshed = await getJwks();
    const retryKey = (refreshed.keys || []).find(key => key.kid === header.kid);
    if (!retryKey) throw new Error("Unknown sign-in key");
    return await verifySignature(parts, retryKey, claims);
  }
  await verifySignature(parts, jwk, claims);
  return claims;
}
async function verifySignature(parts, jwk, claims) {
  const key = await crypto.subtle.importKey(
    "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]
  );
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", key, decodeBase64Url(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
  if (!valid) throw new Error("Invalid sign-in signature");
  return claims;
}
async function checkLimit(kv, uidHash, bucket, limit, seconds) {
  const key = `rl:${bucket}:${uidHash}:${Math.floor(Date.now() / (seconds * 1000))}`;
  const current = Number(await kv.get(key) || "0");
  if (current >= limit) return false;
  await kv.put(key, String(current + 1), { expirationTtl: seconds * 2 });
  return true;
}
export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders() });
    const url = new URL(request.url);
    if (request.method !== "POST" || url.pathname !== "/v1/chat/completions") {
      return json({ error: { message: "Not found" } }, 404);
    }
    if (!env.GROQ_API_KEY || !env.FIREBASE_PROJECT_ID || !env.RATE_LIMITS) {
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
    try {
      rawBody = await request.text();
    } catch {
      return json({ error: { message: "Invalid request body" } }, 400);
    }
    if (new TextEncoder().encode(rawBody).byteLength > MAX_BODY_BYTES) {
      return json({ error: { message: "Request is too large" } }, 413);
    }
    let payload;
    try { payload = JSON.parse(rawBody); } catch { return json({ error: { message: "Invalid JSON" } }, 400); }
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
    let upstream;
    try {
      upstream = await fetch(GROQ_URL, {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.GROQ_API_KEY}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: MODEL,
          messages: payload.messages,
          max_completion_tokens: 4096,
          temperature: 0.6,
          stream: false
        })
      });
    } catch {
      return json({ error: { message: "Could not reach the AI provider" } }, 502);
    }
    const responseText = await upstream.text();
    if (!upstream.ok) {
      const status = upstream.status === 429 ? 429 : 502;
      return json({ error: { message: status === 429 ? "Groq free usage limit reached. Try again later." : "AI provider returned an error" } }, status);
    }
    let data;
    try { data = JSON.parse(responseText); } catch { return json({ error: { message: "AI provider returned an invalid response" } }, 502); }
    const content = data?.choices?.[0]?.message?.content;
    if (typeof content !== "string" || !content.trim()) {
      return json({ error: { message: "AI provider returned an empty response" } }, 502);
    }
    return json(data);
  }
};
