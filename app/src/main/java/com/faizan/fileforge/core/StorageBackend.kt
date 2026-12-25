package com.faizan.fileforge.core

import com.faizan.fileforge.model.AccessMode
import com.faizan.fileforge.model.FileItem
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Locale

object StorageBackend {

    private fun q(path: String): String = "'" + path.replace("'", "'\\''") + "'"

    fun isRestrictedAndroidPath(path: String): Boolean {
        val p = path.trimEnd('/')
        return p == "/storage/emulated/0/Android/data" ||
            p.startsWith("/storage/emulated/0/Android/data/") ||
            p == "/storage/emulated/0/Android/obb" ||
            p.startsWith("/storage/emulated/0/Android/obb/") ||
            p == "/sdcard/Android/data" ||
            p.startsWith("/sdcard/Android/data/") ||
            p == "/sdcard/Android/obb" ||
            p.startsWith("/sdcard/Android/obb/")
    }

    private fun rootFallbackPath(path: String): String? {
        return when {
            path.startsWith("/storage/emulated/0/Android/data") ->
                path.replaceFirst("/storage/emulated/0/", "/data/media/0/")
            path.startsWith("/storage/emulated/0/Android/obb") ->
                path.replaceFirst("/storage/emulated/0/", "/data/media/0/")
            path.startsWith("/sdcard/Android/data") ->
                path.replaceFirst("/sdcard/", "/data/media/0/")
            path.startsWith("/sdcard/Android/obb") ->
                path.replaceFirst("/sdcard/", "/data/media/0/")
            else -> null
        }
    }

