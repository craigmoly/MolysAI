package com.example.tools

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Private sandboxed file workspace shared by the built-in Text Editor and Terminal.
 * Every resolved path is canonicalized and verified to remain strictly inside [rootDir]
 * so path traversal (e.g. "../") or escaping symlinks are always rejected.
 */
class WorkspaceStore(context: Context) {

    val rootDir: File = File(context.applicationContext.filesDir, "molys_workspace").apply {
        if (!exists()) mkdirs()
        // Seed a single welcoming README only when the workspace is completely empty.
        val children = listFiles()
        if (children.isNullOrEmpty()) {
            runCatching {
                File(this, DEFAULT_FILE_NAME).writeText(
                    "# MolysAI Workspace\n\n" +
                        "Files here are shared between the Text Editor and Terminal.\n" +
                        "Try running `ls`, `cat notes.txt`, or `help` in the Terminal.\n"
                )
            }
        }
    }

    val rootCanonicalPath: String
        get() = rootDir.canonicalPath

    fun resolveSafe(cwd: File, rawPath: String): File? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return cwd.canonicalFile.takeIf { isInsideRoot(it) }
        val base = when {
            trimmed == "~" -> rootDir
            trimmed.startsWith("~/") -> File(rootDir, trimmed.removePrefix("~/"))
            trimmed.startsWith("/") -> File(rootDir, trimmed.removePrefix("/"))
            else -> File(cwd, trimmed)
        }
        val canonical = runCatching { base.canonicalFile }.getOrNull() ?: return null
        return canonical.takeIf { isInsideRoot(it) }
    }

    fun isInsideRoot(file: File): Boolean {
        val rootPath = rootCanonicalPath
        val targetPath = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
    }

    fun relativePath(file: File): String {
        val rootPath = rootCanonicalPath
        val targetPath = runCatching { file.canonicalPath }.getOrNull() ?: return ""
        if (targetPath == rootPath) return ""
        return targetPath.removePrefix(rootPath + File.separator).replace(File.separatorChar, '/')
    }

    fun displayPromptPath(cwd: File): String {
        val rel = relativePath(cwd)
        return if (rel.isEmpty()) "~" else "~/$rel"
    }

    fun listAllFiles(): List<File> {
        val out = mutableListOf<File>()
        fun walk(dir: File, depth: Int) {
            if (depth > 8 || out.size >= MAX_LIST_ENTRIES) return
            val entries = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return
            for (entry in entries) {
                if (!isInsideRoot(entry)) continue
                if (entry.isDirectory) {
                    walk(entry, depth + 1)
                } else {
                    out.add(entry)
                }
            }
        }
        walk(rootDir, 0)
        return out
    }

    fun readText(file: File): Result<String> = runCatching {
        if (!isInsideRoot(file)) throw SecurityException("Access denied outside workspace.")
        if (!file.exists() || !file.isFile) throw IOException("File not found.")
        if (file.length() > MAX_FILE_BYTES) throw IOException("File exceeds 2 MB editor limit.")
        file.readText(Charsets.UTF_8)
    }

    fun writeText(file: File, content: String): Result<Unit> = runCatching {
        if (!isInsideRoot(file)) throw SecurityException("Access denied outside workspace.")
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) throw IOException("Content exceeds 2 MB workspace limit.")
        file.parentFile?.let { parent ->
            if (!isInsideRoot(parent)) throw SecurityException("Access denied outside workspace.")
            if (!parent.exists()) parent.mkdirs()
        }
        file.writeBytes(bytes)
    }

    fun appendText(file: File, content: String): Result<Unit> = runCatching {
        if (!isInsideRoot(file)) throw SecurityException("Access denied outside workspace.")
        val existing = if (file.exists() && file.isFile) file.readText(Charsets.UTF_8) else ""
        writeText(file, existing + content).getOrThrow()
    }

    fun deletePath(target: File, recursive: Boolean): Result<Unit> = runCatching {
        if (!isInsideRoot(target) || target.canonicalPath == rootCanonicalPath) {
            throw SecurityException("Cannot delete workspace root or outside path.")
        }
        if (!target.exists()) throw IOException("Path not found.")
        if (target.isDirectory && !recursive) {
            val empty = target.listFiles().isNullOrEmpty()
            if (!empty) throw IOException("Directory is not empty. Use rm -r.")
        }
        val ok = if (recursive) target.deleteRecursively() else target.delete()
        if (!ok) throw IOException("Could not delete ${target.name}.")
    }

    fun workspaceStats(): Pair<Int, Long> {
        val files = listAllFiles()
        val totalBytes = files.sumOf { it.length() }
        return files.size to totalBytes
    }

    fun sanitizeFileName(raw: String): String? {
        val clean = raw.trim().replace('\\', '/').trim('/')
        if (clean.isEmpty() || clean.contains("..")) return null
        val target = resolveSafe(rootDir, clean) ?: return null
        if (target.canonicalPath == rootCanonicalPath) return null
        return relativePath(target).takeIf { it.isNotEmpty() }
    }

    companion object {
        const val DEFAULT_FILE_NAME = "notes.txt"
        const val MAX_FILE_BYTES = 2 * 1024 * 1024
        private const val MAX_LIST_ENTRIES = 500
    }
}
