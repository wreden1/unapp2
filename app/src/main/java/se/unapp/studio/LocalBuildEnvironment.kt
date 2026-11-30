package se.unapp.studio

import android.content.Context
import android.os.Build
import android.os.StatFs
import java.io.File

/**
 * Read-only diagnostics for the future on-device Kotlin/Compose APK toolchain.
 *
 * This class deliberately does not attempt to build an APK. A successful report
 * means only that the expected tool files are present, not that they are usable.
 */
data class LocalBuildCheck(
    val name: String,
    val detail: String,
    val ready: Boolean
)

data class LocalBuildEnvironmentReport(
    val checks: List<LocalBuildCheck>,
    val availableStorageMb: Long
) {
    val allFilesPresent: Boolean
        get() = checks.all { it.ready }
}

object LocalBuildEnvironment {
    private data class RequiredTool(
        val name: String,
        val relativePath: String,
        val executable: Boolean = false
    )

    private val requiredTools = listOf(
        RequiredTool("Kotlin-kompilator", "compiler/kotlin-compiler-embeddable.jar"),
        RequiredTool("Kotlin standardbibliotek", "compiler/kotlin-stdlib.jar"),
        RequiredTool("Kotlin reflection", "compiler/kotlin-reflect.jar"),
        RequiredTool("Compose-kompilator", "compiler/kotlin-compose-compiler-plugin.jar"),
        RequiredTool("Android API 36", "platforms/android-36/android.jar"),
        RequiredTool("AAPT2", "build-tools/aapt2", executable = true),
        RequiredTool("D8", "build-tools/d8.jar"),
        RequiredTool("zipalign", "build-tools/zipalign", executable = true),
        RequiredTool("APK-signering (apksig)", "build-tools/apksig.jar")
    )

    fun inspect(context: Context): LocalBuildEnvironmentReport {
        val root = File(context.filesDir, "local-build-toolchain")
        val checks = buildList {
            val arm64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }
            add(
                LocalBuildCheck(
                    name = "ARM64-enhet",
                    detail = if (arm64) "Enheten stöder arm64-v8a." else "Den lokala byggmotorn kräver arm64-v8a.",
                    ready = arm64
                )
            )

            requiredTools.forEach { tool ->
                val file = File(root, tool.relativePath)
                val exists = file.isFile && file.length() > 0L
                val executableReady = !tool.executable || file.canExecute()
                val ready = exists && executableReady
                val detail = when {
                    !exists -> "Saknas: ${tool.relativePath}"
                    tool.executable && !executableReady -> "Finns men saknar körbehörighet: ${tool.relativePath}"
                    else -> "Finns lokalt (${file.length() / 1024} KB)."
                }
                add(LocalBuildCheck(tool.name, detail, ready))
            }
        }

        val storage = StatFs(context.filesDir.absolutePath).availableBytes / (1024L * 1024L)
        return LocalBuildEnvironmentReport(checks, storage)
    }
}
