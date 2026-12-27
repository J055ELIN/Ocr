package com.example.screentoscreenshotpdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Mise à jour depuis le dépôt GitHub :
 *  - update.json (branche main) annonce versionCode, versionName, apkUrl, sha256, notes ;
 *  - l'APK est téléchargée depuis une Release GitHub, vérifiée par SHA-256, puis installée.
 */
object UpdateChecker {

    const val MANIFEST_URL = "https://raw.githubusercontent.com/J055ELIN/Ocr/main/update.json"

    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com"
    )

    data class Manifest(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val sha256: String,
        val notes: String
    )

    fun installedVersionCode(context: Context): Int {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        return PackageInfoCompat.getLongVersionCode(pi).toInt()
    }

    /** Lit le manifeste. Lève une IOException en cas d'échec réseau ou de format invalide. */
    fun fetchManifest(): Manifest {
        val json = JSONObject(httpGetString(MANIFEST_URL))
        val m = Manifest(
            versionCode = json.getInt("versionCode"),
            versionName = json.optString("versionName", ""),
            apkUrl = json.getString("apkUrl"),
            sha256 = json.getString("sha256").lowercase(),
            notes = json.optString("notes", "")
        )
        requireAllowedUrl(m.apkUrl)
        if (m.sha256.length != 64) throw IOException("sha256 invalide dans le manifeste")
        return m
    }

    /** Télécharge l'APK dans le cache privé, vérifie son SHA-256 et renvoie le fichier. */
    fun download(context: Context, m: Manifest): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "update.apk")
        out.delete()

        var url = m.apkUrl
        var redirects = 0
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: throw IOException("redirection sans cible")
                url = URL(URL(url), loc).toString()
                requireAllowedUrl(url)
                conn.disconnect()
                if (++redirects > 5) throw IOException("trop de redirections")
                continue
            }
            if (code != 200) throw IOException("téléchargement refusé (HTTP $code)")
            break
        }

        val digest = MessageDigest.getInstance("SHA-256")
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    digest.update(buf, 0, n)
                }
            }
        }
        conn.disconnect()

        val got = digest.digest().joinToString("") { "%02x".format(it) }
        if (got != m.sha256) {
            out.delete()
            throw IOException("empreinte SHA-256 incorrecte, installation annulée")
        }
        return out
    }

    /** Ouvre l'installateur Android sur l'APK vérifiée. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun canInstallUnknownApps(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun requireAllowedUrl(url: String) {
        val u = Uri.parse(url)
        if (u.scheme != "https" || u.host !in ALLOWED_HOSTS) throw IOException("adresse non autorisée : ${u.host}")
    }

    private fun httpGetString(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            if (conn.responseCode != 200) throw IOException("manifeste indisponible (HTTP ${conn.responseCode})")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
