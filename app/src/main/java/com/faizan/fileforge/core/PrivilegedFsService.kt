package com.faizan.fileforge.core

import androidx.annotation.Keep
import com.faizan.fileforge.IPrivilegedFsService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermissions
import kotlin.system.exitProcess

@Keep
class PrivilegedFsService : IPrivilegedFsService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun listDir(path: String): String {
        return try {
            val dir = File(path)
            val arr = JSONArray()
            val files = dir.listFiles() ?: return arr.toString()
            for (f in files) {
                val p = f.toPath()
                val perms = runCatching {
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(p))
                }.getOrDefault(if (f.canWrite()) "rwxr-xr-x" else "r--r--r--")
                val isSym = runCatching { Files.isSymbolicLink(p) }.getOrDefault(false)
                arr.put(JSONObject().apply {
                    put("path", f.absolutePath)
                    put("name", f.name)
                    put("dir", f.isDirectory)
                    put("size", if (f.isDirectory) 0L else f.length())
                    put("mtime", f.lastModified())
                    put("perms", perms)
                    put("sym", isSym)
                })
            }
            arr.toString()
        } catch (e: Throwable) {
            "ERR:${e.message}"
        }
    }

    override fun statPath(path: String): String {
        return try {
            val f = File(path)
            if (!f.exists()) return "ERR:Not found"
            val p = f.toPath()
            val perms = runCatching {
                PosixFilePermissions.toString(Files.getPosixFilePermissions(p))
            }.getOrDefault("")
            JSONObject().apply {
                put("path", f.absolutePath)
                put("name", f.name)
                put("dir", f.isDirectory)
                put("size", if (f.isDirectory) 0L else f.length())
                put("mtime", f.lastModified())
                put("perms", perms)
                put("sym", runCatching { Files.isSymbolicLink(p) }.getOrDefault(false))
            }.toString()
        } catch (e: Throwable) {
            "ERR:${e.message}"
        }
    }

    override fun readTextFile(path: String, maxBytes: Int): String {
        return try {
            val f = File(path)
            val bytes = f.inputStream().use { ins ->
                val cap = maxBytes.coerceIn(1024, 2_000_000)
                val buf = ByteArray(cap)
                var total = 0
                while (total < cap) {
                    val r = ins.read(buf, total, cap - total)
                    if (r <= 0) break
                    total += r
                }
                buf.copyOf(total)
            }
            String(bytes, Charsets.UTF_8)
        } catch (e: Throwable) {
            "ERR:${e.message}"
        }
    }

    override fun writeTextFile(path: String, content: String): Boolean {
        return runCatching {
            val f = File(path)
            f.parentFile?.mkdirs()
            f.writeText(content, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    override fun mkdirs(path: String): Boolean = runCatching { File(path).mkdirs() }.getOrDefault(false)

    override fun createNewFile(path: String): Boolean = runCatching {
        val f = File(path)
        f.parentFile?.mkdirs()
        f.createNewFile()
    }.getOrDefault(false)

    override fun deletePath(path: String): Boolean = runCatching {
        val f = File(path)
        if (f.isDirectory) f.deleteRecursively() else f.delete()
    }.getOrDefault(false)

    override fun renamePath(fromPath: String, toPath: String): Boolean = runCatching {
        File(fromPath).renameTo(File(toPath))
    }.getOrDefault(false)

    override fun copyPath(fromPath: String, toPath: String): Boolean = runCatching {
        val src = File(fromPath)
        val dst = File(toPath)
        if (src.isDirectory) src.copyRecursively(dst, overwrite = true)
        else {
            dst.parentFile?.mkdirs()
            src.copyTo(dst, overwrite = true)
        }
        true
    }.getOrDefault(false)

    override fun chmodPath(path: String, mode: String): Boolean = runCatching {
        val p = Paths.get(path)
        if (mode.matches(Regex("[0-7]{3,4}"))) {
            val proc = ProcessBuilder("chmod", mode, path).redirectErrorStream(true).start()
            proc.waitFor() == 0
        } else {
            Files.setPosixFilePermissions(p, PosixFilePermissions.fromString(mode))
            true
        }
    }.getOrDefault(false)

    override fun execCommand(command: String, cwd: String): String {
        return try {
            val workDir = File(cwd).takeIf { it.isDirectory } ?: File("/")
            val proc = ProcessBuilder("sh", "-c", command)
                .directory(workDir)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            val code = proc.waitFor()
            if (code == 0) out else "$out\n[exit $code]"
        } catch (e: Throwable) {
            "ERR:${e.message}"
        }
    }
}
