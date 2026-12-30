package com.example.buildstudio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class LocalWorkspaceMeta(
    val id: String,
    val owner: String,
    val repo: String,
    val fullName: String,
    val branch: String,
    val clonedAt: Long,
    val fileCount: Int,
    val sizeBytes: Long,
    val hasGradlew: Boolean
)

data class LocalWorkspaceEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

class LocalWorkspaceManager(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val workspacesRoot: File
        get() = File(context.filesDir, "molys_workspaces").also { it.mkdirs() }

    private fun workspaceDirFor(id: String): File {
        val safeId = id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(workspacesRoot, safeId)
        ensureInside(workspacesRoot, dir)
        return dir
    }

    private fun filesDirFor(id: String): File = File(workspaceDirFor(id), "src")

    private fun metaFileFor(id: String): File = File(workspaceDirFor(id), "workspace.json")

    private fun ensureInside(base: File, target: File): File {
        val baseCanon = base.canonicalPath
        val targetCanon = target.canonicalPath
        if (targetCanon != baseCanon && !targetCanon.startsWith(baseCanon + File.separator)) {
            throw SecurityException("Blocked path outside local workspace.")
        }
        return target
    }

    suspend fun listWorkspaces(): List<LocalWorkspaceMeta> = withContext(Dispatchers.IO) {
        val dirs = workspacesRoot.listFiles { f -> f.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val metaFile = File(dir, "workspace.json")
            if (!metaFile.exists()) return@mapNotNull null
            runCatching { json.decodeFromString<LocalWorkspaceMeta>(metaFile.readText()) }.getOrNull()
        }.sortedByDescending { it.clonedAt }
    }

    /**
     * Downloads a GitHub repository archive directly into MolysAI's private storage
     * with zip-slip path validation and symlink/size safeguards.
     */
    suspend fun cloneGitHubRepo(
        owner: String,
        repo: String,
        branch: String = "main",
        onProgress: (String) -> Unit = {}
    ): LocalWorkspaceMeta = withContext(Dispatchers.IO) {
        val cleanOwner = owner.trim()
        val cleanRepo = repo.trim().removeSuffix(".git")
        val cleanBranch = branch.trim().ifBlank { "main" }
        require(SAFE_NAME_RE.matches(cleanOwner) && SAFE_NAME_RE.matches(cleanRepo)) {
            "Enter a valid GitHub repository like owner/repo."
        }
        require(SAFE_BRANCH_RE.matches(cleanBranch)) {
            "Enter a valid branch name."
        }

        val id = "${cleanOwner}__${cleanRepo}"
        val rootDir = workspaceDirFor(id)
        val tmpZip = File(context.cacheDir, "clone_${id}_${System.currentTimeMillis()}.zip")
        val tmpSrc = File(rootDir, "src_tmp")
        val finalSrc = File(rootDir, "src")

        try {
            rootDir.mkdirs()
            onProgress("Downloading $cleanOwner/$cleanRepo ($cleanBranch)…")
            val archiveUrl = "https://api.github.com/repos/$cleanOwner/$cleanRepo/zipball/$cleanBranch"
            val req = Request.Builder()
                .url(archiveUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MolysAI-BuildStudio/1.0")
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        404 -> "Repository or branch not found (private repos require your Build Server token)."
                        403 -> "GitHub rate limit reached. Try again shortly."
                        else -> "GitHub returned HTTP ${resp.code}."
                    }
                    throw IllegalStateException(hint)
                }
                val body = resp.body ?: throw IllegalStateException("Empty archive response.")
                var totalRead = 0L
                BufferedInputStream(body.byteStream()).use { input ->
                    FileOutputStream(tmpZip).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            totalRead += n
                            if (totalRead > MAX_DOWNLOAD_BYTES) {
                                throw IllegalStateException("Repository archive exceeds 80 MB limit.")
                            }
                            out.write(buf, 0, n)
                        }
                    }
                }
            }

            onProgress("Extracting files locally…")
            if (tmpSrc.exists()) tmpSrc.deleteRecursively()
            tmpSrc.mkdirs()
            extractZipStrippingTopDir(tmpZip, tmpSrc)

            if (finalSrc.exists()) finalSrc.deleteRecursively()
            if (!tmpSrc.renameTo(finalSrc)) {
                tmpSrc.copyRecursively(finalSrc, overwrite = true)
                tmpSrc.deleteRecursively()
            }

            var fileCount = 0
            var totalBytes = 0L
            finalSrc.walkTopDown().forEach { f ->
                if (f.isFile) {
                    fileCount++
                    totalBytes += f.length()
                }
            }

            val meta = LocalWorkspaceMeta(
                id = id,
                owner = cleanOwner,
                repo = cleanRepo,
                fullName = "$cleanOwner/$cleanRepo",
                branch = cleanBranch,
                clonedAt = System.currentTimeMillis(),
                fileCount = fileCount,
                sizeBytes = totalBytes,
                hasGradlew = File(finalSrc, "gradlew").exists() ||
                    File(finalSrc, "settings.gradle.kts").exists() ||
                    File(finalSrc, "settings.gradle").exists()
            )
            metaFileFor(id).writeText(json.encodeToString(meta))
            meta
        } finally {
            tmpZip.delete()
            if (tmpSrc.exists()) tmpSrc.deleteRecursively()
        }
    }

    private fun extractZipStrippingTopDir(zipFile: File, destDir: File) {
        var totalExtracted = 0L
        var entryCount = 0
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IllegalStateException("Archive has too many files.")
                }
                val rawName = entry.name.replace('\\', '/').trimStart('/')
                // GitHub zipball wraps everything inside "<owner>-<repo>-<sha>/"
                val stripped = rawName.substringAfter('/', missingDelimiterValue = "")
                if (stripped.isNotBlank()) {
                    val parts = stripped.split('/')
                    if (parts.any { it == ".." }) {
                        throw SecurityException("Blocked unsafe path in archive: $rawName")
                    }
                    val target = ensureInside(destDir, File(destDir, stripped))
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(target)).use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                totalExtracted += n
                                if (totalExtracted > MAX_EXTRACTED_BYTES) {
                                    throw IllegalStateException("Extracted repository exceeds 250 MB limit.")
                                }
                                out.write(buf, 0, n)
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    suspend fun listDirectory(workspaceId: String, relativePath: String = ""): List<LocalWorkspaceEntry> =
        withContext(Dispatchers.IO) {
            val base = filesDirFor(workspaceId)
            if (!base.exists()) return@withContext emptyList()
            val cleanRel = relativePath.trim().trimStart('/').replace('\\', '/')
            val target = if (cleanRel.isEmpty()) base else ensureInside(base, File(base, cleanRel))
            if (!target.exists() || !target.isDirectory) return@withContext emptyList()
            val children = target.listFiles() ?: return@withContext emptyList()
            children
                .map { f ->
                    val rel = f.relativeTo(base).path.replace(File.separatorChar, '/')
                    LocalWorkspaceEntry(
                        name = f.name,
                        relativePath = rel,
                        isDirectory = f.isDirectory,
                        sizeBytes = if (f.isFile) f.length() else 0L
                    )
                }
                .sortedWith(compareByDescending<LocalWorkspaceEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }

    suspend fun readTextFile(workspaceId: String, relativePath: String): String = withContext(Dispatchers.IO) {
        val base = filesDirFor(workspaceId)
        val file = ensureInside(base, File(base, relativePath.trimStart('/')))
        if (!file.exists() || !file.isFile) throw IllegalArgumentException("File not found.")
        if (file.length() > MAX_EDITABLE_BYTES) {
            throw IllegalStateException("File is too large to edit on-device (${file.length() / 1024} KB).")
        }
        file.readText(Charsets.UTF_8)
    }

    suspend fun writeTextFile(workspaceId: String, relativePath: String, content: String) =
        withContext(Dispatchers.IO) {
            val base = filesDirFor(workspaceId)
            val file = ensureInside(base, File(base, relativePath.trimStart('/')))
            file.parentFile?.mkdirs()
            file.writeText(content, Charsets.UTF_8)
        }

    suspend fun deleteWorkspace(workspaceId: String) = withContext(Dispatchers.IO) {
        val dir = workspaceDirFor(workspaceId)
        if (dir.exists()) dir.deleteRecursively()
    }

    /**
     * Packs the locally cloned (and optionally edited) workspace into a zip ready
     * to upload straight to the MolysAI Build Server.
     */
    suspend fun packWorkspaceZip(workspaceId: String): File = withContext(Dispatchers.IO) {
        val base = filesDirFor(workspaceId)
        if (!base.exists()) throw IllegalStateException("Local workspace not found.")
        val outZip = File(context.cacheDir, "upload_${workspaceId}_${System.currentTimeMillis()}.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
            base.walkTopDown()
                .onEnter { dir ->
                    val n = dir.name
                    n != ".git" && n != ".gradle" && n != "build"
                }
                .forEach { file ->
                    if (file.isFile) {
                        val rel = file.relativeTo(base).path.replace(File.separatorChar, '/')
                        val entry = ZipEntry(rel)
                        zos.putNextEntry(entry)
                        FileInputStream(file).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
        }
        outZip
    }

    companion object {
        private val SAFE_NAME_RE = Regex("^[A-Za-z0-9._-]{1,100}$")
        private val SAFE_BRANCH_RE = Regex("^(?!-)(?!.*\\.\\.)(?!.*[\\s~^:?*\\[\\\\])[A-Za-z0-9._/-]{1,120}$")
        private const val MAX_DOWNLOAD_BYTES = 80L * 1024L * 1024L
        private const val MAX_EXTRACTED_BYTES = 250L * 1024L * 1024L
        private const val MAX_ZIP_ENTRIES = 20_000
        private const val MAX_EDITABLE_BYTES = 512L * 1024L

        fun parseOwnerRepo(input: String): Pair<String, String>? {
            val trimmed = input.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
            val parts = trimmed.split('/')
            if (parts.size != 2) return null
            val owner = parts[0].trim()
            val repo = parts[1].trim()
            if (!SAFE_NAME_RE.matches(owner) || !SAFE_NAME_RE.matches(repo)) return null
            return owner to repo
        }
    }
}
