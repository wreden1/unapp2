package se.unapp.studio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class GeneratedProjectResult(
    val projectDirectory: File,
    val zipFile: File,
    val appName: String,
    val packageName: String,
    val fileCount: Int
)

object AppProjectGenerator {
    private data class ActionSpec(val label: String, val result: String)
    private data class ScreenSpec(val title: String, val description: String, val buttons: List<ActionSpec>, val type: String)
    private data class AppSpec(val name: String, val packageName: String, val description: String, val screens: List<ScreenSpec>)

    fun generate(context: Context, requestedName: String, userDescription: String, aiResponse: String, allowedPermissions: Set<String>): GeneratedProjectResult {
        val spec = parseSpec(aiResponse, requestedName, userDescription)
        val folder = spec.packageName.substringAfterLast('.')
        val root = File(context.filesDir, "generated_projects/$folder")
        if (root.exists()) root.deleteRecursively()
        check(root.mkdirs()) { "Kunde inte skapa projektmappen." }
        val packagePath = spec.packageName.replace('.', '/')
        val files = linkedMapOf(
            ".github/workflows/build-apk.yml" to generatedApkWorkflow(),
            "settings.gradle.kts" to settingsFile(),
            "build.gradle.kts" to rootBuildFile(),
            "gradle.properties" to gradleProperties(),
            "app/build.gradle.kts" to appBuildFile(spec.packageName),
            "app/src/main/AndroidManifest.xml" to manifestFile(spec, allowedPermissions),
            "app/src/main/java/$packagePath/MainActivity.kt" to activityFile(spec),
            "README.md" to readmeFile(spec)
        )
        files.forEach { (path, body) ->
            val file = File(root, path)
            file.parentFile?.mkdirs()
            file.writeText(body, Charsets.UTF_8)
        }
        val zip = File(root.parentFile, "$folder-project.zip")
        if (zip.exists()) zip.delete()
        ZipOutputStream(FileOutputStream(zip)).use { output ->
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.relativeTo(root).invariantSeparatorsPath
                output.putNextEntry(ZipEntry("$folder/$relative"))
                file.inputStream().use { it.copyTo(output) }
                output.closeEntry()
            }
        }
        return GeneratedProjectResult(root, zip, spec.name, spec.packageName, files.size)
    }

    private fun parseSpec(raw: String, requestedName: String, description: String): AppSpec {
        val first = raw.indexOf('{')
        val last = raw.lastIndexOf('}')
        val json = if (first >= 0 && last > first) runCatching {
            JSONObject(raw.substring(first, last + 1))
        }.getOrNull() else null
        val name = clean(json?.optString("appName").orEmpty())
            .ifBlank { clean(requestedName).ifBlank { "Min app" } }.take(48)
        val pkg = sanitizePackage(json?.optString("packageName").orEmpty(), name)
        val appDescription = clean(json?.optString("description").orEmpty())
            .ifBlank { clean(description) }.take(500)
        val screens = mutableListOf<ScreenSpec>()
        val source = json?.optJSONArray("screens")
        if (source != null) {
            for (i in 0 until minOf(source.length(), 5)) {
                val item = source.optJSONObject(i) ?: continue
                val title = clean(item.optString("title")).ifBlank { "Skärm ${i + 1}" }.take(50)
                val screenDescription = clean(item.optString("description")).take(400)
                val buttons = mutableListOf<ActionSpec>()
                val sourceButtons = item.optJSONArray("buttons") ?: JSONArray()
                for (j in 0 until minOf(sourceButtons.length(), 6)) {
                    val button = sourceButtons.optJSONObject(j) ?: continue
                    val label = clean(button.optString("label")).take(40)
                    if (label.isNotBlank()) {
                        val result = clean(button.optString("result")).ifBlank { "Du valde: $label" }.take(180)
                        buttons += ActionSpec(label, result)
                    }
                }
                val screenText = (listOf(title, screenDescription) + buttons.flatMap { listOf(it.label, it.result) }).joinToString(" ")
                val requestedType = clean(item.optString("type"))
                val type = if (requestedType.equals("calculator", ignoreCase = true) || isCalculatorText(screenText)) {
                    "calculator"
                } else {
                    "standard"
                }
                screens += ScreenSpec(title, screenDescription, buttons, type)
            }
        }
        // Ignore empty placeholder screens emitted by some AI responses.
        val meaningfulScreens = screens.filter { screen ->
            screen.type == "calculator" || screen.description.isNotBlank() || screen.buttons.isNotEmpty()
        }
        screens.clear()
        screens.addAll(meaningfulScreens)
        if (screens.isEmpty()) {
            val fallbackType = if (isCalculatorText(name + " " + appDescription)) "calculator" else "standard"
            screens += ScreenSpec(
                "Startsida", appDescription.ifBlank { "Din nya Android-app." },
                listOf(ActionSpec("Kom igång", "Appen är skapad och redo att byggas vidare på.")),
                fallbackType
            )
        }
        return AppSpec(name, pkg, appDescription, screens)
    }

    private fun isCalculatorText(value: String): Boolean =
        Regex("(?i)(miniräknare|kalkylator|räknare|calculator|räkna|beräkna|matematik|matte)")
            .containsMatchIn(value)

    private fun sanitizePackage(candidate: String, appName: String): String {
        val value = candidate.trim().lowercase(Locale.ROOT)
        if (value.matches(Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))) return value.take(100)
        val slug = appName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "").ifBlank { "myapp" }.take(24)
        return "com.unapp.generated.app$slug"
    }

    private fun clean(value: String): String =
        value.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "").trim()

    private fun k(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("$", "\\$").replace("\n", "\\n").replace("\r", "") + "\""

    private fun settingsFile() = """
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "GeneratedAndroidApp"
include(":app")
""".trimIndent() + "\n"

    private fun rootBuildFile() = """
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
}
""".trimIndent() + "\n"

    private fun gradleProperties() = """
org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
""".trimIndent() + "\n"

    private fun appBuildFile(pkg: String) = """
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "$pkg"
    compileSdk = 36
    defaultConfig {
        applicationId = "$pkg"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
}
""".trimIndent() + "\n"

    private fun manifestFile(spec: AppSpec, allowed: Set<String>): String {
        val permissions = buildString {
            if ("Internet" in allowed) appendLine("    <uses-permission android:name=\"android.permission.INTERNET\" />")
            if ("Kamera" in allowed) appendLine("    <uses-permission android:name=\"android.permission.CAMERA\" />")
            if ("Plats" in allowed) appendLine("    <uses-permission android:name=\"android.permission.ACCESS_FINE_LOCATION\" />")
            if ("Mikrofon" in allowed) appendLine("    <uses-permission android:name=\"android.permission.RECORD_AUDIO\" />")
        }
        val label = spec.name.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
        return """
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
$permissions
    <application
        android:allowBackup="true"
        android:label="$label"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name="${spec.packageName}.MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
""".trimIndent() + "\n"
    }

    private fun activityFile(spec: AppSpec): String {
        val screens = spec.screens.joinToString(",\n") { screen ->
            val actions = screen.buttons.joinToString(",\n") { action ->
                "                AppAction(${k(action.label)}, ${k(action.result)})"
            }
            """
        AppScreen(
            title = ${k(screen.title)},
            description = ${k(screen.description)},
            type = ${k(screen.type)},
            actions = listOf(
$actions
            )
        )
""".trimIndent()
        }
        return """
package ${spec.packageName}

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private data class AppAction(val label: String, val result: String)
private data class AppScreen(val title: String, val description: String, val actions: List<AppAction>, val type: String)

private val appScreens = listOf(
$screens
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GeneratedApp() }
    }
}

@Composable
private fun GeneratedApp() {
    var selectedScreen by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("") }
    val screen = appScreens[selectedScreen.coerceIn(appScreens.indices)]
    MaterialTheme {
        Scaffold(
            bottomBar = {
                if (appScreens.size > 1) {
                    NavigationBar {
                        appScreens.forEachIndexed { index, item ->
                            NavigationBarItem(
                                selected = selectedScreen == index,
                                onClick = { selectedScreen = index; feedback = "" },
                                icon = {},
                                label = { Text(item.title) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(${k(spec.name)}, style = MaterialTheme.typography.labelLarge)
                Text(screen.title, style = MaterialTheme.typography.headlineMedium)
                Text(screen.description, style = MaterialTheme.typography.bodyLarge)
                if (screen.type == "calculator") {
                    CalculatorContent()
                } else {
                    screen.actions.forEach { action ->
                        Button(onClick = { feedback = action.result }, modifier = Modifier.fillMaxWidth()) {
                            Text(action.label)
                        }
                    }
                    if (feedback.isNotBlank()) Text(feedback, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun CalculatorContent() {
    var expression by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    val keyRows = listOf(
        listOf("7", "8", "9", "÷"),
        listOf("4", "5", "6", "×"),
        listOf("1", "2", "3", "-"),
        listOf("0", ".", "(", ")")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = expression,
            onValueChange = { expression = it; answer = "" },
            label = { Text("Skriv ett uttryck") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(if (answer.isBlank()) "Exempel: 12 × (3 + 2)" else answer)
        keyRows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Button(
                        onClick = {
                            expression += when (key) { "×" -> "*"; "÷" -> "/"; else -> key }
                            answer = ""
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(key) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { expression = ""; answer = "" }, modifier = Modifier.weight(1f)) {
                Text("Rensa")
            }
            Button(onClick = { expression = expression.dropLast(1); answer = "" }, modifier = Modifier.weight(1f)) {
                Text("Radera")
            }
            Button(onClick = { expression += "+"; answer = "" }, modifier = Modifier.weight(1f)) {
                Text("+")
            }
            Button(
                onClick = {
                    answer = try {
                        "Resultat: " + evaluateMathExpression(expression)
                    } catch (_: Exception) {
                        "Ogiltigt uttryck"
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("=") }
        }
    }
}

private fun evaluateMathExpression(source: String): String {
    val normalized = source.replace('×', '*').replace('÷', '/').replace(',', '.')
    val value = SafeMathParser(normalized).parse()
    require(value.isFinite()) { "Resultatet är inte ett ändligt tal." }
    val decimal = java.math.BigDecimal.valueOf(value).stripTrailingZeros()
    return decimal.toPlainString()
}

private class SafeMathParser(private val source: String) {
    private var position = 0

    fun parse(): Double {
        val result = parseExpression()
        skipSpaces()
        require(position == source.length) { "Oväntat tecken." }
        require(result.isFinite()) { "Ogiltigt resultat." }
        return result
    }

    private fun parseExpression(): Double {
        var value = parseTerm()
        while (true) {
            skipSpaces()
            value = when (peek()) {
                '+' -> { position++; value + parseTerm() }
                '-' -> { position++; value - parseTerm() }
                else -> return value
            }
        }
    }

    private fun parseTerm(): Double {
        var value = parseFactor()
        while (true) {
            skipSpaces()
            value = when (peek()) {
                '*' -> { position++; value * parseFactor() }
                '/' -> {
                    position++
                    val divisor = parseFactor()
                    require(divisor != 0.0) { "Division med noll." }
                    value / divisor
                }
                else -> return value
            }
        }
    }

    private fun parseFactor(): Double {
        skipSpaces()
        return when (peek()) {
            '+' -> { position++; parseFactor() }
            '-' -> { position++; -parseFactor() }
            '(' -> {
                position++
                val value = parseExpression()
                skipSpaces()
                require(peek() == ')') { "Saknar högerparentes." }
                position++
                value
            }
            else -> parseNumber()
        }
    }

    private fun parseNumber(): Double {
        skipSpaces()
        val start = position
        var decimalSeen = false
        var digitSeen = false
        while (position < source.length) {
            val char = source[position]
            when {
                char.isDigit() -> { digitSeen = true; position++ }
                char == '.' && !decimalSeen -> { decimalSeen = true; position++ }
                else -> break
            }
        }
        require(digitSeen) { "Tal förväntades." }
        return source.substring(start, position).toDouble()
    }

    private fun peek(): Char? = source.getOrNull(position)

    private fun skipSpaces() {
        while (position < source.length && source[position].isWhitespace()) position++
    }
}
""".trimIndent() + "\n"
    }

    private fun generatedApkWorkflow() = """
name: Build generated Android APK

on:
  workflow_dispatch:
  push:
    branches: [ main, master ]

permissions:
  contents: read

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Check out generated project
        uses: actions/checkout@v4

      - name: Set up Java 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"

      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.13"

      - name: Set up Android SDK
        uses: android-actions/setup-android@v4

      - name: Install Android SDK 36
        run: sdkmanager "platforms;android-36" "build-tools;36.0.0"

      - name: Build debug APK
        run: gradle --no-daemon --stacktrace assembleDebug

      - name: Upload installable APK
        uses: actions/upload-artifact@v4
        with:
          name: generated-app-debug-apk
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error
""".trimIndent() + "\\n"

    private fun readmeFile(spec: AppSpec) = """
# ${spec.name}

${spec.description}

## Build APK automatically (recommended)
1. Create a GitHub repository for this project and upload all files, including the `.github/workflows/build-apk.yml` file.
2. Open the repository Actions tab and run **Build generated Android APK**, or push a commit to the main branch.
3. When the workflow succeeds, open its run and download the `generated-app-debug-apk` artifact. Extract the ZIP to get the installable APK.

## Build locally
Open this folder in Android Studio and build the app run configuration.

- Package: ${spec.packageName}
- UI: Kotlin + Jetpack Compose
- Minimum Android version: Android 8.0 (API 26)
- This is a generated starter project. Review permissions and test features before publishing.
""".trimIndent() + "\n"
}
