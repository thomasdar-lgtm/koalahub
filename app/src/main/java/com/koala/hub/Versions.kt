package com.koala.hub

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Versions {
    private const val GITHUB = "https://github.com/thomasdar-lgtm"

    fun plusRecente(a: String, b: String): Boolean {
        val x = a.split(".").map { it.toIntOrNull() ?: 0 }
        val y = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }

    /** « v1.22.0 » et « apk-1.0.0 » donnent 1.22.0 et 1.0.0. */
    fun numero(etiquette: String) = Regex("""\d+(\.\d+)*""").find(etiquette)?.value

    /** « Koalants 1.3.1 : logo de Thomas » donne « Logo de Thomas ». */
    fun nettoyer(message: String): String =
        message.lineSequence().first().trim()
            .replace(Regex("""^[^:]{0,24}\d+(\.\d+)+\s*:\s*"""), "")
            .replaceFirstChar { it.uppercase() }

    private fun ouvrir(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000; readTimeout = 20000
        setRequestProperty("User-Agent", "Koalahub")
    }

    private fun texte(url: String): String {
        val c = ouvrir(url)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }

    /**
     * Étiquette et version de la dernière publication. On lit la redirection de la page
     * « releases/latest », qui n'est pas soumise au quota de l'API GitHub.
     */
    fun derniere(app: App): Pair<String, String>? {
        val c = ouvrir("$GITHUB/${app.depot}/releases/latest")
        c.instanceFollowRedirects = false
        c.requestMethod = "HEAD"
        val lieu = try {
            if (c.responseCode !in 300..399) throw IOException("HTTP ${c.responseCode}")
            c.getHeaderField("Location") ?: ""
        } finally { c.disconnect() }
        if ("/releases/tag/" !in lieu) return null
        val etiquette = lieu.substringAfter("/releases/tag/")
        val version = if (app.fichierVersion != null) {
            texte(adresse(app, etiquette, app.fichierVersion)).trim().substringAfter(' ').trim()
        } else numero(etiquette)
        return version?.takeIf { it.isNotEmpty() }?.let { etiquette to it }
    }

    /** Vrai si le fichier est joint à la publication (il peut arriver après elle, ou jamais si sa compilation a échoué). */
    fun present(app: App, etiquette: String, fichier: String): Boolean {
        val c = ouvrir(adresse(app, etiquette, fichier))
        c.instanceFollowRedirects = false
        c.requestMethod = "HEAD"
        try {
            return when (c.responseCode) {
                in 200..399 -> true
                404 -> false
                else -> throw IOException("HTTP ${c.responseCode}")
            }
        } finally { c.disconnect() }
    }

    fun adresse(app: App, etiquette: String, fichier: String) = "$GITHUB/${app.depot}/releases/download/$etiquette/$fichier"

    /** Ce qui change, d'après le message de la version publiée. Vide si indisponible. */
    fun note(app: App, etiquette: String): String {
        if (app.fichierVersion != null) return ""
        return runCatching {
            nettoyer(JSONObject(texte("https://api.github.com/repos/thomasdar-lgtm/${app.depot}/commits/$etiquette")).getJSONObject("commit").getString("message"))
        }.getOrDefault("")
    }

    fun telecharger(url: String, f: File, avance: (Float) -> Unit) {
        val c = ouvrir(url)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            var fait = 0L; var dernier = 0
            c.inputStream.use { entree ->
                f.outputStream().use { sortie ->
                    val tampon = ByteArray(64 * 1024)
                    while (true) {
                        val n = entree.read(tampon)
                        if (n < 0) break
                        sortie.write(tampon, 0, n)
                        fait += n
                        if (total > 0) {
                            val p = (fait * 100 / total).toInt()
                            if (p != dernier) { dernier = p; avance(p / 100f) }
                        }
                    }
                }
            }
            if (total > 0 && fait != total) throw IOException("Téléchargement incomplet")
        } finally { c.disconnect() }
    }
}