    suspend fun listDir(path: String, mode: AccessMode, showHidden: Boolean): Result<List<FileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val items = when (mode) {
                    AccessMode.LOCAL -> listLocal(path)
                    AccessMode.ROOT -> listRoot(path)
                    AccessMode.SHIZUKU -> listShizuku(path)
                }
                if (showHidden) items else items.filterNot { it.name.startsWith(".") }
            }
        }

    private fun listLocal(path: String): List<FileItem> {
        val dir = File(path)
        if (!dir.exists()) throw IllegalStateException("Directory does not exist: $path")
        val list = dir.listFiles() ?: throw IllegalStateException("Access denied: $path")
        return list.map { f ->
            val p = f.toPath()
            val perms = runCatching {
                PosixFilePermissions.toString(Files.getPosixFilePermissions(p))
            }.getOrDefault(buildString {
                append(if (f.canRead()) 'r' else '-')
                append(if (f.canWrite()) 'w' else '-')
                append(if (f.canExecute()) 'x' else '-')
            })
            val sym = runCatching { Files.isSymbolicLink(p) }.getOrDefault(false)
            FileItem(
                path = f.absolutePath,
                name = f.name,
                isDirectory = f.isDirectory,
                size = if (f.isDirectory) 0L else f.length(),
                lastModified = f.lastModified(),
                permissions = perms,
                isSymlink = sym
            )
        }
    }

    private fun listRoot(path: String): List<FileItem> {
        if (!PrivilegedManager.checkRoot()) throw IllegalStateException("Root access not available")
        val cmd = "ls -la --full-time ${q(path)} 2>/dev/null || ls -la ${q(path)}"
        var res = Shell.cmd(cmd).exec()
        var out = res.out
        if ((!res.isSuccess && out.isEmpty()) || (out.isEmpty() && isRestrictedAndroidPath(path))) {
            val alt = rootFallbackPath(path)
            if (alt != null) {
                val altRes = Shell.cmd("ls -la --full-time ${q(alt)} 2>/dev/null || ls -la ${q(alt)}").exec()
                if (altRes.isSuccess || altRes.out.isNotEmpty()) {
                    res = altRes
                    out = altRes.out
                }
            }
        }
        if (!res.isSuccess && out.isEmpty()) {
            throw IllegalStateException("Root ls failed: ${res.err.joinToString(" ")}")
        }
        return parseLsOutput(path, out)
    }

    private fun parseLsOutput(parentPath: String, lines: List<String>): List<FileItem> {
        val result = mutableListOf<FileItem>()
        val cleanParent = if (parentPath == "/") "" else parentPath.trimEnd('/')
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("total ")) continue
            // Match standard toybox/gnu ls -la output
            val parts = line.split(Regex("\\s+"), limit = 8)
            if (parts.size < 8) continue
            val perms = parts[0]
            val first = perms.firstOrNull() ?: continue
            if (first !in charArrayOf('-', 'd', 'l', 'c', 'b', 'p', 's')) continue
            val isDir = first == 'd'
            val isSym = first == 'l'
            val size = parts[4].toLongOrNull() ?: 0L
            // Extract name safely from tail (handles spaces, symlinks, and optional timezone)
            val tail = parts[7]
            val tzRegex = Regex("^[+-]\\d{4}\\s+")
            val rawName = if (tzRegex.containsMatchIn(tail)) {
                tail.replaceFirst(tzRegex, "")
            } else {
                tail
            }
            val name = rawName.substringBefore(" -> ").trim()
            if (name.isEmpty() || name == "." || name == "..") continue
            result.add(
                FileItem(
                    path = "$cleanParent/$name",
                    name = name,
                    isDirectory = isDir,
                    size = if (isDir) 0L else size,
                    lastModified = 0L,
                    permissions = perms.drop(1),
                    isSymlink = isSym
                )
            )
        }
        return result
    }

    private fun listShizuku(path: String): List<FileItem> {
        val svc = PrivilegedManager.shizukuService
            ?: throw IllegalStateException("Shizuku service not connected")
        val raw = svc.listDir(path)
        if (raw.startsWith("ERR:")) throw IllegalStateException(raw.removePrefix("ERR:"))
        val arr = JSONArray(raw)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            FileItem(
                path = o.getString("path"),
                name = o.getString("name"),
                isDirectory = o.getBoolean("dir"),
                size = o.optLong("size", 0L),
                lastModified = o.optLong("mtime", 0L),
                permissions = o.optString("perms", ""),
                isSymlink = o.optBoolean("sym", false)
            )
        }
    }

    suspend fun mkdir(path: String, mode: AccessMode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ok = when (mode) {
                AccessMode.LOCAL -> File(path).mkdirs()
                AccessMode.ROOT -> Shell.cmd("mkdir -p ${q(path)}").exec().isSuccess
                AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.mkdirs(path) ?: false
            }
            if (!ok) throw IllegalStateException("Failed to create folder: $path")
        }
    }

    suspend fun createFile(path: String, mode: AccessMode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ok = when (mode) {
                AccessMode.LOCAL -> {
                    val f = File(path)
                    f.parentFile?.mkdirs()
                    f.createNewFile()
                }
                AccessMode.ROOT -> Shell.cmd("touch ${q(path)}").exec().isSuccess
                AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.createNewFile(path) ?: false
            }
            if (!ok) throw IllegalStateException("Failed to create file: $path")
        }
    }

    suspend fun delete(path: String, mode: AccessMode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ok = when (mode) {
                AccessMode.LOCAL -> {
                    val f = File(path)
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }
                AccessMode.ROOT -> Shell.cmd("rm -rf ${q(path)}").exec().isSuccess
                AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.deletePath(path) ?: false
            }
            if (!ok) throw IllegalStateException("Failed to delete: $path")
        }
    }

    private fun pickEffectiveMode(srcMode: AccessMode, dstMode: AccessMode): AccessMode = when {
        srcMode == AccessMode.ROOT || dstMode == AccessMode.ROOT -> AccessMode.ROOT
        srcMode == AccessMode.SHIZUKU || dstMode == AccessMode.SHIZUKU -> AccessMode.SHIZUKU
        else -> AccessMode.LOCAL
    }

    suspend fun moveBetween(
        fromPath: String,
        toPath: String,
        srcMode: AccessMode,
        dstMode: AccessMode
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mode = pickEffectiveMode(srcMode, dstMode)
            val srcFile = File(fromPath)
            val dstFile = File(toPath)
            if (fromPath == toPath) return@runCatching
            when (mode) {
                AccessMode.LOCAL -> {
                    dstFile.parentFile?.mkdirs()
                    // Fast O(1) rename first
                    if (srcFile.renameTo(dstFile)) return@runCatching
                    // Fallback for cross-filesystem / Android FUSE moves: copy + verify + delete
                    if (srcFile.isDirectory) {
                        srcFile.copyRecursively(dstFile, overwrite = true)
                        if (!dstFile.exists() || !srcFile.deleteRecursively()) {
                            throw IllegalStateException("Move fallback failed (check permissions)")
                        }
                    } else {
                        val expectedLen = srcFile.length()
                        srcFile.copyTo(dstFile, overwrite = true)
                        if (!dstFile.exists() || dstFile.length() != expectedLen) {
                            throw IllegalStateException("Copy verification failed")
                        }
                        if (!srcFile.delete()) {
                            throw IllegalStateException("Copied, but could not remove source")
                        }
                    }
                }
                AccessMode.ROOT -> {
                    val mv = Shell.cmd("mv -f ${q(fromPath)} ${q(toPath)}").exec()
                    if (mv.isSuccess) return@runCatching
                    // Fallback for cross-filesystem / read-only mount errors
                    val cp = Shell.cmd("cp -af ${q(fromPath)} ${q(toPath)} && rm -rf ${q(fromPath)}").exec()
                    if (!cp.isSuccess) {
                        val err = (cp.err + mv.err).joinToString(" ").trim()
                        throw IllegalStateException(err.ifEmpty { "Root move failed (destination may be read-only)" })
                    }
                }
                AccessMode.SHIZUKU -> {
                    val svc = PrivilegedManager.shizukuService
                        ?: throw IllegalStateException("Shizuku service not connected")
                    if (svc.renamePath(fromPath, toPath)) return@runCatching
                    if (!svc.copyPath(fromPath, toPath) || !svc.deletePath(fromPath)) {
                        throw IllegalStateException("Shizuku move failed: $fromPath → $toPath")
                    }
                }
            }
        }
    }

    suspend fun copyBetween(
        fromPath: String,
        toPath: String,
        srcMode: AccessMode,
        dstMode: AccessMode
    ): Result<Unit> = copy(fromPath, toPath, pickEffectiveMode(srcMode, dstMode))

    suspend fun rename(fromPath: String, toPath: String, mode: AccessMode): Result<Unit> =
        moveBetween(fromPath, toPath, mode, mode)

    suspend fun copy(fromPath: String, toPath: String, mode: AccessMode): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = when (mode) {
                    AccessMode.LOCAL -> {
                        val src = File(fromPath)
                        val dst = File(toPath)
                        if (src.isDirectory) src.copyRecursively(dst, overwrite = true)
                        else {
                            dst.parentFile?.mkdirs()
                            src.copyTo(dst, overwrite = true)
                            true
                        }
                    }
                    AccessMode.ROOT -> Shell.cmd("cp -af ${q(fromPath)} ${q(toPath)}").exec().isSuccess
                    AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.copyPath(fromPath, toPath) ?: false
                }
                if (!ok) throw IllegalStateException("Failed to copy: $fromPath")
            }
        }

    suspend fun chmod(path: String, modeStr: String, mode: AccessMode): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = when (mode) {
                    AccessMode.LOCAL -> {
                        ProcessBuilder("chmod", modeStr, path).start().waitFor() == 0
                    }
                    AccessMode.ROOT -> Shell.cmd("chmod ${q(modeStr)} ${q(path)}").exec().isSuccess
                    AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.chmodPath(path, modeStr) ?: false
                }
                if (!ok) throw IllegalStateException("chmod failed for $path")
            }
        }

    suspend fun readText(path: String, mode: AccessMode, maxBytes: Int = 8_000_000): Result<Pair<String, Boolean>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (mode) {
                    AccessMode.LOCAL -> {
                        val f = File(path)
                        if (!f.exists()) throw IllegalStateException("File not found: $path")
                        val isTrunc = f.length() > maxBytes
                        val text = f.inputStream().use { ins ->
                            val cap = minOf(f.length(), maxBytes.toLong()).toInt().coerceAtLeast(0)
                            val buf = ByteArray(cap)
                            var total = 0
                            while (total < cap) {
                                val r = ins.read(buf, total, cap - total)
                                if (r <= 0) break
                                total += r
                            }
                            String(buf, 0, total, Charsets.UTF_8)
                        }
                        text to isTrunc
                    }
                    AccessMode.ROOT -> {
                        if (!PrivilegedManager.checkRoot()) throw IllegalStateException("Root access not available")
                        val tmp = File.createTempFile("ff_read_", ".tmp")
                        try {
                            val cp = Shell.cmd("cp -f ${q(path)} ${q(tmp.absolutePath)} && chmod 644 ${q(tmp.absolutePath)}").exec()
                            if (!cp.isSuccess || !tmp.exists()) {
                                throw IllegalStateException(cp.err.joinToString(" ").ifEmpty { "Root read failed" })
                            }
                            val isTrunc = tmp.length() > maxBytes
                            val text = tmp.inputStream().use { ins ->
                                val cap = minOf(tmp.length(), maxBytes.toLong()).toInt().coerceAtLeast(0)
                                val buf = ByteArray(cap)
                                var total = 0
                                while (total < cap) {
                                    val r = ins.read(buf, total, cap - total)
                                    if (r <= 0) break
                                    total += r
                                }
                                String(buf, 0, total, Charsets.UTF_8)
                            }
                            text to isTrunc
                        } finally {
                            tmp.delete()
                        }
                    }
                    AccessMode.SHIZUKU -> {
                        val svc = PrivilegedManager.shizukuService
                            ?: throw IllegalStateException("Shizuku service not connected")
                        val out = svc.readTextFile(path, minOf(maxBytes, 2_000_000))
                        if (out.startsWith("ERR:")) throw IllegalStateException(out.removePrefix("ERR:"))
                        out to (out.toByteArray(Charsets.UTF_8).size >= minOf(maxBytes, 2_000_000))
                    }
                }
            }
        }

    suspend fun isElfBinary(path: String, mode: AccessMode): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                when (mode) {
                    AccessMode.LOCAL -> {
                        val f = File(path)
                        if (!f.exists() || f.length() < 4) return@runCatching false
                        val hdr = ByteArray(4)
                        f.inputStream().use { it.read(hdr) }
                        hdr[0] == 0x7f.toByte() && hdr[1] == 0x45.toByte() &&
                            hdr[2] == 0x4c.toByte() && hdr[3] == 0x46.toByte()
                    }
                    AccessMode.ROOT -> {
                        val res = Shell.cmd("od -An -tx1 -N4 ${q(path)} 2>/dev/null || head -c 4 ${q(path)} | xxd -p 2>/dev/null").exec()
                        val hex = res.out.joinToString("").replace(Regex("\\s+"), "").lowercase(Locale.ROOT)
                        hex.startsWith("7f454c46")
                    }
                    AccessMode.SHIZUKU -> {
                        val svc = PrivilegedManager.shizukuService ?: return@runCatching false
                        val out = svc.execCommand("od -An -tx1 -N4 ${q(path)} 2>/dev/null", "/")
                        out.replace(Regex("\\s+"), "").lowercase(Locale.ROOT).startsWith("7f454c46")
                    }
                }
            }.getOrDefault(false)
        }

    suspend fun checkScriptSyntax(path: String, mode: AccessMode): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (mode) {
                    AccessMode.ROOT -> {
                        val res = Shell.cmd("sh -n ${q(path)}").exec()
                        val msg = (res.out + res.err).joinToString("\n").trim()
                        if (res.isSuccess) "Syntax OK" else msg.ifEmpty { "Syntax error (exit ${res.code})" }
                    }
                    AccessMode.SHIZUKU -> {
                        val svc = PrivilegedManager.shizukuService
                            ?: throw IllegalStateException("Shizuku service not connected")
                        val out = svc.execCommand("sh -n ${q(path)}", File(path).parent ?: "/")
                        if (out.isBlank()) "Syntax OK" else out.trim()
                    }
                    AccessMode.LOCAL -> {
                        val p = ProcessBuilder("sh", "-n", path).redirectErrorStream(true).start()
                        val msg = p.inputStream.bufferedReader().readText().trim()
                        val code = p.waitFor()
                        if (code == 0) "Syntax OK" else msg.ifEmpty { "Syntax error (exit $code)" }
                    }
                }
            }
        }

    suspend fun writeText(path: String, content: String, mode: AccessMode): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ok = when (mode) {
                    AccessMode.LOCAL -> {
                        val f = File(path)
                        f.parentFile?.mkdirs()
                        f.writeText(content, Charsets.UTF_8)
                        true
                    }
                    AccessMode.ROOT -> {
                        val tmp = File.createTempFile("ff_write_", ".tmp")
                        try {
                            tmp.writeText(content, Charsets.UTF_8)
                            Shell.cmd("cp -f ${q(tmp.absolutePath)} ${q(path)}").exec().isSuccess
                        } finally {
                            tmp.delete()
                        }
                    }
                    AccessMode.SHIZUKU -> PrivilegedManager.shizukuService?.writeTextFile(path, content) ?: false
                }
                if (!ok) throw IllegalStateException("Failed to save $path")
            }
        }

    suspend fun search(rootPath: String, query: String, maxResults: Int = 200): List<FileItem> =
        withContext(Dispatchers.IO) {
            val qLower = query.lowercase(Locale.ROOT)
            val hits = mutableListOf<FileItem>()
            fun walk(dir: File, depth: Int) {
                if (hits.size >= maxResults || depth > 8) return
                val children = dir.listFiles() ?: return
                for (f in children) {
                    if (hits.size >= maxResults) return
                    if (f.name.lowercase(Locale.ROOT).contains(qLower)) {
                        hits.add(
                            FileItem(
                                path = f.absolutePath,
                                name = f.name,
                                isDirectory = f.isDirectory,
                                size = if (f.isDirectory) 0L else f.length(),
                                lastModified = f.lastModified()
                            )
                        )
                    }
                    if (f.isDirectory) walk(f, depth + 1)
                }
            }
            walk(File(rootPath), 0)
            hits
        }
}
