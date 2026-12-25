package com.faizan.fileforge.core

import android.content.Context
import com.android.apksig.ApkSigner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date

object ApkSignerEngine {

    private val bcProvider by lazy { BouncyCastleProvider() }

    fun keystoreDir(context: Context): File = File(context.filesDir, "keystores").apply { mkdirs() }

    fun listKeystores(context: Context): List<File> =
        keystoreDir(context).listFiles()
            ?.filter { it.isFile && (it.extension.lowercase() in setOf("p12", "pfx", "jks", "bks")) }
            ?.sortedBy { it.name }
            .orEmpty()

    suspend fun generateKeystore(
        context: Context,
        fileName: String,
        alias: String,
        password: String,
        commonName: String,
        organization: String,
        yearsValid: Int = 25
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = if (fileName.endsWith(".p12")) fileName else "$fileName.p12"
            val outFile = File(keystoreDir(context), cleanName)
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, SecureRandom())
            val kp = kpg.generateKeyPair()

            val dn = X500Name("CN=${commonName.ifBlank { "FileForge" }}, O=${organization.ifBlank { "Personal" }}, C=IN")
            val now = System.currentTimeMillis()
            val notBefore = Date(now - 60_000L)
            val notAfter = Date(now + yearsValid.toLong() * 365L * 24L * 3600L * 1000L)
            val serial = BigInteger(128, SecureRandom()).abs()

            val builder = JcaX509v3CertificateBuilder(dn, serial, notBefore, notAfter, dn, kp.public)
            val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(bcProvider).build(kp.private)
            val cert = JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(builder.build(signer))

            val ks = KeyStore.getInstance("PKCS12")
            ks.load(null, null)
            ks.setKeyEntry(alias, kp.private, password.toCharArray(), arrayOf(cert))
            FileOutputStream(outFile).use { fos -> ks.store(fos, password.toCharArray()) }

            val sha = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }
            outFile to sha
        }
    }

    suspend fun signApk(
        inputApkPath: String,
        outputApkPath: String,
        keystoreFile: File,
        storePassword: String,
        alias: String,
        keyPassword: String,
        enableV1: Boolean = true,
        enableV2: Boolean = true,
        enableV3: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val inFile = File(inputApkPath)
            if (!inFile.exists()) throw IllegalStateException("Input APK not found")
            val outFile = File(outputApkPath)
            outFile.parentFile?.mkdirs()

            val ksType = when (keystoreFile.extension.lowercase()) {
                "p12", "pfx" -> "PKCS12"
                "bks" -> "BKS"
                else -> KeyStore.getDefaultType()
            }
            val ks = KeyStore.getInstance(ksType)
            FileInputStream(keystoreFile).use { fis ->
                ks.load(fis, storePassword.toCharArray())
            }
            val resolvedAlias = alias.ifBlank { ks.aliases().nextElement() }
            val key = ks.getKey(resolvedAlias, keyPassword.ifBlank { storePassword }.toCharArray()) as? PrivateKey
                ?: throw IllegalStateException("Private key not found for alias '$resolvedAlias'")
            val chain = ks.getCertificateChain(resolvedAlias)?.mapNotNull { it as? X509Certificate }
                ?: throw IllegalStateException("Certificate chain missing for alias '$resolvedAlias'")

            val signerConfig = ApkSigner.SignerConfig.Builder(resolvedAlias, key, chain).build()
            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(inFile)
                .setOutputApk(outFile)
                .setV1SigningEnabled(enableV1)
                .setV2SigningEnabled(enableV2)
                .setV3SigningEnabled(enableV3)
                .build()
                .sign()

            val sha = MessageDigest.getInstance("SHA-256").digest(chain.first().encoded)
                .joinToString("") { "%02x".format(it) }
            "Signed → ${outFile.name} (SHA-256: ${sha.take(16)}…)"
        }
    }
}
