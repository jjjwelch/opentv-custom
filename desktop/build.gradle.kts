import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// The desktop test app. Separate from the Android build on purpose: neither needs the other.
plugins {
    kotlin("jvm") version "2.2.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20"
    id("org.jetbrains.compose") version "1.9.3"
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("net.java.dev.jna:jna:5.17.0")
}

kotlin { jvmToolchain(21) }

compose.desktop {
    application {
        mainClass = "app.opentv.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "IPTV-Test"
            packageVersion = "1.0.0"
            modules("java.xml", "java.net.http", "jdk.management", "jdk.unsupported", "jdk.crypto.ec")
            // libmpv-2.dll is put in natives/windows-x64 by the workflow; Linux uses the system's own.
            appResourcesRootDir.set(layout.projectDirectory.dir("natives"))
            windows { iconFile.set(project.file("icon.ico")) }
            linux { iconFile.set(project.file("icon.png")) }
        }
    }
}
