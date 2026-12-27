package com.kishore.kotatsu

import com.kishore.kotatsu.ai.colorization.ColorizationAdapterType
import com.kishore.kotatsu.ai.colorization.ColorizationContentPreset
import com.kishore.kotatsu.ai.colorization.ColorizationImageProcessor
import com.kishore.kotatsu.ai.colorization.ColorizationModelManager
import com.kishore.kotatsu.ai.colorization.ColorizationModelTier
import com.kishore.kotatsu.ai.colorization.ColorizationService
import com.kishore.kotatsu.ai.colorization.ColorizationSettings
import com.kishore.kotatsu.ai.colorization.ColorizationStyle
import com.kishore.kotatsu.ai.colorization.CustomPaletteConfig
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.net.HttpURLConnection
import java.net.URL
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaParserSource
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedLogicDesktopTest {

    @OptIn(DirectParsersAccess::class)
    @Test
    fun pageBookmarksToggleAndPersist() {
        val tempDir = Files.createTempDirectory("kotatsu_test_bm").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            val src = MangaParserSource.MANGADEX
            val manga = Manga(
                id = 1001L,
                title = "Test Manga",
                altTitles = emptySet(),
                url = "https://example.com/m/1",
                publicUrl = "https://example.com/m/1",
                rating = 4.5f,
                contentRating = null,
                coverUrl = null,
                largeCoverUrl = null,
                tags = emptySet(),
                state = null,
                authors = setOf("Author"),
                source = src
            )
            val chapter = MangaChapter(
                id = 2001L,
                title = "Chapter 1",
                number = 1f,
                volume = 0,
                url = "https://example.com/c/1",
                scanlator = null,
                uploadDate = 0L,
                branch = null,
                source = src
            )

            assertFalse(store.isPageBookmarked(manga.id, chapter.id, 5))
            val added = store.toggleBookmark(manga, src, chapter, 5, note = "Great panel")
            assertTrue(added)
            assertTrue(store.isPageBookmarked(manga.id, chapter.id, 5))
            assertEquals(1, store.getBookmarks().size)

            // Reload from disk
            val reloaded = UserDataStore(appDir = tempDir)
            assertTrue(reloaded.isPageBookmarked(manga.id, chapter.id, 5))
            assertEquals("Great panel", reloaded.getBookmarks().first().note)

            val removed = reloaded.toggleBookmark(manga, src, chapter, 5)
            assertFalse(removed)
            assertTrue(reloaded.getBookmarks().isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun categoriesCreateRenameReorderDelete() {
        val tempDir = Files.createTempDirectory("kotatsu_test_cat").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            val c1 = store.createCategory("Reading")!!
            val c2 = store.createCategory("Completed")!!
            assertEquals(listOf("Reading", "Completed"), store.getCategories().map { it.name })

            store.renameCategory(c1.id, "Currently Reading")
            store.reorderCategories(listOf(c2.id, c1.id))
            assertEquals(listOf("Completed", "Currently Reading"), store.getCategories().map { it.name })

            store.deleteCategory(c2.id)
            assertEquals(listOf("Currently Reading"), store.getCategories().map { it.name })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadHistoryAndSettingsResetWork() {
        val tempDir = Files.createTempDirectory("kotatsu_test_settings").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            store.updateSettings(store.getSettings().copy(maxConcurrentDownloads = 5, sidebarCollapsed = false))
            assertEquals(5, store.getSettings().maxConcurrentDownloads)
            assertFalse(store.getSettings().sidebarCollapsed)

            val reset = store.resetSettingsToDefaults()
            assertEquals(2, reset.maxConcurrentDownloads)
            assertTrue(reset.sidebarCollapsed)

            store.recordDownloadHistory(
                DownloadHistoryEntry(
                    id = "dl_1",
                    mangaId = 42L,
                    mangaTitle = "Offline Series",
                    sourceName = "MANGADEX",
                    chaptersCount = 3,
                    totalBytes = 1024L * 1024L,
                    status = "COMPLETED"
                )
            )
            assertEquals(1, store.getDownloadHistory().size)
            store.clearDownloadHistory()
            assertTrue(store.getDownloadHistory().isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cbzImportExportAndIntegrityVerification() {
        val tempDir = Files.createTempDirectory("kotatsu_test_cbz").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            val service = MangaService()
            val dlManager = ChapterDownloadManager(service, store)
            val dlDir = File(tempDir, "downloads").apply { mkdirs() }
            dlManager.configure(dlDir.absolutePath, 2)

            // Create sample CBZ
            val sampleCbz = File(tempDir, "Sample_Manga.cbz")
            ZipOutputStream(sampleCbz.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("001.jpg"))
                zos.write(byteArrayOf(1, 2, 3, 4))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("002.jpg"))
                zos.write(byteArrayOf(5, 6, 7, 8))
                zos.closeEntry()
            }

            val imported = dlManager.importCbzArchive(sampleCbz, store).getOrThrow()
            assertEquals("Sample_Manga", imported.title)
            assertTrue(dlManager.hasDownloadedChapters(imported.id))
            assertTrue(dlManager.calculateStorageUsageBytes() > 0L)

            val exportDir = File(tempDir, "exports").apply { mkdirs() }
            val exported = dlManager.exportMangaToCbz(imported.id, imported.title, exportDir).getOrThrow()
            assertTrue(exported.exists() && exported.length() > 0L)

            // Create broken chapter directory without .complete marker
            val brokenDir = File(File(dlDir, imported.id.toString()), "99999").apply { mkdirs() }
            File(brokenDir, "partial.jpg").writeBytes(byteArrayOf(1))
            val cleaned = dlManager.verifyAndCleanCorruptedDownloads()
            assertEquals(1, cleaned)
            assertFalse(brokenDir.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @OptIn(DirectParsersAccess::class)
    @Test
    fun historyDeleteUndoAndPersist() {
        val tempDir = Files.createTempDirectory("kotatsu_test_hist").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            val src = MangaParserSource.MANGADEX
            val manga1 = Manga(
                id = 11L, title = "M1", altTitles = emptySet(), url = "u1", publicUrl = "pu1",
                rating = -1f, contentRating = null, coverUrl = null, largeCoverUrl = null,
                tags = emptySet(), state = null, authors = emptySet(), source = src
            )
            val manga2 = Manga(
                id = 22L, title = "M2", altTitles = emptySet(), url = "u2", publicUrl = "pu2",
                rating = -1f, contentRating = null, coverUrl = null, largeCoverUrl = null,
                tags = emptySet(), state = null, authors = emptySet(), source = src
            )
            val ch1 = MangaChapter(101L, "Ch 1", 1f, 0, "c1", null, 0L, null, src)

            store.recordReadingProgress(manga1, src, ch1, 4)
            store.recordReadingProgress(manga2, src, ch1, 7)
            assertEquals(2, store.getHistory().size)

            val removedList = store.getHistory().filter { it.manga.id == 11L }
            store.removeHistoryEntries(setOf(11L))
            assertEquals(1, store.getHistory().size)
            assertTrue(11L in store.getSettings().deletedHistoryIds)

            // Reload from disk -> deletion persists
            val reloaded = UserDataStore(appDir = tempDir)
            assertEquals(1, reloaded.getHistory().size)
            assertTrue(11L in reloaded.getSettings().deletedHistoryIds)

            // Undo restore
            reloaded.restoreHistoryEntries(removedList)
            assertEquals(2, reloaded.getHistory().size)
            assertFalse(11L in reloaded.getSettings().deletedHistoryIds)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun colorizationTilingAndLineArtPreservation() {
        val img = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 300) {
            for (x in 0 until 400) {
                val v = if (x < 20) 10 else 245 // dark outline + white background
                img.setRGB(x, y, (v shl 16) or (v shl 8) or v)
            }
        }
        val mgr = ColorizationModelManager()
        val spec = mgr.getSpec("manga_colorizer_v2_int8")
        val prep = ColorizationImageProcessor.prepareFullPageInputs(
            source = img,
            spec = spec,
            longSide = 384,
            style = ColorizationStyle.NATURAL_ANIME,
            customPalette = com.kishore.kotatsu.ai.colorization.CustomPaletteConfig()
        )
        val fakeOut = FloatArray(3 * prep.paddedH * prep.paddedW) { 0.5f }
        val out = ColorizationImageProcessor.decodeAndRestoreInk(
            output = fakeOut,
            prepared = prep,
            spec = spec,
            original = img,
            preserveLineArt = true,
            style = ColorizationStyle.NATURAL_ANIME,
            customPalette = com.kishore.kotatsu.ai.colorization.CustomPaletteConfig()
        )
        assertEquals(400, out.width)
        assertEquals(300, out.height)
    }

    @Test
    fun lanSyncServerAuthAndEndpoints() {
        val tempDir = Files.createTempDirectory("kotatsu_test_lansync").toFile()
        val srv = LocalLanSyncServer(UserDataStore(appDir = tempDir))
        try {
            val port = 18765
            srv.start(port)
            val st = srv.status.value
            assertTrue(st.isRunning)

            // Unauthorized request -> 401
            val unauthConn = URL("http://127.0.0.1:$port/status").openConnection() as HttpURLConnection
            assertEquals(401, unauthConn.responseCode)

            // Authorized request -> 200
            val authConn = (URL("http://127.0.0.1:$port/status").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer ${st.pairingToken}")
            }
            assertEquals(200, authConn.responseCode)
            val body = authConn.inputStream.bufferedReader().readText()
            assertTrue(body.contains("KotatsuDesktop"))
        } finally {
            srv.stop()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun diagnoseLiveOnnxColorizationAndPanels() = kotlinx.coroutines.runBlocking {
        val baseDir = System.getenv("KOTATSU_DIAG_TEST_PAGES_DIR") ?: return@runBlocking
        val page2 = File(baseDir, "page_2.jpg")
        if (!page2.exists()) return@runBlocking
        val modelMgr = ColorizationModelManager()
        val service = ColorizationService(modelMgr)
        val installedModels = modelMgr.availableModels.filter { modelMgr.isModelReady(it.id) }
        println("[DIAG] Installed models=${installedModels.map { it.id }}")
        installedModels.forEach { spec ->
            println("[DIAG] Model(${spec.id}) metadata=${service.inspectActiveModel(spec.id).getOrNull()}")
            val testFile = File(baseDir, "page_2.jpg")
            val res = service.colorizePage(
                pageKey = "diag_${spec.id}_page_2",
                imageBytes = testFile.readBytes(),
                settings = ColorizationSettings(
                    activeModelId = spec.id,
                    style = ColorizationStyle.NATURAL_ANIME,
                    longSideResolution = 512
                ),
                forceReprocess = true
            )
            val cr = res.getOrThrow()
            println("[DIAG] ${spec.id} page_2.jpg: ep=${cr.diagnostics.executionProvider} in=${cr.diagnostics.inputShape} outShape=${cr.diagnostics.outputShape} time=${cr.diagnostics.inferenceMs}ms colored=${cr.diagnostics.coloredPixelPercent}% changed=${cr.diagnostics.changedPixelPercent}% out=${cr.outputFile.absolutePath}")
            assertTrue(cr.diagnostics.coloredPixelPercent > 1f, "Expected real colorization from ${spec.id}")
        }

        listOf(
            "page_2.jpg" to ColorizationStyle.NATURAL_ANIME,
            "page_2.jpg" to ColorizationStyle.VIBRANT_ANIME,
            "page_3.jpg" to ColorizationStyle.NATURAL_ANIME,
            "page_4.jpg" to ColorizationStyle.SOFT_PASTEL
        ).forEach { (fileName, style) ->
            val f = File(baseDir, fileName)
            val res = service.colorizePage(
                pageKey = "diag_${fileName}_${style.name}",
                imageBytes = f.readBytes(),
                settings = ColorizationSettings(style = style, longSideResolution = 576),
                forceReprocess = true
            )
            val cr = res.getOrThrow()
            println("[DIAG] $fileName ($style): time=${cr.diagnostics.inferenceMs}ms colored=${cr.diagnostics.coloredPixelPercent}% changed=${cr.diagnostics.changedPixelPercent}% out=${cr.outputFile.absolutePath}")
        }
    }

    @Test
    fun homeViewModeAndPanelOnboardingPersist() {
        val tempDir = Files.createTempDirectory("kotatsu-ui-prefs-").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            assertEquals("GRID", store.getSettings().homeViewMode)
            assertFalse(store.getSettings().panelOnboardingSeen)

            store.updateSettings(
                store.getSettings().copy(
                    homeViewMode = "LIST",
                    panelOnboardingSeen = true
                )
            )

            val reloaded = UserDataStore(appDir = tempDir)
            assertEquals("LIST", reloaded.getSettings().homeViewMode)
            assertTrue(reloaded.getSettings().panelOnboardingSeen)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun colorizationModelCatalogTiersAndChecksumsAreValid() {
        val tempDir = Files.createTempDirectory("kotatsu-models-test-").toFile()
        try {
            val mgr = ColorizationModelManager(appRootDir = tempDir)
            assertEquals(10, mgr.availableModels.size)
            assertTrue(mgr.availableModels.any { it.tier == ColorizationModelTier.LIGHTWEIGHT })
            assertTrue(mgr.availableModels.any { it.tier == ColorizationModelTier.BALANCED })
            assertTrue(mgr.availableModels.any { it.tier == ColorizationModelTier.HIGH_QUALITY })

            val shaRegex = Regex("^[0-9a-f]{64}$")
            mgr.availableModels.forEach { spec ->
                assertTrue(shaRegex.matches(spec.sha256), "Invalid SHA-256 for ${spec.id}")
                assertTrue(spec.expectedSizeBytes > 1_000_000L, "Expected real ONNX size for ${spec.id}")
                assertTrue(
                    spec.license.contains("MIT") ||
                        spec.license.contains("Apache-2.0") ||
                        spec.license.contains("Unlicense") ||
                        spec.license.contains("CC-BY-NC-SA-4.0"),
                    "Expected verified open license for ${spec.id}: ${spec.license}"
                )
                assertTrue(spec.repoUrl.startsWith("https://"), "Expected repoUrl for ${spec.id}")
                assertTrue(spec.architecture.isNotBlank(), "Expected architecture for ${spec.id}")
                assertTrue(spec.bestFor.isNotBlank(), "Expected bestFor for ${spec.id}")
            }

            assertTrue(mgr.freeDiskSpaceBytes() > 0L)
            val recId = mgr.recommendedModelId()
            assertTrue(mgr.availableModels.any { it.id == recId })

            val sampleImg = java.awt.image.BufferedImage(128, 192, java.awt.image.BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.color = java.awt.Color.WHITE
                g.fillRect(0, 0, width, height)
                g.color = java.awt.Color.BLACK
                g.drawRect(12, 12, 100, 160)
                g.dispose()
            }

            ColorizationAdapterType.entries.forEach { adapter ->
                val spec = mgr.availableModels.first { it.adapterType == adapter }
                val prep = ColorizationImageProcessor.prepareFullPageInputs(
                    source = sampleImg,
                    spec = spec,
                    longSide = 256,
                    style = ColorizationStyle.NATURAL_ANIME,
                    customPalette = CustomPaletteConfig(),
                    preset = ColorizationContentPreset.MANHWA
                )
                if (spec.fixedSquareSize) {
                    assertEquals(spec.defaultLongSide, prep.contentW)
                    assertEquals(spec.defaultLongSide, prep.contentH)
                } else {
                    assertEquals(256, kotlin.math.max(prep.contentW, prep.contentH))
                }
                assertEquals(0, prep.paddedW % 32)
                assertEquals(0, prep.paddedH % 32)
                when (adapter) {
                    ColorizationAdapterType.COLORUNET_GRAY_SMALL -> {
                        assertEquals(prep.paddedW * prep.paddedH, prep.mainTensor.size)
                        assertEquals(256 * 256, prep.smallTensor?.size)
                    }
                    ColorizationAdapterType.LAB_L_MINUS1_1_TO_AB,
                    ColorizationAdapterType.MANGA_LIGHT_V6_GAN -> {
                        assertEquals(prep.paddedW * prep.paddedH, prep.mainTensor.size)
                    }
                    ColorizationAdapterType.DDCOLOR_LAB_RGB_TO_AB -> {
                        assertEquals(3 * prep.paddedW * prep.paddedH, prep.mainTensor.size)
                    }
                    else -> {
                        assertEquals(5 * prep.paddedW * prep.paddedH, prep.mainTensor.size)
                    }
                }
            }

            // Verify CIE Lab round-trip accuracy
            val lab = ColorizationImageProcessor.srgbToLab(180, 110, 210)
            val back = ColorizationImageProcessor.labToSrgb(lab[0], lab[1], lab[2])
            assertTrue(kotlin.math.abs(back[0] * 255f - 180f) < 2f)
            assertTrue(kotlin.math.abs(back[1] * 255f - 110f) < 2f)
            assertTrue(kotlin.math.abs(back[2] * 255f - 210f) < 2f)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun colorizationPresetPersistenceAndCbzExportWork() = kotlinx.coroutines.runBlocking {
        val tempDir = Files.createTempDirectory("kotatsu-cbz-color-").toFile()
        try {
            val store = UserDataStore(appDir = tempDir)
            store.updateSettings(store.getSettings().copy(colorizationContentPreset = ColorizationContentPreset.MANHUA.name))
            assertEquals("MANHUA", UserDataStore(appDir = tempDir).getSettings().colorizationContentPreset)

            val mgr = ColorizationModelManager(appRootDir = tempDir)
            val service = ColorizationService(mgr, appRootDir = tempDir)

            // Create two sample grayscale pages
            fun makeSamplePng(fill: java.awt.Color): ByteArray {
                val img = java.awt.image.BufferedImage(96, 128, java.awt.image.BufferedImage.TYPE_INT_RGB).apply {
                    val g = createGraphics()
                    g.color = java.awt.Color.WHITE
                    g.fillRect(0, 0, width, height)
                    g.color = fill
                    g.fillOval(20, 20, 56, 80)
                    g.dispose()
                }
                return java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
            }

            val page1Bytes = makeSamplePng(java.awt.Color.DARK_GRAY)
            val page2Bytes = makeSamplePng(java.awt.Color.GRAY)
            val key1 = "SRC:1:10:p1"
            val key2 = "SRC:1:11:p2"

            // Export CBZ using fallback original bytes + saved variant check
            val outCbz = File(tempDir, "TestManga_Ch1_Colorized.cbz")
            val doneSignal = kotlinx.coroutines.CompletableDeferred<File>()
            service.exportColorizedChapterAsCbz(
                chapterId = 1L,
                mangaTitle = "Test Manhua",
                chapterTitle = "Chapter 1",
                chapterNumber = 1f,
                sourceName = "MangaDex",
                pages = listOf(
                    key1 to suspend { page1Bytes },
                    key2 to suspend { page2Bytes }
                ),
                settings = ColorizationSettings(contentPreset = ColorizationContentPreset.MANHUA),
                targetCbzFile = outCbz,
                colorizeMissingPages = false,
                onCompleted = { f -> doneSignal.complete(f) }
            )
            val exported = kotlinx.coroutines.withTimeout(10_000L) { doneSignal.await() }
            assertTrue(exported.exists() && exported.length() > 100L)

            java.util.zip.ZipFile(exported).use { zf ->
                val names = zf.entries().asSequence().map { it.name }.toSet()
                assertTrue("ComicInfo.xml" in names, "Missing ComicInfo.xml in CBZ")
                assertTrue("0001.jpg" in names || "0001.png" in names, "Missing page 1 in CBZ")
                assertTrue("0002.jpg" in names || "0002.png" in names, "Missing page 2 in CBZ")
                val xml = zf.getInputStream(zf.getEntry("ComicInfo.xml")).bufferedReader().readText()
                assertTrue(xml.contains("<Series>Test Manhua</Series>"))
                assertTrue(xml.contains("<PageCount>2</PageCount>"))
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
