package com.faizan.fileforge.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.faizan.fileforge.model.ApkSignatureInfo
import com.faizan.fileforge.model.ApkSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

object ApkInspector {

    suspend fun inspect(context: Context, apkPath: String): ApkSummary = withContext(Dispatchers.IO) {
        val file = File(apkPath)
        if (!file.exists()) {
            return@withContext emptyError(apkPath, "File not found")
        }
        try {
            val dexFiles = mutableListOf<Pair<String, Long>>()
            val abis = linkedMapOf<String, Int>()
            var totalEntries = 0
            val v1Sigs = mutableListOf<ApkSignatureInfo>()
            var axmlBytes: ByteArray? = null

            ZipFile(file).use { zf ->
                val en = zf.entries()
                while (en.hasMoreElements()) {
                    val e = en.nextElement()
                    totalEntries++
                    val n = e.name
                    if (n == "AndroidManifest.xml") {
                        axmlBytes = zf.getInputStream(e).use { it.readBytes() }
                    } else if (n.endsWith(".dex") && !n.contains('/')) {
                        dexFiles.add(n to e.size.coerceAtLeast(0))
                    } else if (n.startsWith("lib/") && n.endsWith(".so")) {
                        val parts = n.split('/')
                        if (parts.size >= 3) {
                            abis[parts[1]] = (abis[parts[1]] ?: 0) + 1
                        }
                    } else if (n.startsWith("META-INF/") &&
                        (n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC"))
                    ) {
                        runCatching {
                            val certBytes = zf.getInputStream(e).use { it.readBytes() }
                            val cf = CertificateFactory.getInstance("X.509")
                            cf.generateCertificates(ByteArrayInputStream(certBytes)).forEach { c ->
                                val x = c as? X509Certificate ?: return@forEach
                                v1Sigs.add(certToInfo("v1 (${n.substringAfterLast('/')})", x.encoded, x))
                            }
                        }
                    }
                }
            }

            val parsed = axmlBytes?.let { AxmlDecoder.decode(it) }
            val blockSigs = parseApkSigBlock(file)
            val allSigs = blockSigs + v1Sigs

            // Ask Android PackageManager for resolved app label if possible
            val pmLabel = runCatching {
                val pm = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkPath, 0)
                }
                info?.applicationInfo?.let { ai ->
                    ai.sourceDir = apkPath
                    ai.publicSourceDir = apkPath
                    ai.loadLabel(pm).toString()
                }
            }.getOrNull().orEmpty()

            ApkSummary(
                filePath = apkPath,
                fileSize = file.length(),
                packageName = parsed?.packageName.orEmpty().ifEmpty { "(unknown)" },
                versionName = parsed?.versionName.orEmpty(),
                versionCode = parsed?.versionCode.orEmpty(),
                minSdk = parsed?.minSdk.orEmpty(),
                targetSdk = parsed?.targetSdk.orEmpty(),
                compileSdk = parsed?.compileSdk.orEmpty(),
                appLabel = pmLabel.ifEmpty { parsed?.appLabel.orEmpty() },
                applicationClass = parsed?.applicationClass.orEmpty(),
                permissions = parsed?.usesPermissions.orEmpty(),
                definedPermissions = parsed?.definedPermissions.orEmpty(),
                activities = parsed?.activities.orEmpty(),
                services = parsed?.services.orEmpty(),
                receivers = parsed?.receivers.orEmpty(),
                providers = parsed?.providers.orEmpty(),
                signatures = allSigs,
                dexFiles = dexFiles.sortedBy { it.first },
                abis = abis,
                totalEntries = totalEntries,
                manifestXml = parsed?.xml ?: "(Unable to decode AndroidManifest.xml)"
            )
        } catch (e: Throwable) {
            emptyError(apkPath, e.message ?: "Inspection failed")
        }
    }

    private fun emptyError(path: String, err: String) = ApkSummary(
        filePath = path, fileSize = 0L, packageName = "", versionName = "", versionCode = "",
        minSdk = "", targetSdk = "", compileSdk = "", appLabel = "", applicationClass = "",
        permissions = emptyList(), definedPermissions = emptyList(), activities = emptyList(),
        services = emptyList(), receivers = emptyList(), providers = emptyList(),
        signatures = emptyList(), dexFiles = emptyList(), abis = emptyMap(),
        totalEntries = 0, manifestXml = "", error = err
    )

    private fun certToInfo(scheme: String, der: ByteArray, x509: X509Certificate?): ApkSignatureInfo {
        val sha = MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }
        val md5 = MessageDigest.getInstance("MD5").digest(der).joinToString("") { "%02x".format(it) }
        return ApkSignatureInfo(
            scheme = scheme,
            certSha256 = sha,
            certMd5 = md5,
            certDerBytes = der.size,
            subject = x509?.subjectX500Principal?.name.orEmpty(),
            issuer = x509?.issuerX500Principal?.name.orEmpty()
        )
    }

    private fun parseApkSigBlock(file: File): List<ApkSignatureInfo> {
        val out = mutableListOf<ApkSignatureInfo>()
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                if (len < 64) return out
                val tailLen = minOf(len, 65557L).toInt()
                val tail = ByteArray(tailLen)
                raf.seek(len - tailLen)
                raf.readFully(tail)

                var eocd = -1
                for (i in tail.size - 22 downTo 0) {
                    if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4b.toByte() &&
                        tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()
                    ) {
                        eocd = i
                        break
                    }
                }
                if (eocd < 0) return out
                val cdOffset = ByteBuffer.wrap(tail, eocd + 16, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
                if (cdOffset < 32) return out
                val magic = ByteArray(16)
                raf.seek(cdOffset - 16)
                raf.readFully(magic)
                if (String(magic, Charsets.US_ASCII) != "APK Sig Block 42") return out

                raf.seek(cdOffset - 24)
                val blockSize = java.lang.Long.reverseBytes(raf.readLong())
                if (blockSize < 24 || blockSize > cdOffset) return out
                val blockStart = cdOffset - blockSize - 8
                val pairsLen = (blockSize - 24).toInt()
                val pairs = ByteArray(pairsLen)
                raf.seek(blockStart + 8)
                raf.readFully(pairs)

                val bb = ByteBuffer.wrap(pairs).order(ByteOrder.LITTLE_ENDIAN)
                while (bb.remaining() >= 12) {
                    val pLen = bb.long
                    if (pLen < 4 || pLen > bb.remaining()) break
                    val pId = bb.int
                    val valLen = (pLen - 4).toInt()
                    val valBytes = ByteArray(valLen)
                    bb.get(valBytes)

                    val schemeName = when (pId) {
                        0x7109871a -> "APK Signature Scheme v2"
                        0xf05368c0.toInt() -> "APK Signature Scheme v3"
                        0x1b93ad61 -> "APK Signature Scheme v3.1"
                        else -> null
                    } ?: continue

                    runCatching {
                        val sb = ByteBuffer.wrap(valBytes).order(ByteOrder.LITTLE_ENDIAN)
                        sb.int // signers seq len
                        sb.int // signer[0] len
                        val signedDataLen = sb.int
                        val signedData = ByteArray(signedDataLen)
                        sb.get(signedData)
                        val sd = ByteBuffer.wrap(signedData).order(ByteOrder.LITTLE_ENDIAN)
                        val digestsLen = sd.int
                        sd.position(sd.position() + digestsLen)
                        sd.int // certs seq len
                        val certLen = sd.int
                        val certDer = ByteArray(certLen)
                        sd.get(certDer)
                        val x509 = runCatching {
                            CertificateFactory.getInstance("X.509")
                                .generateCertificate(ByteArrayInputStream(certDer)) as? X509Certificate
                        }.getOrNull()
                        out.add(certToInfo(schemeName, certDer, x509))
                    }
                }
            }
        }
        return out
    }
}

