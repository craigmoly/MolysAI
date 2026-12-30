"use strict";

const http = require("node:http");
const fs = require("node:fs");
const fsp = require("node:fs/promises");
const path = require("node:path");
const crypto = require("node:crypto");
const { spawn } = require("node:child_process");

const PORT = Number.parseInt(process.env.PORT || "8787", 10) || 8787;
const HOST = process.env.HOST || "0.0.0.0";
const WORK_DIR = path.resolve(process.env.WORK_DIR || "/var/lib/molys-builds");
const RUNNER_TOKEN = (process.env.BUILD_RUNNER_TOKEN || "").trim();
const MAX_UPLOAD_BYTES = Number.parseInt(process.env.MAX_UPLOAD_BYTES || String(100 * 1024 * 1024), 10);
const MAX_JSON_BYTES = 64 * 1024;
const BUILD_TIMEOUT_MS = Number.parseInt(process.env.BUILD_TIMEOUT_MS || String(20 * 60 * 1000), 10);
const MAX_LOG_CHARS = 2 * 1024 * 1024;
const MAX_JOBS_RETAINED = 10;

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const SAFE_NAME_RE = /^[A-Za-z0-9._-]{1,100}$/;
const SAFE_BRANCH_RE = /^(?!-)(?!.*\.\.)(?!.*[\s~^:?*\[\\])[A-Za-z0-9._/-]{1,120}$/;

/** @type {Map<string, object>} */
const jobs = new Map();
/** @type {Map<string, import("node:child_process").ChildProcess>} */
const activeProcs = new Map();
let activeJobId = null;

function ensureInside(baseDir, targetPath) {
  const resolvedBase = path.resolve(baseDir);
  const resolvedTarget = path.resolve(targetPath);
  if (resolvedTarget !== resolvedBase && !resolvedTarget.startsWith(resolvedBase + path.sep)) {
    throw new Error("Path escapes workspace directory.");
  }
  return resolvedTarget;
}

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
    "X-Content-Type-Options": "nosniff",
    "Cache-Control": "no-store",
  });
  res.end(body);
}

function checkAuth(req, res) {
  if (!RUNNER_TOKEN) {
    sendJson(res, 503, {
      error: "BUILD_RUNNER_TOKEN is not configured on the build server.",
    });
    return false;
  }
  const header = req.headers.authorization || "";
  const match = header.match(/^Bearer\s+(.+)$/i);
  if (!match) {
    sendJson(res, 401, { error: "Missing Bearer token." });
    return false;
  }
  const supplied = Buffer.from(match[1].trim(), "utf8");
  const expected = Buffer.from(RUNNER_TOKEN, "utf8");
  if (supplied.length !== expected.length || !crypto.timingSafeEqual(supplied, expected)) {
    sendJson(res, 403, { error: "Invalid build runner token." });
    return false;
  }
  return true;
}

function readBodyBuffer(req, maxBytes) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        req.destroy();
        reject(Object.assign(new Error(`Request body exceeds ${maxBytes} bytes.`), { status: 413 }));
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks)));
    req.on("error", reject);
  });
}

function parseGitHubRepoUrl(rawUrl) {
  if (typeof rawUrl !== "string") throw new Error("repoUrl is required.");
  let parsed;
  try {
    parsed = new URL(rawUrl.trim());
  } catch {
    throw new Error("Invalid repository URL.");
  }
  if (parsed.protocol !== "https:" || parsed.hostname.toLowerCase() !== "github.com") {
    throw new Error("Only https://github.com/<owner>/<repo> URLs are allowed.");
  }
  if (parsed.username || parsed.password || parsed.port) {
    throw new Error("Repository URL must not contain credentials or custom ports.");
  }
  const parts = parsed.pathname.split("/").filter(Boolean);
  if (parts.length !== 2) {
    throw new Error("Repository URL must point to github.com/<owner>/<repo>.");
  }
  const owner = parts[0];
  const repo = parts[1].replace(/\.git$/i, "");
  if (!SAFE_NAME_RE.test(owner) || !SAFE_NAME_RE.test(repo)) {
    throw new Error("Repository owner or name contains unsupported characters.");
  }
  return {
    owner,
    repo,
    cloneUrl: `https://github.com/${owner}/${repo}.git`,
    displayName: `${owner}/${repo}`,
  };
}

