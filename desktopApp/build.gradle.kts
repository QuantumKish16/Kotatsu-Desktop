import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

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
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion("2.3.0")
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
            optimize.set(false)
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
    proguardKotlinMetadata("org.jetbrains.kotlin:kotlin-metadata-jvm:2.3.0")
    proguardKotlinMetadata("org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
}

afterEvaluate {
    tasks.matching { it.name.startsWith("proguard") && it.name.endsWith("Jars") }.configureEach {
        notCompatibleWithConfigurationCache("Post-processes ProGuard output JARs")

        val method = this.javaClass.methods.firstOrNull {
            it.name == "getProguardFiles" || it.name == "getProguardClasspath"
        }
        val fileCollection = method?.invoke(this) as? ConfigurableFileCollection
        if (fileCollection != null) {
            val filtered = fileCollection.files.filter { file ->
                !file.name.startsWith("kotlin-metadata-jvm-") &&
                        !file.name.startsWith("kotlin-stdlib-")
            }
            fileCollection.setFrom(proguardKotlinMetadata.files + filtered)
        }

        val appJarFile = tasks.named<Jar>("jar").flatMap { it.archiveFile }
        val sharedJarFile = project(":shared").tasks.matching { it.name == "jvmJar" || it.name == "jar" }
            .filterIsInstance<Jar>()
            .first()
            .archiveFile

        doLast {
            val originalEntries = mutableMapOf<String, ByteArray>()
            listOf(appJarFile.get().asFile, sharedJarFile.get().asFile)
                .filter { it.exists() }
                .forEach { jarFile ->
                    ZipFile(jarFile).use { zip ->
                        val entries = zip.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (!entry.isDirectory && entry.name.startsWith("com/kishore/kotatsu/")) {
                                originalEntries[entry.name] = zip.getInputStream(entry).readBytes()
                            }
                        }
                    }
                }

            outputs.files.asFileTree.matching { include("**/*.jar") }.files.forEach { outJar ->
                val hasAppClasses = ZipFile(outJar).use { zip ->
                    zip.getEntry("com/kishore/kotatsu/MainKt.class") != null
                }
                if (hasAppClasses) {
                    val tempJar = File(outJar.parentFile, "${outJar.name}.tmp")
                    ZipFile(outJar).use { inZip ->
                        ZipOutputStream(tempJar.outputStream()).use { zos ->
                            val entries = inZip.entries()
                            while (entries.hasMoreElements()) {
                                val entry = entries.nextElement()
                                if (entry.name in originalEntries) continue
                                zos.putNextEntry(ZipEntry(entry.name))
                                if (!entry.isDirectory) {
                                    inZip.getInputStream(entry).copyTo(zos)
                                }
                                zos.closeEntry()
                            }
                            for ((name, bytes) in originalEntries) {
                                zos.putNextEntry(ZipEntry(name))
                                zos.write(bytes)
                                zos.closeEntry()
                            }
                        }
                    }
                    outJar.delete()
                    tempJar.renameTo(outJar)
                }
            }
        }
    }
}
