package com.faizan.fileforge.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.faizan.fileforge.model.NetProtocol
import com.faizan.fileforge.model.NetworkConnection
import com.faizan.fileforge.model.RemoteEntry
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPSClient
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.util.EnumSet
import java.util.Properties
import java.util.Vector
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

class NetworkStore(context: Context) {
    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "fileforge_net_enc",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("fileforge_net", Context.MODE_PRIVATE)
    }

    fun load(): List<NetworkConnection> {
        val raw = prefs.getString("connections", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                NetworkConnection(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    protocol = NetProtocol.valueOf(o.getString("protocol")),
                    host = o.getString("host"),
                    port = o.getInt("port"),
                    username = o.optString("username", ""),
                    password = o.optString("password", ""),
                    basePath = o.optString("basePath", "/"),
                    shareName = o.optString("shareName", ""),
                    useHttps = o.optBoolean("useHttps", true)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(list: List<NetworkConnection>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("protocol", it.protocol.name)
                put("host", it.host)
                put("port", it.port)
                put("username", it.username)
                put("password", it.password)
                put("basePath", it.basePath)
                put("shareName", it.shareName)
                put("useHttps", it.useHttps)
            })
        }
        prefs.edit().putString("connections", arr.toString()).apply()
    }
}

object NetworkClients {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun list(conn: NetworkConnection, remotePath: String): Result<List<RemoteEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (conn.protocol) {
                    NetProtocol.FTP, NetProtocol.FTPS -> listFtp(conn, remotePath)
                    NetProtocol.SFTP -> listSftp(conn, remotePath)
                    NetProtocol.WEBDAV -> listWebDav(conn, remotePath)
                    NetProtocol.SMB -> listSmb(conn, remotePath)
                }
            }
        }

    suspend fun download(conn: NetworkConnection, remotePath: String, localDest: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                localDest.parentFile?.mkdirs()
                when (conn.protocol) {
                    NetProtocol.FTP, NetProtocol.FTPS -> downloadFtp(conn, remotePath, localDest)
                    NetProtocol.SFTP -> downloadSftp(conn, remotePath, localDest)
                    NetProtocol.WEBDAV -> downloadWebDav(conn, remotePath, localDest)
                    NetProtocol.SMB -> downloadSmb(conn, remotePath, localDest)
                }
                localDest
            }
        }

    suspend fun upload(conn: NetworkConnection, localSrc: File, remotePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (conn.protocol) {
                    NetProtocol.FTP, NetProtocol.FTPS -> uploadFtp(conn, localSrc, remotePath)
                    NetProtocol.SFTP -> uploadSftp(conn, localSrc, remotePath)
                    NetProtocol.WEBDAV -> uploadWebDav(conn, localSrc, remotePath)
                    NetProtocol.SMB -> uploadSmb(conn, localSrc, remotePath)
                }
                Unit
            }
        }

    suspend fun delete(conn: NetworkConnection, remotePath: String, isDir: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                when (conn.protocol) {
                    NetProtocol.FTP, NetProtocol.FTPS -> withFtp(conn) { c ->
                        if (isDir) c.removeDirectory(remotePath) else c.deleteFile(remotePath)
                    }
                    NetProtocol.SFTP -> withSftp(conn) { s ->
                        if (isDir) s.rmdir(remotePath) else s.rm(remotePath)
                    }
                    NetProtocol.WEBDAV -> {
                        val req = davRequest(conn, remotePath).delete().build()
                        httpClient.newCall(req).execute().use { r ->
                            if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                        }
                    }
                    NetProtocol.SMB -> withSmb(conn) { share ->
                        val p = remotePath.trimStart('/').replace('/', '\\')
                        if (isDir) share.rmdir(p, true) else share.rm(p)
                    }
                }
                Unit
            }
        }

    // --- FTP / FTPS ---
    private fun <T> withFtp(conn: NetworkConnection, block: (FTPClient) -> T): T {
        val c = if (conn.protocol == NetProtocol.FTPS) FTPSClient(false) else FTPClient()
        c.connectTimeout = 15_000
        c.controlEncoding = "UTF-8"
        try {
            c.connect(conn.host, conn.port)
            val user = conn.username.ifBlank { "anonymous" }
            if (!c.login(user, conn.password)) throw IllegalStateException("FTP login failed: ${c.replyString}")
            c.enterLocalPassiveMode()
            c.setFileType(FTP.BINARY_FILE_TYPE)
            if (c is FTPSClient) {
                c.execPBSZ(0)
                c.execPROT("P")
            }
            return block(c)
        } finally {
            runCatching { if (c.isConnected) { c.logout(); c.disconnect() } }
        }
    }

    private fun listFtp(conn: NetworkConnection, path: String): List<RemoteEntry> = withFtp(conn) { c ->
        val clean = if (path.endsWith("/")) path else "$path/"
        c.listFiles(path)
            .filter { it.name != "." && it.name != ".." }
            .map {
                RemoteEntry(
                    name = it.name,
                    path = "$clean${it.name}",
                    isDirectory = it.isDirectory,
                    size = if (it.isDirectory) 0L else it.size,
                    lastModified = it.timestamp?.timeInMillis ?: 0L
                )
            }
            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun downloadFtp(conn: NetworkConnection, remotePath: String, dest: File) = withFtp(conn) { c ->
        FileOutputStream(dest).use { fos ->
            if (!c.retrieveFile(remotePath, fos)) throw IllegalStateException("FTP download failed: ${c.replyString}")
        }
    }

    private fun uploadFtp(conn: NetworkConnection, src: File, remotePath: String) = withFtp(conn) { c ->
        FileInputStream(src).use { fis ->
            if (!c.storeFile(remotePath, fis)) throw IllegalStateException("FTP upload failed: ${c.replyString}")
        }
    }

    // --- SFTP ---
    private fun <T> withSftp(conn: NetworkConnection, block: (ChannelSftp) -> T): T {
        val jsch = JSch()
        val session = jsch.getSession(conn.username, conn.host, conn.port)
        session.setPassword(conn.password)
        session.setConfig(Properties().apply { put("StrictHostKeyChecking", "no") })
        session.connect(15_000)
        val ch = session.openChannel("sftp") as ChannelSftp
        ch.connect(15_000)
        return try {
            block(ch)
        } finally {
            runCatching { ch.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private fun listSftp(conn: NetworkConnection, path: String): List<RemoteEntry> = withSftp(conn) { s ->
        val clean = if (path.endsWith("/")) path else "$path/"
        @Suppress("UNCHECKED_CAST")
        val vec = s.ls(path) as Vector<ChannelSftp.LsEntry>
        vec.filter { it.filename != "." && it.filename != ".." }
            .map {
                RemoteEntry(
                    name = it.filename,
                    path = "$clean${it.filename}",
                    isDirectory = it.attrs.isDir,
                    size = if (it.attrs.isDir) 0L else it.attrs.size,
                    lastModified = it.attrs.mTime.toLong() * 1000L
                )
            }
            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun downloadSftp(conn: NetworkConnection, remotePath: String, dest: File) = withSftp(conn) { s ->
        FileOutputStream(dest).use { fos -> s.get(remotePath, fos) }
    }

    private fun uploadSftp(conn: NetworkConnection, src: File, remotePath: String) = withSftp(conn) { s ->
        FileInputStream(src).use { fis -> s.put(fis, remotePath) }
    }

    // --- WebDAV ---
    private fun davUrl(conn: NetworkConnection, path: String): String {
        val scheme = if (conn.useHttps) "https" else "http"
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$scheme://${conn.host}:${conn.port}$cleanPath"
    }

    private fun davRequest(conn: NetworkConnection, path: String): Request.Builder {
        val b = Request.Builder().url(davUrl(conn, path))
        if (conn.username.isNotBlank()) {
            b.header("Authorization", Credentials.basic(conn.username, conn.password))
        }
        return b
    }

    private fun listWebDav(conn: NetworkConnection, path: String): List<RemoteEntry> {
        val body = """<?xml version="1.0" encoding="utf-8" ?><D:propfind xmlns:D="DAV:"><D:prop><D:displayname/><D:getcontentlength/><D:getlastmodified/><D:resourcetype/></D:prop></D:propfind>"""
        val req = davRequest(conn, path)
            .header("Depth", "1")
            .method("PROPFIND", body.toRequestBody("application/xml".toMediaType()))
            .build()
        val xmlStr = httpClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful && r.code != 207) throw IllegalStateException("WebDAV HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xmlStr.toByteArray(Charsets.UTF_8)))
        val nodes = doc.getElementsByTagNameNS("*", "response")
        val normReq = path.trimEnd('/').ifEmpty { "/" }
        val out = mutableListOf<RemoteEntry>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val href = el.getElementsByTagNameNS("*", "href").item(0)?.textContent.orEmpty()
            val decodedPath = runCatching { URI(href).path }.getOrDefault(href).trimEnd('/').ifEmpty { "/" }
            if (decodedPath == normReq) continue
            val isDir = el.getElementsByTagNameNS("*", "collection").length > 0
            val size = el.getElementsByTagNameNS("*", "getcontentlength").item(0)?.textContent?.toLongOrNull() ?: 0L
            val name = el.getElementsByTagNameNS("*", "displayname").item(0)?.textContent?.takeIf { it.isNotBlank() }
                ?: decodedPath.substringAfterLast('/')
            out.add(RemoteEntry(name, decodedPath, isDir, if (isDir) 0L else size, 0L))
        }
        return out.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun downloadWebDav(conn: NetworkConnection, remotePath: String, dest: File) {
        val req = davRequest(conn, remotePath).get().build()
        httpClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("WebDAV GET HTTP ${r.code}")
            FileOutputStream(dest).use { fos -> r.body?.byteStream()?.copyTo(fos) }
        }
    }

    private fun uploadWebDav(conn: NetworkConnection, src: File, remotePath: String) {
        val req = davRequest(conn, remotePath)
            .put(src.asRequestBody("application/octet-stream".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("WebDAV PUT HTTP ${r.code}")
        }
    }

    // --- SMB2/3 ---
    private fun <T> withSmb(conn: NetworkConnection, block: (DiskShare) -> T): T {
        val client = SMBClient()
        val connection = client.connect(conn.host, conn.port)
        try {
            val auth = if (conn.username.isBlank()) AuthenticationContext.guest()
            else AuthenticationContext(conn.username, conn.password.toCharArray(), "")
            val session = connection.authenticate(auth)
            val share = session.connectShare(conn.shareName) as DiskShare
            try {
                return block(share)
            } finally {
                runCatching { share.close() }
                runCatching { session.close() }
            }
        } finally {
            runCatching { connection.close() }
            runCatching { client.close() }
        }
    }

    private fun listSmb(conn: NetworkConnection, path: String): List<RemoteEntry> = withSmb(conn) { share ->
        val rel = path.trim('/').replace('/', '\\')
        val cleanPrefix = if (path.endsWith("/")) path else "$path/"
        share.list(rel)
            .filter { it.fileName != "." && it.fileName != ".." }
            .map {
                val isDir = (it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                RemoteEntry(
                    name = it.fileName,
                    path = "$cleanPrefix${it.fileName}",
                    isDirectory = isDir,
                    size = if (isDir) 0L else it.endOfFile,
                    lastModified = it.lastWriteTime.toEpochMillis()
                )
            }
            .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private fun downloadSmb(conn: NetworkConnection, remotePath: String, dest: File) = withSmb(conn) { share ->
        val rel = remotePath.trimStart('/').replace('/', '\\')
        share.openFile(
            rel,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null
        ).use { f ->
            FileOutputStream(dest).use { fos -> f.inputStream.copyTo(fos) }
        }
    }

    private fun uploadSmb(conn: NetworkConnection, src: File, remotePath: String) = withSmb(conn) { share ->
        val rel = remotePath.trimStart('/').replace('/', '\\')
        share.openFile(
            rel,
            EnumSet.of(AccessMask.GENERIC_WRITE),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OVERWRITE_IF,
            null
        ).use { f ->
            FileInputStream(src).use { fis -> f.outputStream.use { os -> fis.copyTo(os) } }
        }
    }
}
