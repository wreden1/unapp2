package se.unapp.studio

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val ForgePanel = Color(0xFF151D32)
private val ForgeAccent = Color(0xFF8B7CFF)
private val ForgeMuted = Color(0xFFAAB4CC)
private const val FORGE_PREFS = "appforge_projects_v1"
private const val FORGE_PROJECTS = "projects"

private data class ForgeProject(
    val name: String,
    val description: String,
    val blueprint: String
)

private fun loadForgeProjects(context: Context): List<ForgeProject> {
    val raw = context.getSharedPreferences(FORGE_PREFS, Context.MODE_PRIVATE)
        .getString(FORGE_PROJECTS, "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        List(array.length()) { i ->
            val item = array.getJSONObject(i)
            ForgeProject(
                item.optString("name", "Min app"),
                item.optString("description", ""),
                item.optString("blueprint", "")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveForgeProjects(context: Context, projects: List<ForgeProject>) {
    val array = JSONArray()
    projects.forEach { project ->
        array.put(JSONObject().apply {
            put("name", project.name)
            put("description", project.description)
            put("blueprint", project.blueprint)
        })
    }
    context.getSharedPreferences(FORGE_PREFS, Context.MODE_PRIVATE)
        .edit().putString(FORGE_PROJECTS, array.toString()).apply()
}

@Composable
fun AppForgeScreen(
    onBack: () -> Unit,
    onGenerate: suspend (String, (String) -> Unit) -> String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var appName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var allowedRules by remember { mutableStateOf("") }
    var blockedRules by remember { mutableStateOf("") }
    var allowInternet by remember { mutableStateOf(false) }
    var allowCamera by remember { mutableStateOf(false) }
    var allowLocation by remember { mutableStateOf(false) }
    var allowMicrophone by remember { mutableStateOf(false) }
    var allowFiles by remember { mutableStateOf(true) }
    var isGenerating by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var blueprint by remember { mutableStateOf("") }
    var projects by remember { mutableStateOf(loadForgeProjects(context)) }
    var previewProject by remember { mutableStateOf<ForgeProject?>(null) }
    var generatedProject by remember { mutableStateOf<GeneratedProjectResult?>(null) }
    var showGithubDialog by remember { mutableStateOf(false) }
    var githubToken by remember { mutableStateOf("") }
    var githubConnected by remember { mutableStateOf(GitHubApkBuilder.hasToken(context)) }
    var isCheckingGithub by remember { mutableStateOf(false) }
    var isBuildingApk by remember { mutableStateOf(false) }
    var builtApk by remember { mutableStateOf<java.io.File?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val project = generatedProject
        if (uri != null && project != null) {
            runCatching {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error("Kunde inte öppna den valda platsen.")
                output.use { stream ->
                    project.zipFile.inputStream().use { input -> input.copyTo(stream) }
                }
            }.onSuccess {
                status = "Android-projektet exporterades som ZIP."
            }.onFailure { error ->
                status = error.message ?: "Exporten misslyckades."
            }
        }
    }

    val apkExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        val apk = builtApk
        if (uri != null && apk != null) {
            runCatching {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: error("Kunde inte öppna den valda platsen.")
                output.use { stream -> apk.inputStream().use { input -> input.copyTo(stream) } }
            }.onSuccess {
                status = "APK-filen har sparats. Öppna den från Filer för att installera appen."
            }.onFailure { error ->
                status = error.message ?: "Det gick inte att spara APK-filen."
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Color(0xFF0B1020),
        surface = ForgePanel,
        primary = ForgeAccent,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Scaffold(containerColor = Color(0xFF0B1020)) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets)
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onBack) { Text("← Tillbaka") }
                Text("APPFORGE AI", color = ForgeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Bygg appar på ditt sätt", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Beskriv appen fritt. Du väljer projektets funktioner, behörigheter och egna regler.", color = ForgeMuted, fontSize = 14.sp)

                ForgeField("APPENS NAMN", appName, { appName = it }, "Exempel: Min träningsapp")
                ForgeField("VAD SKA APPEN GÖRA?", description, { description = it }, "Beskriv appens utseende, funktioner, flöden och målgrupp...", minLines = 5)

                Text("BEHÖRIGHETER DU TILLÅTER", color = ForgeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Avstängda behörigheter ska inte begäras av den skapade appen.", color = ForgeMuted, fontSize = 12.sp)
                ForgeToggle("Internetåtkomst", allowInternet) { allowInternet = it }
                ForgeToggle("Kamera", allowCamera) { allowCamera = it }
                ForgeToggle("Platsinformation", allowLocation) { allowLocation = it }
                ForgeToggle("Mikrofon", allowMicrophone) { allowMicrophone = it }
                ForgeToggle("Filer och lokal lagring", allowFiles) { allowFiles = it }

                ForgeField("EGNA TILLÅTNA REGLER", allowedRules, { allowedRules = it }, "Skriv vad appen får göra...", minLines = 3)
                ForgeField("EGNA FÖRBJUDNA REGLER", blockedRules, { blockedRules = it }, "Skriv vad appen inte får göra...", minLines = 3)

                Text("Dina regler styr appens utformning. Androids behörighetsmodell och grundläggande säkerhetskrav kan inte stängas av.", color = ForgeMuted, fontSize = 11.sp)

                Button(
                    onClick = {
                        isGenerating = true
                        status = "AI:n arbetar lokalt..."
                        blueprint = ""
                        val request = buildString {
                            appendLine("Du är AppForge AI, en lokal Android-appbyggare.")
                            appendLine("Skapa en konkret Android-appspecifikation som ska omvandlas till ett riktigt Kotlin/Jetpack Compose-projekt.")
                            appendLine("Svara ENDAST med giltig JSON, utan markdown eller kodstaket. Alla användartexter ska vara på svenska.")
                            appendLine("""JSON-format: {"appName":"Namn","packageName":"com.example.appnamn","description":"Kort beskrivning","screens":[{"title":"Skärmnamn","description":"Vad skärmen visar","type":"standard eller calculator","buttons":[{"label":"Knapptext","result":"Vad som visas när knappen trycks"}]}]}.""")
                            appendLine("Skapa 1 till 4 skärmar. Använd type=calculator för varje skärm som ska vara en riktig miniräknare. Kalkylatorn har inmatningsfält, siffror, decimaler, parenteser, plus, minus, multiplikation, division, radera, rensa och säker beräkning av uttryck. För vanliga informationsskärmar används type=standard. Hitta inte på funktioner som inte stöds av projektgeneratorn. Hitta inte på att APK har byggts.")
                            appendLine("Gör inga nätverksanrop i den skapade appen om inte internet uttryckligen är tillåtet.")
                            appendLine("Appnamn: ${appName.ifBlank { "Namnlös app" }}")
                            appendLine("Appbeskrivning: $description")
                            appendLine("Tillåtna behörigheter: " + listOfNotNull(
                                if (allowInternet) "Internet" else null,
                                if (allowCamera) "Kamera" else null,
                                if (allowLocation) "Plats" else null,
                                if (allowMicrophone) "Mikrofon" else null,
                                if (allowFiles) "Filer/lokal lagring" else null
                            ).joinToString().ifBlank { "Inga särskilda behörigheter" })
                            appendLine("Egna tillåtna regler: $allowedRules")
                            appendLine("Egna förbjudna regler: $blockedRules")
                            appendLine("Om någon önskad funktion kräver en nekad behörighet, föreslå ett alternativ som följer användarens regel.")
                        }
                        scope.launch {
                            try {
                                blueprint = onGenerate(request) { message -> status = message }
                                if (blueprint.isBlank()) {
                                    status = "AI:n gav inget resultat. Försök igen."
                                } else {
                                    status = "Skapar Android-projektets källkod..."
                                    val permissions = buildSet {
                                        if (allowInternet) add("Internet")
                                        if (allowCamera) add("Kamera")
                                        if (allowLocation) add("Plats")
                                        if (allowMicrophone) add("Mikrofon")
                                        if (allowFiles) add("Filer")
                                    }
                                    generatedProject = AppProjectGenerator.generate(
                                        context = context,
                                        requestedName = appName,
                                        userDescription = description,
                                        aiResponse = blueprint,
                                        allowedPermissions = permissions
                                    )
                                    status = "Riktigt Android-projekt skapat: ${generatedProject?.fileCount ?: 0} filer."
                                }
                            } catch (error: Throwable) {
                                status = error.message ?: "Det gick inte att skapa appspecifikationen."
                            } finally {
                                isGenerating = false
                            }
                        }
                    },
                    enabled = description.isNotBlank() && !isGenerating,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isGenerating) "Skapar..." else "Skapa Android-app med lokal AI", fontWeight = FontWeight.Bold)
                }

                if (status.isNotBlank()) Text(status, color = ForgeMuted, fontSize = 13.sp)
                if (blueprint.isNotBlank()) {
                    Column(Modifier.fillMaxWidth().background(ForgePanel, RoundedCornerShape(16.dp)).padding(14.dp)) {
                        generatedProject?.let { project ->
                            Text("ANDROID-PROJEKT SKAPAT", color = ForgeAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(project.appName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("${project.fileCount} projektfiler • ${project.packageName}", color = ForgeMuted, fontSize = 12.sp)
                            Text("Bygg en riktig installationsfil direkt från UnApp2. Projektet skickas till GitHub Actions och APK-filen hämtas tillbaka automatiskt.", color = ForgeMuted, fontSize = 12.sp)
                            OutlinedButton(
                                onClick = { exportLauncher.launch("${project.packageName.substringAfterLast('.')}-project.zip") },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Exportera Android-projekt (ZIP)") }
                            OutlinedButton(
                                onClick = { showGithubDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (githubConnected) "GitHub är anslutet – ändra anslutning" else "Anslut GitHub för APK-bygge") }
                            Button(
                                onClick = {
                                    if (!githubConnected) {
                                        status = "Anslut GitHub innan du bygger APK."
                                        showGithubDialog = true
                                    } else {
                                        isBuildingApk = true
                                        builtApk = null
                                        status = "Förbereder APK-bygget..."
                                        scope.launch {
                                            try {
                                                builtApk = GitHubApkBuilder.buildAndDownload(
                                                    context,
                                                    project.projectDirectory,
                                                    project.packageName
                                                ) { message -> status = message }
                                                status = "APK klar! Spara filen till telefonen."
                                            } catch (error: Throwable) {
                                                status = error.message ?: "APK-bygget misslyckades."
                                            } finally {
                                                isBuildingApk = false
                                            }
                                        }
                                    }
                                },
                                enabled = !isBuildingApk,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    if (isBuildingApk) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Text(if (isBuildingApk) "Bygger APK..." else "Bygg APK automatiskt")
                                }
                            }
                            if (status.isNotBlank()) {
                                Text(
                                    status,
                                    color = if (status.contains("misslyck") || status.contains("Kunde inte") || status.contains("fel", ignoreCase = true)) MaterialTheme.colorScheme.error else ForgeMuted,
                                    fontSize = 13.sp
                                )
                            }
                            builtApk?.let {
                                OutlinedButton(
                                    onClick = { apkExportLauncher.launch("${project.packageName.substringAfterLast('.')}.apk") },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Spara APK på telefonen") }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Text("APPENS AI-SPECIFIKATION", color = ForgeAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(blueprint, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = {
                            val saved = projects + ForgeProject(appName.ifBlank { "Min app" }, description, blueprint)
                            projects = saved
                            saveForgeProjects(context, saved)
                            status = "Appspecifikationen har sparats lokalt."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Spara projekt lokalt") }
                        Button(
                            onClick = {
                                previewProject = ForgeProject(appName.ifBlank { "Min app" }, description, blueprint)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Öppna förhandsvisning") }
                        OutlinedButton(
                            onClick = { status = "APK-byggaren är nästa steg. Projektet är sparat, men en separat installationsfil kan ännu inte skapas." },
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Bygg APK – kommer i nästa steg") }
                    }
                }

                Text("SPARADE APPROJEKT", color = ForgeAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (projects.isEmpty()) {
                    Text("Dina skapade projekt visas här.", color = ForgeMuted, fontSize = 13.sp)
                } else {
                    projects.forEachIndexed { index, project ->
                        Column(Modifier.fillMaxWidth().background(ForgePanel, RoundedCornerShape(14.dp)).padding(13.dp)) {
                            Text(project.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(project.description, color = ForgeMuted, fontSize = 12.sp, maxLines = 3)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { previewProject = project }, modifier = Modifier.weight(1f)) {
                                    Text("Öppna appen")
                                }
                                TextButton(onClick = {
                                    projects = projects.filterIndexed { i, _ -> i != index }
                                    saveForgeProjects(context, projects)
                                }) { Text("Ta bort") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        if (showGithubDialog) {
            AlertDialog(
                onDismissRequest = { showGithubDialog = false },
                title = { Text("Anslut GitHub", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Skapa en finmaskig GitHub-token för repositoryt wreden1/unapp2. Ge endast behörigheterna Contents: Read and write samt Actions: Read and write. Token krypteras lokalt med Android Keystore på telefonen.",
                            color = ForgeMuted,
                            fontSize = 13.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/settings/personal-access-tokens/new")
                                )
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Skapa GitHub-token") }
                        OutlinedTextField(
                            value = githubToken,
                            onValueChange = { githubToken = it.trim() },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("GitHub-token") },
                            placeholder = { Text("github_pat_...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        if (githubConnected) {
                            TextButton(onClick = {
                                GitHubApkBuilder.clearToken(context)
                                githubConnected = false
                                githubToken = ""
                                status = "GitHub-anslutningen har tagits bort från telefonen."
                            }) { Text("Koppla från GitHub") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !isCheckingGithub && githubToken.isNotBlank(),
                        onClick = {
                            scope.launch {
                                isCheckingGithub = true
                                try {
                                    GitHubApkBuilder.saveToken(context, githubToken)
                                    GitHubApkBuilder.verifyConnection(context)
                                    githubConnected = true
                                    githubToken = ""
                                    showGithubDialog = false
                                    status = "GitHub-anslutningen fungerar. Tryck nu på ”Bygg APK automatiskt”."
                                } catch (error: Throwable) {
                                    GitHubApkBuilder.clearToken(context)
                                    githubConnected = false
                                    status = error.message ?: "GitHub kunde inte verifiera tokenen."
                                } finally {
                                    isCheckingGithub = false
                                }
                            }
                        }
                    ) { Text(if (isCheckingGithub) "Kontrollerar token..." else "Testa och spara anslutning") }
                },
                dismissButton = {
                    TextButton(onClick = { showGithubDialog = false }) { Text("Stäng") }
                },
                containerColor = ForgePanel,
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }
        previewProject?.let { project ->
            ForgePreviewDialog(project = project, onDismiss = { previewProject = null })
        }
    }
}

@Composable
private fun ForgePreviewDialog(project: ForgeProject, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "APPFÖRHANDSVISNING",
                color = ForgeAccent,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(project.name, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(project.description, color = ForgeMuted, fontSize = 14.sp, lineHeight = 21.sp)
                Divider(color = ForgeMuted.copy(alpha = 0.25f))
                Text(
                    "APPENS FUNKTIONER OCH SKÄRMAR",
                    color = ForgeAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(project.blueprint, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                Text(
                    "Det här är en förhandsvisning av AI:ns appplan, inte en färdig, körbar app ännu.",
                    color = ForgeMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Stäng") }
        },
        containerColor = Color(0xFF151D32),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
private fun ForgeField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    minLines: Int = 1
) {
    Column(Modifier.fillMaxWidth().background(ForgePanel, RoundedCornerShape(14.dp)).padding(13.dp)) {
        Text(title, color = ForgeAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(hint, color = ForgeMuted) },
            minLines = minLines,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = ForgeAccent,
                unfocusedBorderColor = ForgeMuted.copy(alpha = 0.35f),
                cursorColor = ForgeAccent
            )
        )
    }
}

@Composable
private fun ForgeToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
