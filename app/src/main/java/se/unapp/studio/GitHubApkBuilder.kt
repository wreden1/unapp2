package se.unapp.studio

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.util.zip.ZipInputStream

/**
 * Uploads a generated project to this repository, starts the GitHub Actions
 * workflow and downloads the resulting APK. The PAT is encrypted with Android Keystore.
 */
object GitHubApkBuilder {
    private const val PREFS = "github_build_settings"
    private const val TOKEN_KEY = "encrypted_token"
    private const val KEY_ALIAS = "unapp_github_pat_v1"
    private const val REPO = "wreden1/unapp2"
    private const val API = "https://api.github.com"

    fun hasToken(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(TOKEN_KEY)

    fun saveToken(context: Context, token: String) {
        require(token.startsWith("github_pat_") || token.startsWith("ghp_")) {
            "Ange en GitHub-token som börjar med github_pat_ eller ghp_."
        }
        val secret = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        val encoded = Base64.encodeToString(packed, Base64.NO_WRAP)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(TOKEN_KEY, encoded).apply()
    }

    fun clearToken(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(TOKEN_KEY).apply()
    }

    private fun readToken(context: Context): String {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(TOKEN_KEY, null) ?: error("Anslut GitHub först.")
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = packed.copyOfRange(0, 12)
        val data = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    suspend fun verifyConnection(context: Context) = withContext(Dispatchers.IO) {
        val token = readToken(context)
        request("$API/repos/$REPO", "GET", token)
        request("$API/repos/$REPO/actions/workflows/build-generated-apk.yml", "GET", token)
    }

    suspend fun buildAndDownload(
        context: Context,
        projectDirectory: File,
        packageName: String,
        report: (String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val token = readToken(context)
        val slug = packageName.substringAfterLast('.').replace(Regex("[^A-Za-z0-9_-]"), "")
            .ifBlank { "app" }.take(35)
        val buildId = "$slug-${System.currentTimeMillis()}"
        val projectPath = "generated-apps/$buildId"
        val branch = "build-app-$buildId"
        val repoApi = "$API/repos/$REPO"
        val mainRef = JSONObject(request("$repoApi/git/ref/heads/main", "GET", token))
        val mainSha = mainRef.getJSONObject("object").getString("sha")
        request("$repoApi/git/refs", "POST", token,
            JSONObject().put("ref", "refs/heads/$branch").put("sha", mainSha).toString())
        val base = "$repoApi/contents"

        val files = projectDirectory.walkTopDown().filter { it.isFile }.toList()
        require(files.isNotEmpty()) { "Projektmappen är tom." }
        files.forEachIndexed { index, file ->
            val relative = file.relativeTo(projectDirectory).invariantSeparatorsPath
            val remotePath = "$projectPath/$relative"
            withContext(Dispatchers.Main) { report("Laddar upp projektfiler: ${index + 1}/${files.size}") }
            val body = JSONObject().apply {
                put("message", "Add generated app file: $relative")
                put("branch", branch)
                put("content", Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            }
            request("$base/${encodePath(remotePath)}", "PUT", token, body.toString())
        }

        withContext(Dispatchers.Main) { report("Startar APK-bygget i GitHub Actions...") }
        request(
            "$API/repos/$REPO/actions/workflows/build-generated-apk.yml/dispatches",
            "POST",
            token,
            JSONObject().put("ref", branch)
                .put("inputs", JSONObject().put("project_path", projectPath)).toString()
        )
        val startedAt = System.currentTimeMillis() - 10_000L
        var runId: Long? = null
        var runStatus = ""
        var conclusion = ""
        for (attempt in 0 until 90) {
            delay(5_000)
            val runs = JSONObject(request(
                "$API/repos/$REPO/actions/workflows/build-generated-apk.yml/runs?branch=$branch&event=workflow_dispatch&per_page=10",
                "GET", token
            ))
            val array = runs.optJSONArray("workflow_runs") ?: JSONArray()
            val candidate = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                .firstOrNull {
                    val created = runCatching {
                        java.time.Instant.parse(it.optString("created_at")).toEpochMilli()
                    }.getOrDefault(0L)
                    created >= startedAt
                }
            if (candidate != null) {
                runId = candidate.optLong("id")
                runStatus = candidate.optString("status")
                conclusion = candidate.optString("conclusion")
            }
            withContext(Dispatchers.Main) { report(if (runId == null) "Väntar på att bygget ska starta..." else "Bygger APK... (${runStatus})") }
            if (runStatus == "completed") break
        }
        val completedRunId = runId ?: error("Hittade inte GitHub-bygget. Kontrollera att token har behörigheten Actions: read/write.")
        check(runStatus == "completed") { "APK-bygget tar längre tid än väntat. Öppna GitHub Actions för att kontrollera status." }
        check(conclusion == "success") { "GitHub kunde inte bygga appen. Öppna byggloggen i GitHub Actions för felorsaken." }

        withContext(Dispatchers.Main) { report("Hämtar den färdiga APK-filen...") }
        val artifacts = JSONObject(request(
            "$API/repos/$REPO/actions/runs/$completedRunId/artifacts",
            "GET", token
        )).optJSONArray("artifacts") ?: JSONArray()
        val artifact = (0 until artifacts.length()).mapNotNull { artifacts.optJSONObject(it) }
            .firstOrNull { it.optString("name") == "generated-app-debug-apk" && !it.optBoolean("expired") }
            ?: error("Bygget lyckades men APK-artefakten hittades inte.")
        val zipBytes = downloadArtifact(artifact.optString("archive_download_url"), token)
        val outputDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "built_apks")
            .apply { mkdirs() }
        var apk: File? = null
        ZipInputStream(zipBytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                    val target = File(outputDir, "$slug-debug.apk")
                    target.outputStream().use { out -> zip.copyTo(out) }
                    apk = target
                    break
                }
                zip.closeEntry()
            }
        }
        val completedApk = apk ?: error("APK-filen saknades i GitHub-artefakten.")
        runCatching { request("$repoApi/git/refs/heads/$branch", "DELETE", token) }
        completedApk
    }

    private fun encodePath(path: String): String =
        path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun request(url: String, method: String, token: String, body: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(response).optString("message") }.getOrDefault(response)
                val endpoint = runCatching { URL(url).path }.getOrDefault("okänd adress")
                error("GitHub API ($code) vid $method $endpoint: $message")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadArtifact(url: String, token: String): ByteArray {
        val apiConnection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 30_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        val location: String
        try {
            val code = apiConnection.responseCode
            if (code !in 300..399) error("GitHub kunde inte skapa nedladdningslänken ($code).")
            location = apiConnection.getHeaderField("Location")
                ?: error("GitHub returnerade ingen nedladdningslänk.")
        } finally {
            apiConnection.disconnect()
        }
        val download = (URL(location).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
        }
        try {
            check(download.responseCode in 200..299) { "Nedladdningen av APK-artefakten misslyckades." }
            return download.inputStream.use { it.readBytes() }
        } finally {
            download.disconnect()
        }
    }
}
