import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.firebase.crashlytics.buildtools)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    // Coil 3 for loading manga covers & pages using your OkHttpClient
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
}

tasks.withType<Jar> {
    manifest {
        attributes["SplashScreen-Image"] = "splash.png"
    }
}

compose.desktop {
    application {
        mainClass = "com.kishore.kotatsu.MainKt"
        jvmArgs("-splash:\$APPDIR/resources/splash.png")

        buildTypes.release.proguard {
            version.set("7.10.0")
            isEnabled.set(true)
            optimize.set(true)
            obfuscate.set(false) // Keep stack traces readable for bug reports
            configurationFiles.from(project.file("proguard-rules.pro"))
        }
        nativeDistributions {
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.Rpm
            )
            packageName = "KotatsuDesktop"
            packageVersion = "0.4.6"

            modules(
                "java.base",
                "java.desktop",
                "java.logging",
                "java.net.http",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.unsupported",
                "jdk.zipfs"
            )
            windows {
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
                menuGroup = "Kotatsu Desktop"
                shortcut = true
                menu = true
                upgradeUuid = "8f4b2c91-3e7a-4d19-9b62-1a5c8e0f4d23"
            }

            linux {
                iconFile.set(project.file("src/main/resources/app_icon.png"))
                packageName = "kotatsu-desktop"
                debMaintainer = "QuantumKish16"
                menuGroup = "Utility"
                appCategory = "Graphics"
            }
        }
    }
}
