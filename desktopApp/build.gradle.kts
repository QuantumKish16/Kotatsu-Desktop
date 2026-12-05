import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
//    implementation(libs.androidx.foundation.desktop)
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    // Coil 3 for loading manga covers & pages using your OkHttpClient
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
}

compose.desktop {
    application {
        mainClass = "com.kishore.kotatsu.MainKt"
        jvmArgs("-splash:\$APPDIR/resources/splash.png")
        tasks.withType<Jar> {
            manifest {
                attributes["SplashScreen-Image"] = "splash.png"
            }
        }
        buildTypes.release.proguard {
            isEnabled.set(false)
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
            packageVersion = "0.4.1"

            modules(
                "java.base",
                "java.desktop",
                "java.logging",
                "java.management",
                "java.net.http",
                "java.naming",
                "java.sql",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.localedata",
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