data class ParsedManifest(
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val compileSdk: String,
    val appLabel: String,
    val applicationClass: String,
    val usesPermissions: List<String>,
    val definedPermissions: List<String>,
    val activities: List<String>,
    val services: List<String>,
    val receivers: List<String>,
    val providers: List<String>,
    val xml: String
)

private object AxmlDecoder {
    fun decode(bytes: ByteArray): ParsedManifest {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var off = 8
        var strings = emptyList<String>()
        val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        var indent = 0

        var pkg = ""
        var verName = ""
        var verCode = ""
        var minSdk = ""
        var targetSdk = ""
        var compileSdk = ""
        var appLabel = ""
        var appClass = ""
        val usesPerms = mutableListOf<String>()
        val defPerms = mutableListOf<String>()
        val activities = mutableListOf<String>()
        val services = mutableListOf<String>()
        val receivers = mutableListOf<String>()
        val providers = mutableListOf<String>()

        while (off + 8 <= bytes.size) {
            val type = bb.getShort(off).toInt() and 0xffff
            val headerSize = bb.getShort(off + 2).toInt() and 0xffff
            val chunkSize = bb.getInt(off + 4)
            if (chunkSize <= 0 || off + chunkSize > bytes.size) break

            when (type) {
                0x0001 -> strings = readStringPool(bytes, off, headerSize)
                0x0102 -> {
                    val nameIdx = bb.getInt(off + 20)
                    val attrStart = bb.getShort(off + 24).toInt() and 0xffff
                    val attrSize = bb.getShort(off + 26).toInt() and 0xffff
                    val attrCount = bb.getShort(off + 28).toInt() and 0xffff
                    val tag = strings.getOrElse(nameIdx) { "tag_$nameIdx" }

                    val attrs = linkedMapOf<String, String>()
                    var ap = off + 16 + attrStart
                    for (i in 0 until attrCount) {
                        if (ap + 20 > bytes.size) break
                        val aNameIdx = bb.getInt(ap + 4)
                        val aRawIdx = bb.getInt(ap + 8)
                        val aType = bb.get(ap + 15).toInt() and 0xff
                        val aData = bb.getInt(ap + 16)
                        val key = strings.getOrElse(aNameIdx) { "attr_$aNameIdx" }
                        val value = when {
                            aRawIdx in strings.indices -> strings[aRawIdx]
                            aType == 0x03 && aData in strings.indices -> strings[aData]
                            aType == 0x01 -> "@0x${Integer.toHexString(aData)}"
                            aType == 0x10 -> aData.toString()
                            aType == 0x11 -> "0x${Integer.toHexString(aData)}"
                            aType == 0x12 -> (aData != 0).toString()
                            else -> "0x${Integer.toHexString(aData)}"
                        }
                        attrs[key] = value
                        ap += attrSize
                    }

                    when (tag) {
                        "manifest" -> {
                            pkg = attrs["package"].orEmpty()
                            verName = attrs["versionName"].orEmpty()
                            verCode = attrs["versionCode"].orEmpty()
                            compileSdk = attrs["compileSdkVersion"].orEmpty()
                        }
                        "uses-sdk" -> {
                            minSdk = attrs["minSdkVersion"].orEmpty()
                            targetSdk = attrs["targetSdkVersion"].orEmpty()
                        }
                        "application" -> {
                            appLabel = attrs["label"].orEmpty()
                            appClass = attrs["name"].orEmpty()
                        }
                        "uses-permission" -> attrs["name"]?.let(usesPerms::add)
                        "permission" -> attrs["name"]?.let(defPerms::add)
                        "activity", "activity-alias" -> attrs["name"]?.let(activities::add)
                        "service" -> attrs["name"]?.let(services::add)
                        "receiver" -> attrs["name"]?.let(receivers::add)
                        "provider" -> {
                            val n = attrs["name"].orEmpty()
                            val auth = attrs["authorities"].orEmpty()
                            providers.add(if (auth.isNotEmpty()) "$n ($auth)" else n)
                        }
                    }

                    if (xml.length < 180_000) {
                        xml.append("  ".repeat(indent.coerceAtMost(10))).append('<').append(tag)
                        for ((k, v) in attrs) {
                            xml.append(' ').append(k).append("=\"").append(v).append('"')
                        }
                        xml.append(">\n")
                    }
                    indent++
                }
                0x0103 -> {
                    indent = (indent - 1).coerceAtLeast(0)
                    val nameIdx = bb.getInt(off + 20)
                    val tag = strings.getOrElse(nameIdx) { "tag_$nameIdx" }
                    if (xml.length < 180_000) {
                        xml.append("  ".repeat(indent.coerceAtMost(10))).append("</").append(tag).append(">\n")
                    }
                }
            }
            off += chunkSize
        }

        return ParsedManifest(
            packageName = pkg,
            versionName = verName,
            versionCode = verCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            compileSdk = compileSdk,
            appLabel = appLabel,
            applicationClass = appClass,
            usesPermissions = usesPerms,
            definedPermissions = defPerms,
            activities = activities,
            services = services,
            receivers = receivers,
            providers = providers,
            xml = xml.toString()
        )
    }

