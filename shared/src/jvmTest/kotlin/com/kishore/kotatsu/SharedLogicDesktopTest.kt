package com.kishore.kotatsu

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
            store.updateSettings(store.getSettings().copy(maxConcurrentDownloads = 5, sidebarCollapsed = true))
            assertEquals(5, store.getSettings().maxConcurrentDownloads)
            assertTrue(store.getSettings().sidebarCollapsed)

            val reset = store.resetSettingsToDefaults()
            assertEquals(2, reset.maxConcurrentDownloads)
            assertFalse(reset.sidebarCollapsed)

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
}
