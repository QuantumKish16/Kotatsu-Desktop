import org.jetbrains.compose.desktop.application.dsl.TargetFormat


plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)

    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    // Coil 3 for loading manga covers & pages using your OkHttpClient
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.5.1")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation("org.json:json:20261213")
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.32.0")

}


configurations.matching { it.name.endsWith("RuntimeClasspath", ignoreCase = true) }.all {
    exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime")
}
configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name.startsWith("kotlin-stdlib")) {
            useVersion("2.4.21")
        }
    }
}
tasks.withType<Jar> {
    manifest {
        attributes["SplashScreen-Image"] = "splash.png"
    }
}


compose.desktop {
    application {
        mainClass = "com.kishore.kotatsu.MainKt"
        jvmArgs($$"-splash:$APPDIR/resources/common/splash.png")

        buildTypes.release.proguard {
            isEnabled.set(true)
            version.set("7.8.1")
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
            packageVersion = "0.4.8"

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

val proguardKotlinMetadata by configurations.creating

dependencies {
    proguardKotlinMetadata("org.jetbrains.kotlin:kotlin-metadata-jvm:2.5.0")
}

tasks.matching { it.name.startsWith("proguard") && it.name.endsWith("Jars") }.configureEach {
    val method = this.javaClass.methods.firstOrNull {
        it.name == "getProguardFiles" || it.name == "getProguardClasspath"
    }
    val fileCollection = method?.invoke(this) as? ConfigurableFileCollection
    if (fileCollection != null) {
        val currentFiles = fileCollection.files.toList()
        val filtered = currentFiles.filter { file ->
            !file.name.startsWith("kotlin-metadata-jvm-")
        }
        fileCollection.setFrom(filtered + proguardKotlinMetadata.files)
    }
}