    private fun readStringPool(bytes: ByteArray, start: Int, headerSize: Int): List<String> {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val count = bb.getInt(start + 8)
        val flags = bb.getInt(start + 16)
        val stringsStart = bb.getInt(start + 20)
        val isUtf8 = (flags and 0x100) != 0
        val maxReasonable = ((stringsStart - headerSize) / 4).coerceAtLeast(0)
        val safeCount = count.coerceIn(0, maxReasonable)
        val base = start + stringsStart
        val out = ArrayList<String>(safeCount)
        for (i in 0 until safeCount) {
            val sOff = bb.getInt(start + headerSize + i * 4)
            var p = base + sOff
            if (p < 0 || p >= bytes.size) {
                out.add("")
                continue
            }
            try {
                if (isUtf8) {
                    val u16l = bytes[p].toInt() and 0xff; p++
                    if ((u16l and 0x80) != 0) p++
                    var bl = bytes[p].toInt() and 0xff; p++
                    if ((bl and 0x80) != 0) {
                        bl = ((bl and 0x7f) shl 8) or (bytes[p].toInt() and 0xff); p++
                    }
                    if (p + bl <= bytes.size) {
                        out.add(String(bytes, p, bl, Charsets.UTF_8))
                    } else out.add("")
                } else {
                    var ul = bb.getShort(p).toInt() and 0xffff; p += 2
                    if ((ul and 0x8000) != 0) {
                        ul = ((ul and 0x7fff) shl 16) or (bb.getShort(p).toInt() and 0xffff); p += 2
                    }
                    val byteLen = ul * 2
                    if (p + byteLen <= bytes.size) {
                        out.add(String(bytes, p, byteLen, Charsets.UTF_16LE))
                    } else out.add("")
                }
            } catch (_: Throwable) {
                out.add("")
            }
        }
        return out
    }
}
