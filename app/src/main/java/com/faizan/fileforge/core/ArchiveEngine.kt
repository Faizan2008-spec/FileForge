package com.faizan.fileforge.core

import com.faizan.fileforge.model.ArchiveEntryInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.ArchiveStreamFactory
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

object ArchiveEngine {

    private fun ext(path: String): String = path.lowercase(Locale.ROOT)

    suspend fun listEntries(archivePath: String): Result<List<ArchiveEntryInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(archivePath)
                if (!file.exists()) throw IllegalStateException("Archive not found")
                val lower = ext(archivePath)
                when {
                    lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar") ||
                        lower.endsWith(".apks") || lower.endsWith(".xapk") -> listZip(file)
                    lower.endsWith(".7z") -> listSevenZ(file)
                    else -> listCommons(file, lower)
                }
            }
        }

    private fun listZip(file: File): List<ArchiveEntryInfo> {
        val out = mutableListOf<ArchiveEntryInfo>()
        ZipFile(file).use { zf ->
            val en = zf.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                out.add(
                    ArchiveEntryInfo(
                        name = e.name,
                        size = e.size.coerceAtLeast(0),
                        compressedSize = e.compressedSize.coerceAtLeast(0),
                        isDirectory = e.isDirectory,
                        lastModified = e.time.coerceAtLeast(0)
                    )
                )
            }
        }
        return out
    }

    private fun listSevenZ(file: File): List<ArchiveEntryInfo> {
        val out = mutableListOf<ArchiveEntryInfo>()
        SevenZFile.builder().setFile(file).get().use { sz ->
            var e: SevenZArchiveEntry? = sz.nextEntry
            while (e != null) {
                out.add(
                    ArchiveEntryInfo(
                        name = e.name,
                        size = e.size.coerceAtLeast(0),
                        compressedSize = -1L,
                        isDirectory = e.isDirectory,
                        lastModified = runCatching { e.lastModifiedDate.time }.getOrDefault(0L)
                    )
                )
                e = sz.nextEntry
            }
        }
        return out
    }

    private fun openCommonsStream(file: File, lower: String): ArchiveInputStream<*> {
        val base = BufferedInputStream(FileInputStream(file))
        val decompressed = when {
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".gz") ->
                BufferedInputStream(GzipCompressorInputStream(base))
            lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") || lower.endsWith(".bz2") ->
                BufferedInputStream(BZip2CompressorInputStream(base))
            lower.endsWith(".tar.xz") || lower.endsWith(".txz") || lower.endsWith(".xz") ->
                BufferedInputStream(XZCompressorInputStream(base))
            else -> base
        }
        return ArchiveStreamFactory().createArchiveInputStream<ArchiveInputStream<ArchiveEntry>>(decompressed)
    }

    private fun listCommons(file: File, lower: String): List<ArchiveEntryInfo> {
        val out = mutableListOf<ArchiveEntryInfo>()
        openCommonsStream(file, lower).use { ais ->
            var e = ais.nextEntry
            while (e != null) {
                out.add(
                    ArchiveEntryInfo(
                        name = e.name,
                        size = e.size.coerceAtLeast(0),
                        compressedSize = -1L,
                        isDirectory = e.isDirectory,
                        lastModified = runCatching { e.lastModifiedDate.time }.getOrDefault(0L)
                    )
                )
                e = ais.nextEntry
            }
        }
        return out
    }

    private fun safeTarget(destDir: File, entryName: String): File {
        val out = File(destDir, entryName)
        val destCanonical = destDir.canonicalPath
        val outCanonical = out.canonicalPath
        if (!outCanonical.startsWith(destCanonical + File.separator) && outCanonical != destCanonical) {
            throw SecurityException("Zip-Slip blocked: $entryName")
        }
        return out
    }

    suspend fun extractAll(archivePath: String, destDirPath: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(archivePath)
                val dest = File(destDirPath).apply { mkdirs() }
                val lower = ext(archivePath)
                var count = 0
                when {
                    lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar") ||
                        lower.endsWith(".apks") || lower.endsWith(".xapk") -> {
                        ZipFile(file).use { zf ->
                            val en = zf.entries()
                            while (en.hasMoreElements()) {
                                val e = en.nextElement()
                                val out = safeTarget(dest, e.name)
                                if (e.isDirectory) out.mkdirs()
                                else {
                                    out.parentFile?.mkdirs()
                                    zf.getInputStream(e).use { ins ->
                                        FileOutputStream(out).use { fos -> ins.copyTo(fos) }
                                    }
                                    count++
                                }
                            }
                        }
                    }
                    lower.endsWith(".7z") -> {
                        SevenZFile.builder().setFile(file).get().use { sz ->
                            var e: SevenZArchiveEntry? = sz.nextEntry
                            while (e != null) {
                                val out = safeTarget(dest, e.name)
                                if (e.isDirectory) out.mkdirs()
                                else {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos ->
                                        val buf = ByteArray(8192)
                                        while (true) {
                                            val r = sz.read(buf)
                                            if (r <= 0) break
                                            fos.write(buf, 0, r)
                                        }
                                    }
                                    count++
                                }
                                e = sz.nextEntry
                            }
                        }
                    }
                    else -> {
                        openCommonsStream(file, lower).use { ais ->
                            var e = ais.nextEntry
                            while (e != null) {
                                val out = safeTarget(dest, e.name)
                                if (e.isDirectory) out.mkdirs()
                                else {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos -> ais.copyTo(fos) }
                                    count++
                                }
                                e = ais.nextEntry
                            }
                        }
                    }
                }
                count
            }
        }

    suspend fun createZip(sourcePaths: List<String>, outZipPath: String, level: Int = 6): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outFile = File(outZipPath)
                outFile.parentFile?.mkdirs()
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                    zos.setLevel(level.coerceIn(0, 9))
                    for (p in sourcePaths) {
                        val src = File(p)
                        if (!src.exists()) continue
                        addToZip(zos, src, src.name)
                    }
                }
                outFile
            }
        }

    private fun addToZip(zos: ZipOutputStream, file: File, entryName: String) {
        if (file.isDirectory) {
            val dirName = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirName))
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addToZip(zos, child, "$dirName${child.name}")
            }
        } else {
            zos.putNextEntry(ZipEntry(entryName))
            FileInputStream(file).use { fis -> fis.copyTo(zos) }
            zos.closeEntry()
        }
    }

    suspend fun createTarGz(sourcePaths: List<String>, outPath: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outFile = File(outPath)
                outFile.parentFile?.mkdirs()
                TarArchiveOutputStream(
                    GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(outFile)))
                ).use { tos ->
                    tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    for (p in sourcePaths) {
                        val src = File(p)
                        if (!src.exists()) continue
                        addToTar(tos, src, src.name)
                    }
                }
                outFile
            }
        }

    private fun addToTar(tos: TarArchiveOutputStream, file: File, entryName: String) {
        val entry = TarArchiveEntry(file, entryName)
        tos.putArchiveEntry(entry)
        if (file.isFile) {
            FileInputStream(file).use { fis -> fis.copyTo(tos) }
        }
        tos.closeArchiveEntry()
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                addToTar(tos, child, "$entryName/${child.name}")
            }
        }
    }
}
