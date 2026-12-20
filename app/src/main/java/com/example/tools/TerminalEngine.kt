package com.example.tools

import android.os.Build
import android.os.SystemClock
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

sealed interface TerminalAction {
    data object Clear : TerminalAction
    data class OpenEditor(val relativePath: String?) : TerminalAction
    data class OpenBrowser(val url: String) : TerminalAction
}

data class TerminalResult(
    val output: String = "",
    val isError: Boolean = false,
    val action: TerminalAction? = null
)

/**
 * Sandboxed in-app terminal command engine.
 * Runs safe built-in filesystem, text, encoding, hashing, JSON, and calculator commands
 * scoped strictly to [WorkspaceStore.rootDir] without invoking OS shells or external binaries.
 */
class TerminalEngine(
    private val workspace: WorkspaceStore,
    private val appVersion: String
) {
    var cwd: File = workspace.rootDir
        private set

    private val history = mutableListOf<String>()

    fun prompt(): String = "molys@workspace:${workspace.displayPromptPath(cwd)}$"

    fun commandHistory(): List<String> = history.toList()

    fun complete(input: String): String {
        val lastSpace = input.lastIndexOf(' ')
        val prefix = if (lastSpace == -1) "" else input.substring(0, lastSpace + 1)
        val token = if (lastSpace == -1) input else input.substring(lastSpace + 1)
        if (lastSpace == -1) {
            val match = ALL_COMMANDS.firstOrNull { it.startsWith(token.lowercase(Locale.ROOT)) }
            return if (match != null) "$match " else input
        }
        val names = cwd.listFiles()?.map { it.name + if (it.isDirectory) "/" else "" }?.sorted().orEmpty()
        val match = names.firstOrNull { it.startsWith(token, ignoreCase = true) }
        return if (match != null) prefix + match else input
    }

    fun execute(rawInput: String): TerminalResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return TerminalResult()
        history.add(trimmed)
        if (history.size > 120) history.removeAt(0)

        // Handle simple output redirection: cmd > file or cmd >> file
        val (commandLine, redirectMode, redirectTarget) = splitRedirection(trimmed)
        val tokens = tokenize(commandLine)
        if (tokens.isEmpty()) return TerminalResult()

        val cmd = tokens[0].lowercase(Locale.ROOT)
        val args = tokens.drop(1)

        val result = when (cmd) {
            "help", "?" -> TerminalResult(HELP_TEXT)
            "clear", "cls" -> TerminalResult(action = TerminalAction.Clear)
            "pwd" -> TerminalResult(workspace.displayPromptPath(cwd))
            "ls", "dir" -> cmdLs(args)
            "cd" -> cmdCd(args)
            "mkdir" -> cmdMkdir(args)
            "touch" -> cmdTouch(args)
            "cat", "type" -> cmdCat(args)
            "head" -> cmdHeadTail(args, isHead = true)
            "tail" -> cmdHeadTail(args, isHead = false)
            "wc" -> cmdWc(args)
            "cp" -> cmdCp(args)
            "mv" -> cmdMv(args)
            "rm", "del" -> cmdRm(args)
            "find" -> cmdFind(args)
            "grep" -> cmdGrep(args)
            "sort" -> cmdSort(args)
            "uniq" -> cmdUniq(args)
            "tree" -> cmdTree()
            "echo" -> TerminalResult(args.joinToString(" "))
            "edit", "nano", "editor" -> cmdEdit(args)
            "open" -> cmdOpen(args)
            "history" -> TerminalResult(
                history.mapIndexed { i, h -> "${(i + 1).toString().padStart(3)}  $h" }.joinToString("\n")
            )
            "date" -> TerminalResult(SimpleDateFormat("EEE MMM d HH:mm:ss z yyyy", Locale.US).format(Date()))
            "cal" -> cmdCal()
            "whoami" -> TerminalResult("molys")
            "uname" -> TerminalResult("MolysAI Sandboxed Terminal (Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()})")
            "uptime" -> cmdUptime()
            "env" -> TerminalResult(
                listOf(
                    "USER=molys",
                    "HOME=~",
                    "PWD=${workspace.displayPromptPath(cwd)}",
                    "SHELL=molys-sandbox",
                    "APP_VERSION=$appVersion"
                ).joinToString("\n")
            )
            "sysinfo" -> cmdSysInfo()
            "uuid" -> TerminalResult(UUID.randomUUID().toString())
            "sha256" -> cmdHash("SHA-256", args)
            "md5" -> cmdHash("MD5", args)
            "base64" -> cmdBase64(args)
            "json" -> cmdJson(args)
            "calc", "expr" -> cmdCalc(args)
            else -> TerminalResult("Unknown command: $cmd. Type 'help' for available commands.", isError = true)
        }

        if (redirectTarget != null && redirectMode != null && !result.isError && result.action == null) {
            val outFile = workspace.resolveSafe(cwd, redirectTarget)
                ?: return TerminalResult("Permission denied: invalid path '$redirectTarget'.", isError = true)
            val content = if (result.output.isEmpty()) "" else result.output + "\n"
            val writeRes = if (redirectMode == ">>") {
                workspace.appendText(outFile, content)
            } else {
                workspace.writeText(outFile, content)
            }
            return writeRes.fold(
                onSuccess = { TerminalResult("") },
                onFailure = { TerminalResult(it.message ?: "Write failed.", isError = true) }
            )
        }

        return result
    }

    private fun cmdLs(args: List<String>): TerminalResult {
        val flags = args.filter { it.startsWith("-") }.joinToString("")
        val showAll = flags.contains('a')
        val longFmt = flags.contains('l')
        val pathArg = args.firstOrNull { !it.startsWith("-") }
        val target = if (pathArg != null) workspace.resolveSafe(cwd, pathArg) else cwd
        if (target == null || !target.exists()) {
            return TerminalResult("ls: cannot access '${pathArg.orEmpty()}': No such file or directory", isError = true)
        }
        if (target.isFile) {
            return TerminalResult(if (longFmt) formatLongEntry(target) else target.name)
        }
        val entries = target.listFiles()
            ?.filter { showAll || !it.name.startsWith(".") }
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
            .orEmpty()
        if (entries.isEmpty()) return TerminalResult("(empty)")
        val text = if (longFmt) {
            entries.joinToString("\n") { formatLongEntry(it) }
        } else {
            entries.joinToString("  ") { if (it.isDirectory) "${it.name}/" else it.name }
        }
        return TerminalResult(text)
    }

    private fun formatLongEntry(file: File): String {
        val type = if (file.isDirectory) "d" else "-"
        val size = if (file.isDirectory) "<dir>" else "${file.length()} B"
        val date = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date(file.lastModified()))
        val name = if (file.isDirectory) "${file.name}/" else file.name
        return "$type  ${size.padStart(9)}  $date  $name"
    }

    private fun cmdCd(args: List<String>): TerminalResult {
        val targetPath = args.firstOrNull() ?: "~"
        val resolved = workspace.resolveSafe(cwd, targetPath)
            ?: return TerminalResult("cd: access denied outside workspace.", isError = true)
        if (!resolved.exists()) return TerminalResult("cd: $targetPath: No such directory", isError = true)
        if (!resolved.isDirectory) return TerminalResult("cd: $targetPath: Not a directory", isError = true)
        cwd = resolved
        return TerminalResult()
    }

    private fun cmdMkdir(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: mkdir <dir>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0])
            ?: return TerminalResult("mkdir: invalid path.", isError = true)
        if (target.exists()) return TerminalResult("mkdir: '${args[0]}' already exists.", isError = true)
        return if (target.mkdirs()) TerminalResult() else TerminalResult("mkdir: failed to create directory.", isError = true)
    }

    private fun cmdTouch(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: touch <file>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0])
            ?: return TerminalResult("touch: invalid path.", isError = true)
        return if (target.exists()) {
            target.setLastModified(System.currentTimeMillis())
            TerminalResult()
        } else {
            workspace.writeText(target, "").fold(
                onSuccess = { TerminalResult() },
                onFailure = { TerminalResult(it.message ?: "touch failed.", isError = true) }
            )
        }
    }

    private fun cmdCat(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: cat <file>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0])
            ?: return TerminalResult("cat: invalid path.", isError = true)
        return workspace.readText(target).fold(
            onSuccess = { TerminalResult(it.trimEnd('\n')) },
            onFailure = { TerminalResult("cat: ${args[0]}: ${it.message}", isError = true) }
        )
    }

    private fun cmdHeadTail(args: List<String>, isHead: Boolean): TerminalResult {
        var count = 10
        var pathArg: String? = null
        var i = 0
        while (i < args.size) {
            if (args[i] == "-n" && i + 1 < args.size) {
                count = args[i + 1].toIntOrNull()?.coerceIn(1, 200) ?: 10
                i += 2
            } else {
                pathArg = args[i]
                i += 1
            }
        }
        if (pathArg == null) {
            return TerminalResult("usage: ${if (isHead) "head" else "tail"} [-n N] <file>", isError = true)
        }
        val target = workspace.resolveSafe(cwd, pathArg)
            ?: return TerminalResult("Invalid path.", isError = true)
        return workspace.readText(target).fold(
            onSuccess = { text ->
                val lines = text.lines()
                val slice = if (isHead) lines.take(count) else lines.takeLast(count)
                TerminalResult(slice.joinToString("\n"))
            },
            onFailure = { TerminalResult(it.message ?: "Read failed.", isError = true) }
        )
    }

    private fun cmdWc(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: wc <file>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0])
            ?: return TerminalResult("wc: invalid path.", isError = true)
        return workspace.readText(target).fold(
            onSuccess = { text ->
                val lines = if (text.isEmpty()) 0 else text.lines().size
                val words = text.trim().takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.size ?: 0
                TerminalResult("$lines lines  $words words  ${text.length} chars  ${target.name}")
            },
            onFailure = { TerminalResult("wc: ${it.message}", isError = true) }
        )
    }

    private fun cmdCp(args: List<String>): TerminalResult {
        if (args.size < 2) return TerminalResult("usage: cp <source> <dest>", isError = true)
        val src = workspace.resolveSafe(cwd, args[0]) ?: return TerminalResult("cp: invalid source.", isError = true)
        val dstRaw = workspace.resolveSafe(cwd, args[1]) ?: return TerminalResult("cp: invalid destination.", isError = true)
        if (!src.isFile) return TerminalResult("cp: source file not found.", isError = true)
        val dst = if (dstRaw.isDirectory) File(dstRaw, src.name) else dstRaw
        val text = workspace.readText(src).getOrElse { return TerminalResult("cp: ${it.message}", isError = true) }
        return workspace.writeText(dst, text).fold(
            onSuccess = { TerminalResult() },
            onFailure = { TerminalResult("cp: ${it.message}", isError = true) }
        )
    }

    private fun cmdMv(args: List<String>): TerminalResult {
        if (args.size < 2) return TerminalResult("usage: mv <source> <dest>", isError = true)
        val src = workspace.resolveSafe(cwd, args[0]) ?: return TerminalResult("mv: invalid source.", isError = true)
        val dstRaw = workspace.resolveSafe(cwd, args[1]) ?: return TerminalResult("mv: invalid destination.", isError = true)
        if (!src.exists()) return TerminalResult("mv: source not found.", isError = true)
        val dst = if (dstRaw.isDirectory) File(dstRaw, src.name) else dstRaw
        if (!workspace.isInsideRoot(dst) || src.canonicalPath == workspace.rootCanonicalPath) {
            return TerminalResult("mv: access denied.", isError = true)
        }
        return if (src.renameTo(dst)) TerminalResult() else TerminalResult("mv: move failed.", isError = true)
    }

    private fun cmdRm(args: List<String>): TerminalResult {
        val recursive = args.any { it.startsWith("-") && it.contains('r') }
        val targetArg = args.firstOrNull { !it.startsWith("-") }
            ?: return TerminalResult("usage: rm [-r] <path>", isError = true)
        val target = workspace.resolveSafe(cwd, targetArg)
            ?: return TerminalResult("rm: access denied.", isError = true)
        return workspace.deletePath(target, recursive).fold(
            onSuccess = { TerminalResult() },
            onFailure = { TerminalResult("rm: ${it.message}", isError = true) }
        )
    }

    private fun cmdFind(args: List<String>): TerminalResult {
        val needle = args.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()
        val matches = workspace.listAllFiles()
            .map { workspace.relativePath(it) }
            .filter { needle.isEmpty() || it.lowercase(Locale.ROOT).contains(needle) }
        return TerminalResult(if (matches.isEmpty()) "(no matches)" else matches.joinToString("\n"))
    }

    private fun cmdGrep(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: grep <pattern> [file]", isError = true)
        val pattern = args[0].lowercase(Locale.ROOT)
        val files = if (args.size >= 2) {
            val target = workspace.resolveSafe(cwd, args[1])
                ?: return TerminalResult("grep: invalid path.", isError = true)
            if (target.isFile) listOf(target) else emptyList()
        } else {
            workspace.listAllFiles()
        }
        val hits = mutableListOf<String>()
        for (file in files) {
            val rel = workspace.relativePath(file)
            val text = workspace.readText(file).getOrNull() ?: continue
            text.lines().forEachIndexed { idx, line ->
                if (line.lowercase(Locale.ROOT).contains(pattern) && hits.size < 80) {
                    hits.add("$rel:${idx + 1}: $line")
                }
            }
        }
        return TerminalResult(if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n"))
    }

    private fun cmdSort(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: sort <file>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0]) ?: return TerminalResult("sort: invalid path.", isError = true)
        return workspace.readText(target).fold(
            onSuccess = { TerminalResult(it.lines().sorted().joinToString("\n")) },
            onFailure = { TerminalResult("sort: ${it.message}", isError = true) }
        )
    }

    private fun cmdUniq(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: uniq <file>", isError = true)
        val target = workspace.resolveSafe(cwd, args[0]) ?: return TerminalResult("uniq: invalid path.", isError = true)
        return workspace.readText(target).fold(
            onSuccess = { TerminalResult(it.lines().distinct().joinToString("\n")) },
            onFailure = { TerminalResult("uniq: ${it.message}", isError = true) }
        )
    }

    private fun cmdTree(): TerminalResult {
        val out = mutableListOf(workspace.displayPromptPath(cwd))
        fun walk(dir: File, prefix: String, depth: Int) {
            if (depth > 5 || out.size > 150) return
            val entries = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: return
            entries.forEachIndexed { index, file ->
                val isLast = index == entries.lastIndex
                val branch = if (isLast) "└── " else "├── "
                out.add(prefix + branch + file.name + if (file.isDirectory) "/" else "")
                if (file.isDirectory) {
                    walk(file, prefix + if (isLast) "    " else "│   ", depth + 1)
                }
            }
        }
        walk(cwd, "", 0)
        return TerminalResult(out.joinToString("\n"))
    }

    private fun cmdEdit(args: List<String>): TerminalResult {
        val pathArg = args.firstOrNull() ?: return TerminalResult(action = TerminalAction.OpenEditor(null))
        val target = workspace.resolveSafe(cwd, pathArg)
            ?: return TerminalResult("edit: access denied outside workspace.", isError = true)
        if (!target.exists()) {
            workspace.writeText(target, "")
        }
        return TerminalResult(action = TerminalAction.OpenEditor(workspace.relativePath(target)))
    }

    private fun cmdOpen(args: List<String>): TerminalResult {
        val raw = args.firstOrNull() ?: return TerminalResult("usage: open <url>", isError = true)
        val url = when {
            raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("http://", ignoreCase = true) -> "https://${raw.substring(7)}"
            else -> "https://$raw"
        }
        return TerminalResult(action = TerminalAction.OpenBrowser(url))
    }

    private fun cmdCal(): TerminalResult {
        val cal = Calendar.getInstance()
        val monthName = SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val firstDow = cal.get(Calendar.DAY_OF_WEEK) - 1
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val sb = StringBuilder()
        sb.appendLine("  $monthName")
        sb.appendLine("Su Mo Tu We Th Fr Sa")
        repeat(firstDow) { sb.append("   ") }
        for (d in 1..maxDay) {
            val cell = if (d == today) "[${d}]" else d.toString().padStart(2)
            sb.append(if (d == today) cell.padStart(3) else "$cell ")
            if ((firstDow + d) % 7 == 0 && d != maxDay) sb.appendLine()
        }
        return TerminalResult(sb.toString())
    }

    private fun cmdUptime(): TerminalResult {
        val secs = SystemClock.elapsedRealtime() / 1000L
        val hrs = secs / 3600
        val mins = (secs % 3600) / 60
        val rem = secs % 60
        return TerminalResult("up ${hrs}h ${mins}m ${rem}s")
    }

    private fun cmdSysInfo(): TerminalResult {
        val (count, bytes) = workspace.workspaceStats()
        return TerminalResult(
            listOf(
                "App:       MolysAI v$appVersion",
                "Device:    ${Build.MANUFACTURER} ${Build.MODEL}",
                "Android:   ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "Workspace: $count file(s), ${formatBytes(bytes)}"
            ).joinToString("\n")
        )
    }

    private fun cmdHash(algo: String, args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: ${algo.lowercase().replace("-", "")} <text>", isError = true)
        val digest = MessageDigest.getInstance(algo).digest(args.joinToString(" ").toByteArray(Charsets.UTF_8))
        return TerminalResult(digest.joinToString("") { "%02x".format(it) })
    }

    private fun cmdBase64(args: List<String>): TerminalResult {
        if (args.size < 2) return TerminalResult("usage: base64 enc|dec <text>", isError = true)
        val mode = args[0].lowercase(Locale.ROOT)
        val payload = args.drop(1).joinToString(" ")
        return runCatching {
            when (mode) {
                "enc", "encode" -> Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                "dec", "decode" -> String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
                else -> error("Use 'enc' or 'dec'.")
            }
        }.fold(
            onSuccess = { TerminalResult(it) },
            onFailure = { TerminalResult("base64: ${it.message}", isError = true) }
        )
    }

    private fun cmdJson(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: json <json-string>", isError = true)
        val raw = args.joinToString(" ").trim()
        return runCatching {
            if (raw.startsWith("[")) JSONArray(raw).toString(2) else JSONObject(raw).toString(2)
        }.fold(
            onSuccess = { TerminalResult(it) },
            onFailure = { TerminalResult("Invalid JSON: ${it.message}", isError = true) }
        )
    }

    private fun cmdCalc(args: List<String>): TerminalResult {
        if (args.isEmpty()) return TerminalResult("usage: calc <expression>", isError = true)
        val expr = args.joinToString(" ")
        return runCatching {
            val value = SafeMathParser(expr).parse()
            if (value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
            }
        }.fold(
            onSuccess = { TerminalResult(it) },
            onFailure = { TerminalResult("calc: ${it.message}", isError = true) }
        )
    }

    private fun splitRedirection(line: String): Triple<String, String?, String?> {
        var inQuote: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuote != null) {
                if (c == inQuote) inQuote = null
            } else if (c == '"' || c == '\'') {
                inQuote = c
            } else if (c == '>') {
                val append = i + 1 < line.length && line[i + 1] == '>'
                val mode = if (append) ">>" else ">"
                val cmdPart = line.substring(0, i).trim()
                val filePart = line.substring(i + mode.length).trim().trim('"', '\'')
                return Triple(cmdPart, mode, filePart.takeIf { it.isNotEmpty() })
            }
            i += 1
        }
        return Triple(line, null, null)
    }

    private fun tokenize(input: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuote: Char? = null
        for (c in input) {
            when {
                inQuote != null -> if (c == inQuote) inQuote = null else cur.append(c)
                c == '"' || c == '\'' -> inQuote = c
                c.isWhitespace() -> if (cur.isNotEmpty()) {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(c)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${String.format(Locale.US, "%.1f", bytes / 1024.0)} KB"
        else -> "${String.format(Locale.US, "%.2f", bytes / (1024.0 * 1024.0))} MB"
    }

    /** Tiny recursive-descent arithmetic parser: +, -, *, /, %, ^, parentheses. */
    private class SafeMathParser(private val src: String) {
        private var pos = 0

        fun parse(): Double {
            val res = parseAddSub()
            skipSpaces()
            if (pos < src.length) error("Unexpected '${src[pos]}'")
            return res
        }

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos += 1
        }

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                skipSpaces()
                left = when {
                    match('+') -> left + parseMulDiv()
                    match('-') -> left - parseMulDiv()
                    else -> return left
                }
            }
        }

        private fun parseMulDiv(): Double {
            var left = parsePower()
            while (true) {
                skipSpaces()
                left = when {
                    match('*') -> left * parsePower()
                    match('/') -> {
                        val r = parsePower()
                        if (r == 0.0) error("Division by zero")
                        left / r
                    }
                    match('%') -> left % parsePower()
                    else -> return left
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipSpaces()
            return if (match('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            skipSpaces()
            return when {
                match('+') -> parseUnary()
                match('-') -> -parseUnary()
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (match('(')) {
                val inner = parseAddSub()
                skipSpaces()
                if (!match(')')) error("Missing ')'")
                return inner
            }
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos += 1
            if (start == pos) error("Expected number")
            return src.substring(start, pos).toDoubleOrNull() ?: error("Invalid number")
        }

        private fun match(ch: Char): Boolean {
            if (pos < src.length && src[pos] == ch) {
                pos += 1
                return true
            }
            return false
        }
    }

    companion object {
        private val ALL_COMMANDS = listOf(
            "help", "clear", "pwd", "ls", "cd", "mkdir", "touch", "cat", "head", "tail",
            "wc", "cp", "mv", "rm", "find", "grep", "sort", "uniq", "tree", "echo",
            "edit", "open", "history", "date", "cal", "whoami", "uname", "uptime",
            "env", "sysinfo", "uuid", "sha256", "md5", "base64", "json", "calc"
        )

        private val HELP_TEXT = """
Files (sandboxed workspace):
  ls [-a] [-l] [dir]   List files and folders
  cd <dir>             Change directory
  pwd                  Print current directory
  mkdir <dir>          Create directory
  touch <file>         Create empty file
  cat <file>           Print file contents
  head / tail [-n N]   Show top or bottom lines
  wc <file>            Count lines, words, chars
  cp / mv <src> <dst>  Copy or move file
  rm [-r] <path>       Remove file or folder
  find [term]          Search filenames
  grep <pat> [file]    Search text inside files
  sort / uniq <file>   Sort or deduplicate lines
  tree                 Show folder hierarchy
  echo <text> [> f]    Print or write (> / >>)

Tools & utilities:
  edit <file>          Open file in Text Editor
  open <url>           Open URL in Web Browser
  calc <expr>          Safe math calculator
  uuid                 Generate random UUID
  sha256 / md5 <text>  Hash text
  base64 enc|dec <t>   Base64 encode/decode
  json <text>          Format & validate JSON
  date / cal / uptime  Date, calendar, uptime
  sysinfo / env        Device & app info
  history / clear      Command history / clear
        """.trimIndent()
    }
}
