package com.faizan.fileforge.model

import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AccessMode(val label: String) {
    LOCAL("Local"),
    ROOT("Root"),
    SHIZUKU("Shizuku")
}

@Immutable
data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val permissions: String = "",
    val isSymlink: Boolean = false
) {
    val extension: String =
        if (isDirectory) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    val formattedShortMeta: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildString {
            if (lastModified > 0L) append(Formatters.shortDate(lastModified))
            if (!isDirectory) {
                if (isNotEmpty()) append("  ")
                append(Formatters.size(size))
            }
        }
    }

    val isArchive: Boolean
        get() = extension in setOf("zip", "jar", "apk", "apks", "xapk", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "7z")

    val isApk: Boolean
        get() = extension == "apk"

    val isLikelyText: Boolean
        get() = !isDirectory && (extension in TEXT_EXTENSIONS || size < 512_000 && !isArchive && !isBinaryExt)

    private val isBinaryExt: Boolean
        get() = extension in BINARY_EXTENSIONS

    companion object {
        val TEXT_EXTENSIONS = setOf(
            "txt", "md", "log", "json", "xml", "yaml", "yml", "toml", "ini", "cfg", "conf",
            "properties", "prop", "gradle", "kts", "kt", "java", "c", "h", "cpp", "hpp",
            "py", "js", "ts", "jsx", "tsx", "html", "htm", "css", "scss", "sql", "sh", "bash",
            "zsh", "bat", "ps1", "rs", "go", "php", "rb", "smali", "aidl", "csv", "tsv", "env",
            "gitignore", "dockerfile", "makefile"
        )
        val BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "mp3", "wav", "ogg", "flac", "m4a",
            "mp4", "mkv", "avi", "mov", "webm", "pdf", "so", "dex", "o", "a", "bin", "img",
            "sqlite", "db", "ttf", "otf", "woff", "woff2"
        )
    }
}

enum class SortBy(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    TYPE("Type")
}

data class Bookmark(
    val label: String,
    val path: String
)

data class ArchiveEntryInfo(
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val isDirectory: Boolean,
    val lastModified: Long
)

data class ApkSummary(
    val filePath: String,
    val fileSize: Long,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val compileSdk: String,
    val appLabel: String,
    val applicationClass: String,
    val permissions: List<String>,
    val definedPermissions: List<String>,
    val activities: List<String>,
    val services: List<String>,
    val receivers: List<String>,
    val providers: List<String>,
    val signatures: List<ApkSignatureInfo>,
    val dexFiles: List<Pair<String, Long>>,
    val abis: Map<String, Int>,
    val totalEntries: Int,
    val manifestXml: String,
    val error: String? = null
)

data class ApkSignatureInfo(
    val scheme: String,
    val certSha256: String,
    val certMd5: String,
    val certDerBytes: Int,
    val subject: String = "",
    val issuer: String = ""
)

enum class NetProtocol(val label: String, val defaultPort: Int) {
    FTP("FTP", 21),
    FTPS("FTPS", 21),
    SFTP("SFTP", 22),
    WEBDAV("WebDAV", 443),
    SMB("SMB", 445)
}

data class NetworkConnection(
    val id: String,
    val name: String,
    val protocol: NetProtocol,
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val basePath: String = "/",
    val shareName: String = "",
    val useHttps: Boolean = true
)

data class RemoteEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long
)

data class BatterySnapshot(
    val level: Int,
    val status: String,
    val plugged: String,
    val health: String,
    val technology: String,
    val temperatureC: Float,
    val voltageMv: Int,
    val currentMa: Float,
    val powerWatts: Float,
    val chargeCounterMah: Float?,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DeviceSpecSection(
    val title: String,
    val items: List<Pair<String, String>>
)

object Formatters {
    private val dateFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    private val shortDateFmt = ThreadLocal.withInitial { SimpleDateFormat("yy-MM-dd HH:mm", Locale.US) }

    fun size(bytes: Long): String {
        if (bytes < 0) return "-"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun date(millis: Long): String {
        if (millis <= 0) return "-"
        return dateFmt.get()?.format(Date(millis)) ?: "-"
    }

    fun shortDate(millis: Long): String {
        if (millis <= 0) return ""
        return shortDateFmt.get()?.format(Date(millis)) ?: ""
    }
}
