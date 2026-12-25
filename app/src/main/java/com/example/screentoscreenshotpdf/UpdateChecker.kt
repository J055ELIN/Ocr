package com.example.screentoscreenshotpdf

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.AsyncTask
import android.widget.Toast
import com.example.screentoscreenshotpdf.databinding.ActivityMainBinding
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * UpdateChecker — Vérifie les mises à jour au lancement de l'app.
 *
 * Lit un manifeste update.json servi par le Filebrowser (ou tout hôte HTTPS).
 * Si le versionCode servi est supérieur à celui installé, propose une mise à jour.
 *
 * Contrat du manifeste (SOP §8) :
 *   {
 *     "versionCode": 2,
 *     "versionName": "1.1",
 *     "apkUrl": "https://.../api/public/dl/<HASH>",
 *     "sha256": "<sha256 de l'APK servie>",
 *     "notes": "...",
 *     "buildTime": "..."
 *   }
 *
 * Règle d'or 10 : l'APK est publiée AVANT le manifeste.
 * Règle d'or 4 : versionCode est le seul critère de comparaison.
 */
object UpdateChecker {

    private const val MANIFEST_URL = "https://VOTRE_FILEBROWSER/api/raw/update.json"

    /**
     * Lance la vérification asynchrone. À appeler depuis MainActivity.onCreate.
     */
    fun check(context: Context, installedVersionCode: Int, installedVersionName: String) {
        AsyncTask.execute {
            val result = fetchManifest()
            if (result == null) return@execute

            val remoteVersionCode = result["versionCode"] as? Int ?: 0
            if (remoteVersionCode > installedVersionCode) {
                val remoteVersionName = result["versionName"] as? String ?: "?"
                val apkUrl = result["apkUrl"] as? String ?: ""
                val notes = result["notes"] as? String ?: ""

                (context as? Activity)?.runOnUiThread {
                    showUpdateDialog(
                        context,
                        remoteVersionName,
                        notes,
                        apkUrl
                    )
                }
            }
        }
    }

    private fun fetchManifest(): Map<String, Any>? {
        return try {
            val url = URL(MANIFEST_URL)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000

            if (conn.responseCode != 200) {
                null
            } else {
                val reader = BufferedReader(InputStreamReader(conn.inputStream))
                val json = reader.readText()
                reader.close()
                parseSimpleJson(json)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Parser JSON minimaliste (évite d'ajouter une dépendance juste pour ça)
    private fun parseSimpleJson(json: String): Map<String, Any>? {
        val result = mutableMapOf<String, Any>()
        var idx = 0
        while (idx < json.length) {
            // Trouver la prochaine clé
            idx = indexOfChar(json, '"', idx) ?: break
            idx++
            val keyEnd = indexOfChar(json, '"', idx) ?: break
            val key = json.substring(idx, keyEnd)
            idx = keyEnd + 1

            // Sauter les deux-points et espaces
            while (idx < json.length && (json[idx] == ':' || json[idx] == ' ')) idx++

            // Valeur
            if (idx < json.length && json[idx] == '"') {
                idx++
                val valEnd = indexOfChar(json, '"', idx) ?: break
                result[key] = json.substring(idx, valEnd)
                idx = valEnd + 1
            } else {
                // Nombre
                val numStart = idx
                while (idx < json.length && Character.isDigit(json[idx])) idx++
                if (idx > numStart) {
                    result[key] = json.substring(numStart, idx).toInt()
                }
            }

            // Sauter virgule / accolade fermante
            while (idx < json.length && json[idx] != '"') idx++
        }
        return if (result.isEmpty()) null else result
    }

    private fun indexOfChar(s: String, c: Char, from: Int): Int? {
        for (i in from until s.length) {
            if (s[i] == c) return i
        }
        return null
    }

    private fun showUpdateDialog(
        context: Context,
        remoteVersionName: String,
        notes: String,
        apkUrl: String
    ) {
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Mise à jour disponible")
        builder.setMessage("Version $remoteVersionName est disponible.\n\n$notes\n\nVoulez-vous télécharger et installer maintenant ?")
        builder.setPositiveButton("Télécharger") { _, _ ->
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        builder.setNegativeButton("Plus tard") { _, _ ->
            Toast.makeText(context, "Mise à jour reportée", Toast.LENGTH_SHORT).show()
        }
        builder.setCancelable(false)
        builder.show()
    }
}