function sanitizeBranch(rawBranch) {
  const value = typeof rawBranch === "string" && rawBranch.trim() ? rawBranch.trim() : "main";
  if (!SAFE_BRANCH_RE.test(value) || value.endsWith("/") || value.endsWith(".lock")) {
    throw new Error("Invalid branch name.");
  }
  return value;
}

function sanitizeVariant(rawVariant) {
  const value = String(rawVariant || "debug").trim().toLowerCase();
  if (value !== "debug" && value !== "release") {
    throw new Error("Variant must be 'debug' or 'release'.");
  }
  return value;
}

function redactSecrets(text, secret) {
  if (!text) return "";
  let out = String(text);
  if (secret && secret.length >= 6) {
    out = out.split(secret).join("[REDACTED]");
  }
  if (RUNNER_TOKEN && RUNNER_TOKEN.length >= 6) {
    out = out.split(RUNNER_TOKEN).join("[REDACTED]");
  }
  return out;
}

function appendLog(job, chunk, secretToRedact) {
  const clean = redactSecrets(chunk, secretToRedact);
  if (!clean) return;
  job.logs += clean;
  if (job.logs.length > MAX_LOG_CHARS) {
    job.logs = job.logs.slice(job.logs.length - MAX_LOG_CHARS);
  }
}

function serializeJob(job) {
  return {
    id: job.id,
    source: job.source,
    repo: job.repo,
    branch: job.branch,
    variant: job.variant,
    status: job.status,
    phase: job.phase,
    createdAt: job.createdAt,
    startedAt: job.startedAt,
    finishedAt: job.finishedAt,
    error: job.error,
    apkName: job.apkName,
    apkSize: job.apkSize,
    apkSha256: job.apkSha256,
    logLength: job.logs.length,
  };
}

async function pruneOldJobs() {
  const ordered = Array.from(jobs.values()).sort((a, b) => b.createdAt.localeCompare(a.createdAt));
  for (const job of ordered.slice(MAX_JOBS_RETAINED)) {
    if (job.id === activeJobId) continue;
    jobs.delete(job.id);
    if (job.dir) {
      await fsp.rm(job.dir, { recursive: true, force: true }).catch(() => {});
    }
  }
}

function runProcess(job, command, args, options, secretToRedact) {
  return new Promise((resolve, reject) => {
    if (job.cancelled) {
      reject(new Error("Build cancelled."));
      return;
    }
    const child = spawn(command, args, {
      cwd: options.cwd,
      env: options.env || process.env,
      shell: false,
      stdio: ["ignore", "pipe", "pipe"],
    });
    activeProcs.set(job.id, child);

    const timer = setTimeout(() => {
      appendLog(job, `\n[molys-runner] Timed out after ${Math.round(BUILD_TIMEOUT_MS / 1000)}s.\n`, secretToRedact);
      child.kill("SIGKILL");
    }, options.timeoutMs || BUILD_TIMEOUT_MS);

    child.stdout.on("data", (d) => appendLog(job, d.toString("utf8"), secretToRedact));
    child.stderr.on("data", (d) => appendLog(job, d.toString("utf8"), secretToRedact));
    child.on("error", (err) => {
      clearTimeout(timer);
      activeProcs.delete(job.id);
      reject(err);
    });
    child.on("close", (code, signal) => {
      clearTimeout(timer);
      activeProcs.delete(job.id);
      if (job.cancelled) {
        reject(new Error("Build cancelled."));
      } else if (code === 0) {
        resolve();
      } else {
        reject(new Error(`${command} exited with ${code !== null ? `code ${code}` : `signal ${signal}`}`));
      }
    });
  });
}

