import org.jetbrains.compose.desktop.application.dsl.TargetFormat

/*
 * IPTV for Windows and Linux.
 *
 * The screens, the guide, the playlists and the settings are the Android app's own source files,
 * taken from ../app and built again here. What only exists on Android is left out and replaced by
 * the files in src/main/kotlin: small stand-ins under the same names, and mpv for the video.
 */
plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.serialization") version "2.2.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20"
    id("org.jetbrains.compose") version "1.9.3"
    id("com.google.devtools.ksp") version "2.2.20-2.0.3"
}

val android = layout.projectDirectory.dir("../app/src/main")
val appVersion = Regex("versionName = \"([^\"]+)\"").find(file("../app/build.gradle.kts").readText())!!.groupValues[1]

/** The Android app's code, less the files that have a desktop version of their own. */
val sharedCode = tasks.register<Sync>("sharedCode") {
    from(android.dir("java")) {
        exclude(
            "app/opentv/MainActivity.kt",
            "app/opentv/OpenTvApp.kt",
            "app/opentv/core/AndroidExt.kt",
            "app/opentv/core/LocaleUtils.kt",
            "app/opentv/data/db/OpenTvDatabase.kt",
            "app/opentv/data/work/OptimiseWorker.kt",
            "app/opentv/data/work/SyncWorker.kt",
            "app/opentv/diagnostics/DiagnosticsRoom.kt",
            "app/opentv/player/ExternalPlayer.kt",
            "app/opentv/player/PlayerController.kt",
            "app/opentv/player/SoftwareFirstCodecSelector.kt",
            "app/opentv/reminders/**",
            "app/opentv/ui/Adaptive.kt",
            "app/opentv/update/ApkInstaller.kt",
        )
        filteringCharset = "UTF-8"
        // Dialogs of our own, in which the arrow keys work.
        filter { line ->
            when (line) {
                "import androidx.compose.ui.window.Dialog" -> "import app.opentv.desktop.Dialog"
                "import androidx.compose.material3.AlertDialog" -> "import app.opentv.desktop.AlertDialog"
                else -> line
            }
        }
    }
    into(layout.buildDirectory.dir("shared/kotlin"))
}

/** R and BuildConfig, which Android's own build tools would write. */
val generatedCode = tasks.register("generatedCode") {
    val strings = android.file("res/values/strings.xml").asFile
    val fonts = android.dir("res/font").asFile
    val out = layout.buildDirectory.dir("shared/generated")
    val version = appVersion
    inputs.file(strings)
    inputs.dir(fonts)
    inputs.property("version", version)
    outputs.dir(out)
    doLast {
        val text = strings.readText()
        val kinds = linkedMapOf(
            "string" to Regex("<string name=\"(\\w+)\"").findAll(text).map { it.groupValues[1] }.toList(),
            "plurals" to Regex("<plurals name=\"(\\w+)\"").findAll(text).map { it.groupValues[1] }.toList(),
            "font" to fonts.list()!!.sorted().map { it.substringBefore('.') },
        )
        val names = kinds.values.flatten()
        var next = 0
        val code = buildString {
            append("package app.opentv\n\nobject R {\n")
            for ((kind, entries) in kinds) {
                append("    object $kind {\n")
                entries.forEach { append("        const val $it = ${next++}\n") }
                append("    }\n")
            }
            append("    val names: List<String> = \"\"\"${names.joinToString(" ")}\"\"\".split(' ')\n}\n\n")
            append("object BuildConfig {\n    const val VERSION_NAME = \"$version\"\n")
            append("    /** Leaves out the updater, which only knows how to install on Android. */\n")
            append("    const val PLAY_STORE = true\n}\n")
        }
        val folder = out.get().dir("app/opentv").asFile.apply { mkdirs() }
        folder.resolve("R.kt").writeText(code)
    }
}

val sharedResources = tasks.register<Sync>("sharedResources") {
    from(android.dir("res")) { include("values*/strings.xml") }
    from(android.dir("res/font"))
    into(layout.buildDirectory.dir("shared/resources/android"))
}

kotlin {
    jvmToolchain(21)
    compilerOptions { optIn.add("kotlin.RequiresOptIn") }
    sourceSets.main {
        kotlin.srcDir(sharedCode)
        kotlin.srcDir(generatedCode)
    }
}
sourceSets.main { resources.srcDir(layout.buildDirectory.dir("shared/resources")) }
tasks.processResources { dependsOn(sharedResources) }
// The database code generator reads the folders without noticing what fills them.
tasks.matching { it.name == "kspKotlin" }.configureEach { dependsOn(sharedCode, generatedCode) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.androidx.navigation:navigation-compose:2.9.1")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.9.6")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")
    implementation("org.jetbrains.androidx.savedstate:savedstate:1.3.6")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.sqlite:sqlite-bundled:2.6.2")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("net.sf.kxml:kxml2:2.3.0")
    implementation("net.java.dev.jna:jna:5.17.0")
}

compose.desktop {
    application {
        mainClass = "app.opentv.desktop.MainKt"
        jvmArgs("-Xmx1g")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "IPTV"
            packageVersion = appVersion.substringBefore('-').let { if (it.startsWith("0.")) "1." + it.substringAfter('.') else it }
            modules("java.xml", "java.naming", "java.sql", "jdk.httpserver", "jdk.unsupported", "jdk.crypto.ec", "jdk.localedata")
            // libmpv-2.dll is put in natives/windows-x64 by the workflow; Linux uses the system's own.
            appResourcesRootDir.set(layout.projectDirectory.dir("natives"))
            windows { iconFile.set(project.file("icon.ico")) }
            linux { iconFile.set(project.file("icon.png")) }
        }
    }
}
