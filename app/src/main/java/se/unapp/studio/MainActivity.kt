package se.unapp.studio

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.os.Bundle
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UnAppBuilderRoot(onExit = { finish() }) }
    }
}

@Composable
private fun UnAppBuilderRoot(onExit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localAiEngine = remember { LocalAiEngine(context) }

    AppForgeScreen(
        onBack = onExit,
        onGenerate = { request, reportStatus ->
            var modelFile = ModelDownloader.modelFile(context)
            if (!modelFile.isFile) {
                reportStatus("Laddar ner AI-modellen första gången. Anslut till Wi-Fi och vänta...")
                modelFile = ModelDownloader.download(context)
            }
            if (!localAiEngine.isLoaded()) {
                reportStatus("Startar den lokala AI-motorn...")
                localAiEngine.loadModel(
                    modelFile,
                    "Du är UnApp AI, en expert på att planera och bygga Android-appar. Svara alltid på svenska. Hitta aldrig på att kod eller APK har byggts om det inte faktiskt har skett.",
                    emptyList()
                )
            }
            reportStatus("Den lokala AI:n arbetar med appens specifikation...")
            localAiEngine.ask(request)
        }
    )
}