async function extractZipSafely(job, zipPath, destDir) {
  const pyScript = [
    "import os, sys, zipfile, stat",
    "zip_path, dest = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2])",
    "os.makedirs(dest, exist_ok=True)",
    "total = 0",
    "max_total = 600 * 1024 * 1024",
    "with zipfile.ZipFile(zip_path, 'r') as zf:",
    "    for info in zf.infolist():",
    "        mode = info.external_attr >> 16",
    "        if stat.S_ISLNK(mode):",
    "            continue",
    "        name = info.filename.replace('\\\\', '/').lstrip('/')",
    "        if not name or '..' in name.split('/'):",
    "            raise ValueError(f'Blocked unsafe archive entry: {info.filename}')",
    "        target = os.path.abspath(os.path.join(dest, name))",
    "        if target != dest and not target.startswith(dest + os.sep):",
    "            raise ValueError(f'Blocked path traversal: {info.filename}')",
    "        if info.is_dir():",
    "            os.makedirs(target, exist_ok=True)",
    "        else:",
    "            total += info.file_size",
    "            if total > max_total:",
    "                raise ValueError('Archive exceeds extracted size limit.')",
    "            os.makedirs(os.path.dirname(target), exist_ok=True)",
    "            with zf.open(info, 'r') as src, open(target, 'wb') as out:",
    "                while True:",
    "                    chunk = src.read(65536)",
    "                    if not chunk: break",
    "                    out.write(chunk)",
  ].join("\n");
  await runProcess(job, "python3", ["-c", pyScript, zipPath, destDir], { cwd: destDir, timeoutMs: 120_000 });
}

async function resolveProjectRoot(workspaceDir) {
  const hasGradleHere = (dir) =>
    fs.existsSync(path.join(dir, "gradlew")) ||
    fs.existsSync(path.join(dir, "settings.gradle.kts")) ||
    fs.existsSync(path.join(dir, "settings.gradle"));

  if (hasGradleHere(workspaceDir)) return workspaceDir;
  const entries = await fsp.readdir(workspaceDir, { withFileTypes: true });
  const dirs = entries.filter((e) => e.isDirectory() && !e.name.startsWith("."));
  if (dirs.length === 1) {
    const nested = path.join(workspaceDir, dirs[0].name);
    if (hasGradleHere(nested)) return nested;
  }
  return workspaceDir;
}

async function findBuiltApk(projectRoot, variant) {
  const apkRoots = [
    path.join(projectRoot, "app", "build", "outputs", "apk", variant),
    path.join(projectRoot, "app", "build", "outputs", "apk"),
    projectRoot,
  ];
  const candidates = [];

  async function walk(dir, depth) {
    if (depth > 6) return;
    let items = [];
    try {
      items = await fsp.readdir(dir, { withFileTypes: true });
    } catch {
      return;
    }
    for (const item of items) {
      if (item.name === ".gradle" || item.name === ".git") continue;
      const full = path.join(dir, item.name);
      if (item.isDirectory()) {
        await walk(full, depth + 1);
      } else if (item.isFile() && item.name.toLowerCase().endsWith(".apk")) {
        const st = await fsp.stat(full);
        candidates.push({ path: full, name: item.name, size: st.size, mtime: st.mtimeMs });
      }
    }
  }

  for (const root of apkRoots) {
    if (fs.existsSync(root)) {
      await walk(root, 0);
      if (candidates.length > 0) break;
    }
  }

  if (candidates.length === 0) return null;
  candidates.sort((a, b) => b.mtime - a.mtime);
  return candidates[0];
}

async function sha256File(filePath) {
  const hash = crypto.createHash("sha256");
  await new Promise((resolve, reject) => {
    const stream = fs.createReadStream(filePath);
    stream.on("data", (chunk) => hash.update(chunk));
    stream.on("end", resolve);
    stream.on("error", reject);
  });
  return hash.digest("hex");
}

async function executeBuildJob(job, options) {
  activeJobId = job.id;
  job.status = "running";
  job.startedAt = new Date().toISOString();
  const srcDir = ensureInside(job.dir, path.join(job.dir, "src"));
  const outDir = ensureInside(job.dir, path.join(job.dir, "out"));
  const ghToken = options.githubToken || "";

  try {
    await fsp.mkdir(srcDir, { recursive: true });
    await fsp.mkdir(outDir, { recursive: true });

    if (options.kind === "clone") {
      job.phase = "cloning";
      appendLog(job, `[molys-runner] Cloning ${job.repo} (branch: ${job.branch})...\n`, ghToken);
      const cloneArgs = ["clone", "--depth", "1", "--branch", job.branch, "--single-branch"];
      const env = { ...process.env, GIT_TERMINAL_PROMPT: "0" };
      if (ghToken) {
        const basic = Buffer.from(`x-access-token:${ghToken}`, "utf8").toString("base64");
        env.GIT_CONFIG_COUNT = "1";
        env.GIT_CONFIG_KEY_0 = "http.https://github.com/.extraheader";
        env.GIT_CONFIG_VALUE_0 = `AUTHORIZATION: basic ${basic}`;
      }
      cloneArgs.push("--", options.cloneUrl, srcDir);
      await runProcess(job, "git", cloneArgs, { cwd: job.dir, env, timeoutMs: 300_000 }, ghToken);
    } else if (options.kind === "upload") {
      job.phase = "extracting";
      appendLog(job, `[molys-runner] Extracting uploaded workspace for ${job.repo}...\n`, ghToken);
      await extractZipSafely(job, options.zipPath, srcDir);
      await fsp.rm(options.zipPath, { force: true }).catch(() => {});
    }

    const projectRoot = await resolveProjectRoot(srcDir);
    const gradlewPath = path.join(projectRoot, "gradlew");
    if (!fs.existsSync(gradlewPath)) {
      throw new Error("No gradlew script found at the root of this project.");
    }
    await fsp.chmod(gradlewPath, 0o755);

    job.phase = "building";
    const task = job.variant === "release" ? ":app:assembleRelease" : ":app:assembleDebug";
    appendLog(job, `[molys-runner] Running ./gradlew ${task} --no-daemon --stacktrace\n`, ghToken);

    const gradleEnv = {
      ...process.env,
      ANDROID_HOME: process.env.ANDROID_HOME || "/opt/android-sdk",
      ANDROID_SDK_ROOT: process.env.ANDROID_SDK_ROOT || "/opt/android-sdk",
      GRADLE_USER_HOME: process.env.GRADLE_USER_HOME || "/var/cache/gradle",
    };

    await runProcess(
      job,
      "./gradlew",
      [task, "--no-daemon", "--stacktrace"],
      { cwd: projectRoot, env: gradleEnv, timeoutMs: BUILD_TIMEOUT_MS },
      ghToken
    );

    job.phase = "collecting";
    const apk = await findBuiltApk(projectRoot, job.variant);
    if (!apk) {
      throw new Error(`Build finished, but no .apk file was found for variant '${job.variant}'.`);
    }

    const safeApkName = path.basename(apk.name).replace(/[^A-Za-z0-9._-]/g, "_");
    const destApk = ensureInside(outDir, path.join(outDir, safeApkName));
    await fsp.copyFile(apk.path, destApk);
    const stat = await fsp.stat(destApk);
    const digest = await sha256File(destApk);

    job.apkPath = destApk;
    job.apkName = safeApkName;
    job.apkSize = stat.size;
    job.apkSha256 = digest;
    job.status = "succeeded";
    job.phase = "done";
    job.finishedAt = new Date().toISOString();
    appendLog(
      job,
      `\n[molys-runner] APK ready: ${safeApkName} (${(stat.size / (1024 * 1024)).toFixed(2)} MB)\n`,
      ghToken
    );
  } catch (err) {
    job.status = job.cancelled ? "cancelled" : "failed";
    job.phase = job.cancelled ? "cancelled" : "failed";
    job.error = redactSecrets(err && err.message ? err.message : String(err), ghToken);
    job.finishedAt = new Date().toISOString();
    appendLog(job, `\n[molys-runner] ${job.status.toUpperCase()}: ${job.error}\n`, ghToken);
  } finally {
    // Free source workspace after completion while keeping the built APK in out/
    await fsp.rm(srcDir, { recursive: true, force: true }).catch(() => {});
    if (options.zipPath) {
      await fsp.rm(options.zipPath, { force: true }).catch(() => {});
    }
    activeJobId = null;
    await pruneOldJobs();
  }
}

async function handleRequest(req, res) {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  const pathname = url.pathname;

  if (pathname === "/health" && req.method === "GET") {
    sendJson(res, 200, {
      ok: true,
      service: "molysai-build-runner",
      jdk: "21",
      sdk: "android-36",
      authConfigured: Boolean(RUNNER_TOKEN),
      busy: activeJobId !== null,
      activeJobId,
    });
    return;
  }

  if (!checkAuth(req, res)) return;

  if (pathname === "/v1/jobs" && req.method === "GET") {
    const list = Array.from(jobs.values())
      .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
      .map(serializeJob);
    sendJson(res, 200, { jobs: list });
    return;
  }

  if (pathname === "/v1/builds" && req.method === "POST") {
    if (activeJobId) {
      sendJson(res, 409, { error: "Another build is already running. Wait for it to finish or cancel it first." });
      return;
    }
    let body;
    try {
      const raw = await readBodyBuffer(req, MAX_JSON_BYTES);
      body = JSON.parse(raw.toString("utf8") || "{}");
    } catch (err) {
      sendJson(res, err.status || 400, { error: err.message || "Invalid JSON body." });
      return;
    }

    let parsedRepo;
    let branch;
    let variant;
    try {
      parsedRepo = parseGitHubRepoUrl(body.repoUrl);
      branch = sanitizeBranch(body.branch);
      variant = sanitizeVariant(body.variant);
    } catch (err) {
      sendJson(res, 400, { error: err.message });
      return;
    }

    const githubToken = typeof req.headers["x-github-token"] === "string"
      ? req.headers["x-github-token"].trim()
      : "";

    const id = crypto.randomUUID();
    const jobDir = ensureInside(WORK_DIR, path.join(WORK_DIR, id));
    const job = {
      id,
      source: "repo",
      repo: parsedRepo.displayName,
      branch,
      variant,
      status: "queued",
      phase: "queued",
      createdAt: new Date().toISOString(),
      startedAt: null,
      finishedAt: null,
      error: null,
      apkPath: null,
      apkName: null,
      apkSize: 0,
      apkSha256: null,
      dir: jobDir,
      logs: "",
      cancelled: false,
    };
    jobs.set(id, job);
    sendJson(res, 202, { job: serializeJob(job) });
    void executeBuildJob(job, { kind: "clone", cloneUrl: parsedRepo.cloneUrl, githubToken });
    return;
  }

  if (pathname === "/v1/builds/upload" && req.method === "POST") {
    if (activeJobId) {
      sendJson(res, 409, { error: "Another build is already running. Wait for it to finish or cancel it first." });
      return;
    }
    const rawName = url.searchParams.get("name") || "local-workspace";
    const safeName = rawName.replace(/[^A-Za-z0-9._-]/g, "_").slice(0, 80) || "local-workspace";
    let branch;
    let variant;
    try {
      branch = sanitizeBranch(url.searchParams.get("branch") || "local");
      variant = sanitizeVariant(url.searchParams.get("variant") || "debug");
    } catch (err) {
      sendJson(res, 400, { error: err.message });
      return;
    }

    let zipBuffer;
    try {
      zipBuffer = await readBodyBuffer(req, MAX_UPLOAD_BYTES);
    } catch (err) {
      sendJson(res, err.status || 400, { error: err.message || "Failed reading workspace upload." });
      return;
    }
    if (zipBuffer.length < 22) {
      sendJson(res, 400, { error: "Uploaded archive is empty or invalid." });
      return;
    }

    const id = crypto.randomUUID();
    const jobDir = ensureInside(WORK_DIR, path.join(WORK_DIR, id));
    await fsp.mkdir(jobDir, { recursive: true });
    const zipPath = ensureInside(jobDir, path.join(jobDir, "workspace.zip"));
    await fsp.writeFile(zipPath, zipBuffer);

    const job = {
      id,
      source: "upload",
      repo: safeName,
      branch,
      variant,
      status: "queued",
      phase: "queued",
      createdAt: new Date().toISOString(),
      startedAt: null,
      finishedAt: null,
      error: null,
      apkPath: null,
      apkName: null,
      apkSize: 0,
      apkSha256: null,
      dir: jobDir,
      logs: "",
      cancelled: false,
    };
    jobs.set(id, job);
    sendJson(res, 202, { job: serializeJob(job) });
    void executeBuildJob(job, { kind: "upload", zipPath });
    return;
  }

  const jobMatch = pathname.match(/^\/v1\/jobs\/([^/]+)(?:\/(logs|cancel|apk))?$/);
  if (jobMatch) {
    const jobId = jobMatch[1];
    const sub = jobMatch[2] || "";
    if (!UUID_RE.test(jobId)) {
      sendJson(res, 400, { error: "Invalid job ID." });
      return;
    }
    const job = jobs.get(jobId);
    if (!job) {
      sendJson(res, 404, { error: "Build job not found." });
      return;
    }

    if (!sub && req.method === "GET") {
      sendJson(res, 200, { job: serializeJob(job) });
      return;
    }

    if (sub === "logs" && req.method === "GET") {
      const offsetRaw = Number.parseInt(url.searchParams.get("offset") || "0", 10);
      const offset = Number.isFinite(offsetRaw) && offsetRaw >= 0 ? Math.min(offsetRaw, job.logs.length) : 0;
      sendJson(res, 200, {
        id: job.id,
        status: job.status,
        phase: job.phase,
        offset,
        nextOffset: job.logs.length,
        chunk: job.logs.slice(offset),
      });
      return;
    }

    if (sub === "cancel" && req.method === "POST") {
      if (job.status === "succeeded" || job.status === "failed" || job.status === "cancelled") {
        sendJson(res, 200, { job: serializeJob(job) });
        return;
      }
      job.cancelled = true;
      const proc = activeProcs.get(job.id);
      if (proc) {
        proc.kill("SIGTERM");
        setTimeout(() => proc.kill("SIGKILL"), 4000).unref();
      }
      sendJson(res, 200, { job: serializeJob(job) });
      return;
    }

    if (sub === "apk" && req.method === "GET") {
      if (job.status !== "succeeded" || !job.apkPath || !fs.existsSync(job.apkPath)) {
        sendJson(res, 404, { error: "APK is not available for this job." });
        return;
      }
      const resolved = ensureInside(job.dir, job.apkPath);
      const stat = await fsp.stat(resolved);
      res.writeHead(200, {
        "Content-Type": "application/vnd.android.package-archive",
        "Content-Length": stat.size,
        "Content-Disposition": `attachment; filename="${job.apkName}"`,
        "X-Content-Type-Options": "nosniff",
        "Cache-Control": "no-store",
      });
      fs.createReadStream(resolved).pipe(res);
      return;
    }
  }

  sendJson(res, 404, { error: "Not found." });
}

fs.mkdirSync(WORK_DIR, { recursive: true });
const server = http.createServer((req, res) => {
  handleRequest(req, res).catch((err) => {
    if (!res.headersSent) {
      sendJson(res, 500, { error: err && err.message ? err.message : "Internal server error." });
    } else {
      res.end();
    }
  });
});

server.listen(PORT, HOST, () => {
  console.log(`[molys-runner] Listening on http://${HOST}:${PORT}`);
  if (!RUNNER_TOKEN) {
    console.warn("[molys-runner] WARNING: BUILD_RUNNER_TOKEN is empty; protected routes will return 503 until set.");
  }
});
