package com.kishore.kotatsu

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaParserSource
import org.koitharu.kotatsu.parsers.model.MangaState
import java.io.File
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.zip.ZipInputStream


@Serializable
data class SavedManga(
    val id: Long,
    val title: String,
    val altTitles: Set<String> = emptySet(),
    val url: String,
    val publicUrl: String,
    val rating: Float = -1f,
    val isNsfw: Boolean = false,
    val coverUrl: String? = null,
    val largeCoverUrl: String? = null,
    val authors: Set<String> = emptySet(),
    val stateName: String? = null,
    val sourceName: String,
    val addedAt: Long = System.currentTimeMillis(),
    val newChaptersCount: Int = 0,
    val lastCheckedChapterCount: Int = 0,
    val notifyOnUpdates: Boolean = true,
    val categoryIds: Set<String> = emptySet()

)
 {
    // Converts this saved JSON record back into a Kotatsu Manga object so getDetails() works seamlessly!
    @OptIn(DirectParsersAccess::class)
    fun toKotatsuManga(): Manga? {
        val source = runCatching { MangaParserSource.valueOf(sourceName) }.getOrNull() ?: return null
        val state = stateName?.let { runCatching { MangaState.valueOf(it) }.getOrNull() }
        return Manga(
            id = id,
            title = title,
            altTitles = altTitles,
            url = url,
            publicUrl = publicUrl,
            rating = rating,
            contentRating = null,
            coverUrl = coverUrl,
            largeCoverUrl = largeCoverUrl,
            tags = emptySet(),
            state = state,
            authors = authors,
            source = source
        )
    }

    companion object {
        @OptIn(DirectParsersAccess::class)
        fun fromKotatsuManga(manga: Manga, source: MangaParserSource): SavedManga {
            return SavedManga(
                id = manga.id,
                title = manga.title,
                altTitles = manga.altTitles,
                url = manga.url,
                publicUrl = manga.publicUrl,
                rating = manga.rating,
                isNsfw = manga.isNsfw,
                coverUrl = manga.coverUrl,
                largeCoverUrl = manga.largeCoverUrl,
                authors = manga.authors,
                stateName = manga.state?.name,
                sourceName = source.name

            )
        }
    }
}

@Serializable
data class ReadingHistoryEntry(
    val manga: SavedManga,
    val lastChapterId: Long,
    val lastChapterTitle: String,
    val lastChapterNumber: Float,
    val lastPageIndex: Int = 0,
    val readChapterIds: Set<Long> = emptySet(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class CachedChapter(
    val id: Long,
    val title: String? = null,
    val number: Float = 0f,
    val volume: Int = 0,
    val url: String,
    val scanlator: String? = null,
    val uploadDate: Long = 0L,
    val branch: String? = null,
    val sourceName: String
) {
    @OptIn(DirectParsersAccess::class)
    fun toKotatsuChapter(): MangaChapter? {
        val src = runCatching { MangaParserSource.valueOf(sourceName) }.getOrNull() ?: return null
        return MangaChapter(
            id = id,
            title = title,
            number = number,
            volume = volume,
            url = url,
            scanlator = scanlator,
            uploadDate = uploadDate,
            branch = branch,
            source = src
        )
    }

    companion object {
        @OptIn(DirectParsersAccess::class)
        fun fromKotatsuChapter(chapter: MangaChapter, source: MangaParserSource): CachedChapter {
            return CachedChapter(
                id = chapter.id,
                title = chapter.title,
                number = chapter.number,
                volume = chapter.volume,
                url = chapter.url,
                scanlator = chapter.scanlator,
                uploadDate = chapter.uploadDate,
                branch = chapter.branch,
                sourceName = source.name
            )
        }
    }
}

@Serializable
data class CachedMangaDetails(
    val mangaId: Long,
    val description: String? = null,
    val chapters: List<CachedChapter> = emptyList(),
    val newChaptersCount: Int = 0,
    val lastCheckedAt: Long = System.currentTimeMillis()
)


@Serializable
data class AppSettings(
    val darkTheme: Boolean = true,
    val hideNsfw: Boolean = true,
    val defaultLanguage: String = "en",
    val defaultReaderModeName: String = "SINGLE",
    val defaultRtl: Boolean = false,
    val resumeReadingOnClick: Boolean = true,
    val animScreens: Boolean = true,
    val animScreenRise: Boolean = true,
    val animBouncyToggles: Boolean = true,
    val animCoverZoom: Boolean = true,
    val animCoverFade: Boolean = true,
    val animListGlide: Boolean = true,
    val animTextExpand: Boolean = true,
    val animCoverFlight: Boolean = true,
    val maxSearchSources: Int = 60,
    val compactGrid: Boolean = false,
    val incognitoMode: Boolean = false,
    val preloadPagesCount: Int = 3,
    val customUserAgent: String = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    // v0.3.0 Network & Proxy Settings
    val proxyEnabled: Boolean = false,
    val proxyType: String = "HTTP",
    val proxyHost: String = "127.0.0.1",
    val proxyPort: Int = 7890,
    val mangadexClearanceCookie: String = "",
    // v0.3.0 Reader Customization Settings
    val readerBackgroundName: String = "DARK_GRAY", // DARK_GRAY, PURE_BLACK, SEPIA, WHITE
    val readerFitModeName: String = "FIT_SCREEN",   // FIT_SCREEN, FIT_WIDTH, ORIGINAL
    val webtoonMaxWidthDp: Int = 950,               // 750, 950, 1200, 0 (Full Width)
    val webtoonPageGapDp: Int = 0,                  // 0, 8, 16
    val hudAutoHideMillis: Long = 2500L,            // 1500, 2500, 5000, 0 (Never)
    val showCornerPageCounter: Boolean = true,
    // v0.3.0 Reader Color Correction & Webtoon Scale
    val webtoonWidthPercent: Float = 0.75f, // 0.35f (Minimized) to 1.0f (Full Width)
    val readerInvertColors: Boolean = false,
    val readerGrayscale: Boolean = false,
    val readerBrightness: Float = 0f,       // -0.5f to +0.5f
    val readerContrast: Float = 1f,         // 0.5f to 2.0f
    val readerBlueFilter: Boolean = false,
    // v0.3.0 Auto-Update & Notification Settings
    val autoCheckUpdatesEnabled: Boolean = true,
    val updateCheckIntervalHours: Int = 6,
    val notifyOnNewChapters: Boolean = true,
    val uiLanguageName: String = "ENGLISH",
    val lastAutoUpdateCheckMillis: Long = 0L,
    val checkAppUpdatesOnStartup: Boolean = true,
    val skippedAppVersion: String = "",
    val lastWhatsNewVersion: String = "",
    val anilistAccessToken: String = "",
    val mangabakaAccessToken: String = "",
    val mangabakaRefreshToken: String = "",
    val mangabakaExpiresAt: Long = 0L,
    // Periodic Backup
    val periodicBackupEnabled: Boolean = true,
    val periodicBackupIntervalHours: Int = 24,
    val periodicBackupKeepCount: Int = 5,
    val lastPeriodicBackupMillis: Long = 0L,
    // Smart Preload, Data Saver & 32-bit Color Mode
    val dataSaverEnabled: Boolean = false,
    val trueColor32Bit: Boolean = true, // true = ARGB_8888 (32-bit), false = RGB_565 (16-bit memory saver)
    val reduceOffscreenQuality: Boolean = true,
    // Sources Management
    val enableAllSources: Boolean = true,
    val disabledSourceNames: Set<String> = emptySet(),
    val lastParserCheckMillis: Long = 0L,
    val installedParserVersion: String = "bundled",
    val dohProvider: String = "CLOUDFLARE", // DISABLED, CLOUDFLARE, GOOGLE, ADGUARD, ZEROMS
    val imageProxyMode: String = "DISABLED", // DISABLED, WSRV_NL, CUSTOM
    val customImageProxyUrl: String = "",
    val notifyAllTitles: Boolean = false,
    val runInBackgroundTray: Boolean = true,
    val launchOnStartupMinimized: Boolean = false,
    // v0.4.3 Themes, Christmas Special & Reader Page Animations
    val appThemeMode: String = "DARK",          // DARK, LIGHT, AMOLED, MIDNIGHT_BLUE, SAKURA, CHRISTMAS
    val previousThemeMode: String = "DARK",     // Restored automatically after Christmas season ends
    val christmasSnowEnabled: Boolean = true,
    val christmasAutoOffered2026: Boolean = false,
    val pageTransitionStyle: String = "SLIDE",  // NONE, SLIDE, FADE, CURL_DEPTH
    val customPrimaryColor: Long = 0xFF82B1FF,
    val customSecondaryColor: Long = 0xFF80CBC4,
    val customBackgroundColor: Long = 0xFF10131A,
    val customCardColor: Long = 0xFF1B202C,
    val customSnowColor: Long = 0xFFFFFFFF,
    // Kotatsu-Redo / kotatsu-syncserver Synchronization
    val kotatsuSyncEnabled: Boolean = false,
    val kotatsuSyncServerUrl: String = "https://kotatsuredo.app",
    val kotatsuSyncEmail: String = "",
    val kotatsuSyncToken: String = "",
    val kotatsuSyncIntervalHours: Int = 6,
    val lastKotatsuSyncMillis: Long = 0L,
    val deletedFavoriteIds: Map<Long, Long> = emptyMap(),
    val deletedHistoryIds: Map<Long, Long> = emptyMap(),
    val deletedCategoryIds: Map<Long, Long> = emptyMap(),
    val selectedPanelModel: String = "FAST_10MB",
    val panelViewEnabled: Boolean = false,
    val panelDirection: String = "RTL",
    val customPanelModels: List<CustomPanelModel> = emptyList(),
    val smoothScrollEnabled: Boolean = true,
    val smoothScrollStepPx: Float = 155f,      // Fastness: 60f (Slow) .. 280f (Ultra Fast)
    val smoothScrollStiffness: Float = 240f,   // Smoothness: 120f (Very Soft Glide) .. 550f (Snappy)
    val autoBindTrackers: Boolean = true,
    val autoBindAttemptedIds: Set<Long> = emptySet(),
    // Windows Desktop Complete Edition Extensions
    val lastActiveTab: String = "HOME",
    val sidebarCollapsed: Boolean = true,
    val windowWidth: Int = 1280,
    val windowHeight: Int = 820,
    val windowX: Int = -1,
    val windowY: Int = -1,
    val windowMaximized: Boolean = false,
    val useSystemTheme: Boolean = false,
    val accentColorHex: Long = 0xFF0078D4,
    val gridCoverSizeDp: Int = 155,
    val libraryListMode: Boolean = false,
    val homeViewMode: String = "GRID", // GRID or LIST
    val customDownloadDir: String = "",
    val maxConcurrentDownloads: Int = 2,
    val autoCleanupReadDownloads: Boolean = false,
    val performanceMode: String = "BALANCED", // BATTERY, BALANCED, PERFORMANCE
    val imageCacheSizeMb: Int = 512,
    val networkTimeoutSeconds: Int = 25,
    val networkRetryCount: Int = 2,
    val readerRotationDegrees: Int = 0,
    val shortcutNextPage: String = "RIGHT",
    val shortcutPrevPage: String = "LEFT",
    val shortcutFullscreen: String = "F11",
    val shortcutAltFullscreen: String = "F",
    val shortcutSpaceNext: Boolean = true,
    val homeSectionsOrder: List<String> = listOf(
        "CONTINUE_READING",
        "RECENTLY_UPDATED",
        "RECENTLY_READ",
        "BOOKMARKED_MANGA",
        "ACTIVE_DOWNLOADS",
        "POPULAR_MANGA",
        "RECENTLY_ADDED",
        "LATEST_CHAPTERS",
        "RECENT_SOURCES",
        "READING_STATS"
    ),
    val hiddenHomeSections: Set<String> = emptySet(),
    // AI ONNX Colorization Settings
    val colorizationModelId: String = "manga_colorizer_v2_int8",
    val colorizationStyle: String = "NATURAL_ANIME",
    val colorizationContentPreset: String = "AUTO",
    val colorizationLongSide: Int = 576,
    val colorizationReferencePath: String = "",
    val colorizationCustomSaturation: Float = 1.0f,
    val colorizationCustomContrast: Float = 1.0f,
    val colorizationCustomBrightness: Float = 0.0f,
    val colorizationCustomTemperature: Float = 0.0f,
    val colorizationSkinColorHex: Long = 0xFFF5C9A6,
    val colorizationHairColorHex: Long = 0xFF5B4A6A,
    val colorizationBgColorHex: Long = 0xFF7FA6C9,
    val colorizationCpuThreads: Int = 4,
    val colorizationPreferGpu: Boolean = true,
    val colorizationPreserveLineArt: Boolean = true,
    val colorizationAutoDownloaded: Boolean = false,
    val panelOnboardingSeen: Boolean = false,
    val startScreen: String = "HOME",
)

@Serializable
data class PageBookmark(
    val id: String,
    val mangaId: Long,
    val mangaTitle: String,
    val coverUrl: String? = null,
    val publicUrl: String = "",
    val sourceName: String,
    val chapterId: Long,
    val chapterTitle: String,
    val chapterNumber: Float = 0f,
    val pageIndex: Int = 0,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class DownloadHistoryEntry(
    val id: String,
    val mangaId: Long,
    val mangaTitle: String,
    val sourceName: String,
    val chaptersCount: Int,
    val totalBytes: Long = 0L,
    val status: String = "COMPLETED", // COMPLETED, FAILED, CANCELLED
    val errorMessage: String? = null,
    val completedAt: Long = System.currentTimeMillis()
)

@Serializable
data class PersistedDownloadTask(
    val manga: SavedManga,
    val chapterIds: List<Long>,
    val formatName: String = "IMAGES",
    val destinationDir: String = "",
    val statusName: String = "PAUSED",
    val createdAt: Long = System.currentTimeMillis()
)





@Serializable
data class PerMangaReaderSettings(
    val readerModeName: String = "SINGLE",
    val isRightToLeft: Boolean = false,
    val webtoonWidthPercent: Float = 0.75f,
    val selectedBranch: String? = null,
)

@Serializable
data class TrackedMangaBinding(
    val trackerId: String,        // "ANILIST" or "MANGABAKA"
    val remoteSeriesId: String,   // AniList mediaId or MangaBaka seriesId
    val remoteTitle: String,
    val remoteUrl: String = "",
    val lastSyncedChapter: Int = 0,
    val totalRemoteChapters: Int? = null,
    val status: String = "CURRENT" // CURRENT, COMPLETED, PLANNING, PAUSED, DROPPED
)

@Serializable
data class KotatsuBackupData(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val favorites: List<SavedManga> = emptyList(),
    val history: List<ReadingHistoryEntry> = emptyList(),
    val cachedDetails: Map<Long, CachedMangaDetails> = emptyMap(),
    val perMangaReaderSettings: Map<Long, PerMangaReaderSettings> = emptyMap(),
    val trackedManga: Map<Long, List<TrackedMangaBinding>> = emptyMap(),
    val categories: List<FavoriteCategory> = emptyList(),
    val updateFeed: List<UpdateFeedItem> = emptyList(),
    val bookmarks: List<PageBookmark> = emptyList(),
    val downloadHistory: List<DownloadHistoryEntry> = emptyList(),
    val persistedDownloads: List<PersistedDownloadTask> = emptyList(),
)

@Serializable
data class FavoriteCategory(
    val id: String,
    val name: String,
    val order: Int = 0
)

@Serializable
data class UpdateFeedItem(
    val id: String,
    val mangaId: Long,
    val mangaTitle: String,
    val coverUrl: String? = null,
    val sourceName: String,
    val newChaptersCount: Int,
    val latestChapterTitle: String = "",
    val foundAt: Long = System.currentTimeMillis()
)

@kotlinx.serialization.Serializable
data class CustomPanelModel(
    val id: String,
    val displayName: String,
    val fileName: String,
    val architecture: String,
    val fallbackInputSize: Int = 640
)


enum class ModelArchitecture { YOLO, DETR }


class UserDataStore(
    private val appDir: File = File(System.getProperty("user.home"), ".kotatsu-desktop").apply { mkdirs() }
) {
    init {
        appDir.mkdirs()
    }
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Active save file stored in C:\Users\<YourName>\.kotatsu-desktop\userdata.json
    private val dataFile = File(appDir, "userdata.json")

    private var currentData: KotatsuBackupData = loadFromDisk()

    fun getSettings(): AppSettings = currentData.settings

    @Synchronized
    fun updateSettings(newSettings: AppSettings) {
        currentData = currentData.copy(settings = newSettings)
        saveToDisk()
    }

    @Synchronized
    fun clearHistory() {
        val now = System.currentTimeMillis()
        val deletedMap = currentData.settings.deletedHistoryIds.toMutableMap()
        currentData.history.forEach { deletedMap[it.manga.id] = now }
        currentData = currentData.copy(
            history = emptyList(),
            settings = currentData.settings.copy(deletedHistoryIds = deletedMap)
        )
        saveToDisk()
    }

    fun getStoragePath(): String = dataFile.absolutePath

    private fun loadFromDisk(): KotatsuBackupData {
        val backupFile = File(appDir, "userdata.json.bak")
        readData(dataFile)?.let { return it }

        // Keep the unreadable file for manual recovery instead of overwriting it
        if (dataFile.exists()) {
            val copy = File(appDir, "userdata.corrupt-${System.currentTimeMillis()}.json")
            runCatching { dataFile.copyTo(copy) }.onSuccess { dataFile.delete() }
        }

        val rolling = File(appDir, "backups")
            .listFiles { f -> f.isFile && f.name.startsWith("kotatsu_auto_") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        return (listOf(backupFile) + rolling).firstNotNullOfOrNull { readData(it) } ?: KotatsuBackupData()
    }

    private fun readData(file: File): KotatsuBackupData? =
        if (!file.exists()) null
        else runCatching { json.decodeFromString<KotatsuBackupData>(file.readText()) }.getOrNull()

    /** Writes to a temp file, forces it to disk, then swaps it in, so the target is never half-written. */
    private fun writeSafely(target: File, text: String) {
        val tmp = File(target.absoluteFile.parentFile, "${target.name}.tmp")
        java.io.FileOutputStream(tmp).use {
            it.write(text.toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }
        try {
            java.nio.file.Files.move(
                tmp.toPath(),
                target.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE
            )
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            java.nio.file.Files.move(
                tmp.toPath(),
                target.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    @Synchronized
    private fun saveToDisk() {
        runCatching {
            if (dataFile.exists()) {
                runCatching { dataFile.copyTo(File(appDir, "userdata.json.bak"), overwrite = true) }
            }
            writeSafely(dataFile, json.encodeToString(currentData))
        }.onFailure { it.printStackTrace() } // A failed save leaves the previous file untouched
    }

    fun getFavorites(): List<SavedManga> = currentData.favorites.sortedByDescending { it.addedAt }

    fun getHistory(): List<ReadingHistoryEntry> = currentData.history.sortedByDescending { it.updatedAt }

    fun isFavorite(mangaId: Long): Boolean = currentData.favorites.any { it.id == mangaId }

    fun getHistoryForManga(mangaId: Long): ReadingHistoryEntry? =
        currentData.history.find { it.manga.id == mangaId }

    fun getPerMangaReaderSettings(mangaId: Long): PerMangaReaderSettings? =
        currentData.perMangaReaderSettings[mangaId]

    @Synchronized
    fun savePerMangaReaderSettings(mangaId: Long, prefs: PerMangaReaderSettings) {
        currentData = currentData.copy(
            perMangaReaderSettings = currentData.perMangaReaderSettings + (mangaId to prefs)
        )
        saveToDisk()
    }

    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun toggleFavorite(manga: Manga, source: MangaParserSource): Boolean {
        val exists = isFavorite(manga.id)
        val updatedFavorites = if (exists) {
            currentData.favorites.filterNot { it.id == manga.id }
        } else {
            listOf(SavedManga.fromKotatsuManga(manga, source)) + currentData.favorites
        }
        currentData = currentData.copy(favorites = updatedFavorites)
        saveToDisk()
        return !exists
    }



    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun recordReadingProgress(
        manga: Manga,
        source: MangaParserSource,
        chapter: MangaChapter,
        pageIndex: Int
    ) {
        val existing = getHistoryForManga(manga.id)
        val updatedReadChapters = (existing?.readChapterIds ?: emptySet()) + chapter.id
        val newEntry = ReadingHistoryEntry(
            manga = SavedManga.fromKotatsuManga(manga, source),
            lastChapterId = chapter.id,
            lastChapterTitle = chapter.title ?: "Chapter ${chapter.number}",
            lastChapterNumber = chapter.number,
            lastPageIndex = pageIndex,
            readChapterIds = updatedReadChapters,
            updatedAt = System.currentTimeMillis()
        )
        val otherEntries = currentData.history.filterNot { it.manga.id == manga.id }
        currentData = currentData.copy(
            history = listOf(newEntry) + otherEntries,
            settings = currentData.settings.copy(
                deletedHistoryIds = currentData.settings.deletedHistoryIds - manga.id
            )
        )
        saveToDisk()
        clearBadgeIfLatestRead(manga.id, chapter.id)
    }




    // --- BACKUP & RESTORE ---

    fun exportBackupTo(targetFile: File) {
        val exportPayload = currentData.copy(exportedAt = System.currentTimeMillis())
        writeSafely(targetFile, json.encodeToString(exportPayload))
    }

    // Restores & merges a backup JSON file without losing existing newer progress
    @Synchronized
    fun importBackupFrom(backupFile: File): Pair<Int, Int> {
        val imported = json.decodeFromString<KotatsuBackupData>(backupFile.readText())
        // Merge Favorites by ID (keep existing + add new from backup)
        val mergedFavoritesMap = LinkedHashMap<Long, SavedManga>()
        imported.favorites.forEach { mergedFavoritesMap[it.id] = it }
        currentData.favorites.forEach { mergedFavoritesMap[it.id] = it }

        // Merge History by Manga ID (keep whichever has the newer updatedAt timestamp + combine readChapterIds)
        val mergedHistoryMap = LinkedHashMap<Long, ReadingHistoryEntry>()
        imported.history.forEach { mergedHistoryMap[it.manga.id] = it }
        currentData.history.forEach { local ->
            val fromBackup = mergedHistoryMap[local.manga.id]
            if (fromBackup == null) {
                mergedHistoryMap[local.manga.id] = local
            } else {
                val combinedReadIds = local.readChapterIds + fromBackup.readChapterIds
                val newer = if (local.updatedAt >= fromBackup.updatedAt) local else fromBackup
                mergedHistoryMap[local.manga.id] = newer.copy(readChapterIds = combinedReadIds)
            }
        }

        currentData = KotatsuBackupData(
            version = 1,
            exportedAt = System.currentTimeMillis(),
            favorites = mergedFavoritesMap.values.toList(),
            history = mergedHistoryMap.values.toList()
        )

        saveToDisk()
        return mergedFavoritesMap.size to mergedHistoryMap.size

    }

    fun getCachedDetails(mangaId: Long): CachedMangaDetails? = currentData.cachedDetails[mangaId]

    // Clears the "new chapter" badge once the newest chapter (of that branch) has been read
    private fun clearBadgeIfLatestRead(mangaId: Long, chapterId: Long) {
        if (getNewChaptersCount(mangaId) == 0) return
        val chapters = currentData.cachedDetails[mangaId]?.chapters ?: return
        val read = chapters.find { it.id == chapterId } ?: return
        if (chapters.any { it.branch == read.branch && it.number > read.number }) return
        clearFavoriteNewChapterBadge(mangaId)
        removeUpdateFeedItem(mangaId)
    }

    @Synchronized
    fun clearNewChaptersBadge(mangaId: Long) {
        val existing = currentData.cachedDetails[mangaId] ?: return
        if (existing.newChaptersCount > 0) {
            val updated = currentData.cachedDetails + (mangaId to existing.copy(newChaptersCount = 0))
            currentData = currentData.copy(cachedDetails = updated)
            saveToDisk()
        }
    }

    /**
     * Saves fresh chapters for a manga and returns how many brand-new chapters were detected
     * compared to the previously cached list.
     */
    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun updateCachedDetails(
        manga: Manga,
        source: MangaParserSource,
        freshChapters: List<MangaChapter>,
        isBackgroundUpdateCheck: Boolean = false
    ): Int {
        val existing = currentData.cachedDetails[manga.id]
        val cachedList = freshChapters.map { CachedChapter.fromKotatsuChapter(it, source) }

        val newlyFoundCount = if (existing != null && existing.chapters.isNotEmpty()) {
            val oldIds = existing.chapters.map { it.id }.toSet()
            freshChapters.count { it.id !in oldIds }
        } else {
            0
        }

        val badgeCount = if (isBackgroundUpdateCheck) {
            (existing?.newChaptersCount ?: 0) + newlyFoundCount
        } else {
            0 // User is actively viewing this manga right now, so clear the unread badge
        }

        val newRecord = CachedMangaDetails(
            mangaId = manga.id,
            description = manga.description ?: existing?.description,
            chapters = cachedList,
            newChaptersCount = badgeCount,
            lastCheckedAt = System.currentTimeMillis()
        )

        val freshCover = manga.coverUrl?.takeIf { it.isNotBlank() }
        val freshLargeCover = manga.largeCoverUrl?.takeIf { it.isNotBlank() }

        val updatedFavorites = if (freshCover != null || freshLargeCover != null) {
            currentData.favorites.map { fav ->
                if (fav.id == manga.id) {
                    fav.copy(
                        coverUrl = freshCover ?: fav.coverUrl,
                        largeCoverUrl = freshLargeCover ?: fav.largeCoverUrl
                    )
                } else fav
            }
        } else currentData.favorites

        val updatedHistory = if (freshCover != null || freshLargeCover != null) {
            currentData.history.map { entry ->
                if (entry.manga.id == manga.id) {
                    entry.copy(
                        manga = entry.manga.copy(
                            coverUrl = freshCover ?: entry.manga.coverUrl,
                            largeCoverUrl = freshLargeCover ?: entry.manga.largeCoverUrl
                        )
                    )
                } else entry
            }
        } else currentData.history

        currentData = currentData.copy(
            favorites = updatedFavorites,
            history = updatedHistory,
            cachedDetails = currentData.cachedDetails + (manga.id to newRecord)
        )
        saveToDisk()
        return newlyFoundCount

    }

    @Synchronized
    fun removeFavorite(mangaId: Long) {
        currentData = currentData.copy(
            favorites = currentData.favorites.filterNot { it.id == mangaId },
            settings = currentData.settings.copy(
                deletedFavoriteIds = currentData.settings.deletedFavoriteIds + (mangaId to System.currentTimeMillis())
            )
        )
        saveToDisk()
    }

    @Synchronized
    fun removeFromHistory(mangaId: Long) {
        currentData = currentData.copy(
            history = currentData.history.filterNot { it.manga.id == mangaId },
            settings = currentData.settings.copy(
                deletedHistoryIds = currentData.settings.deletedHistoryIds + (mangaId to System.currentTimeMillis())
            )
        )
        saveToDisk()
    }

    @Synchronized
    fun removeHistoryEntries(mangaIds: Set<Long>) {
        if (mangaIds.isEmpty()) return
        val now = System.currentTimeMillis()
        val deletedMap = currentData.settings.deletedHistoryIds.toMutableMap()
        mangaIds.forEach { deletedMap[it] = now }
        currentData = currentData.copy(
            history = currentData.history.filterNot { it.manga.id in mangaIds },
            settings = currentData.settings.copy(deletedHistoryIds = deletedMap)
        )
        saveToDisk()
    }

    @Synchronized
    fun restoreHistoryEntries(entries: List<ReadingHistoryEntry>) {
        if (entries.isEmpty()) return
        val byId = currentData.history.associateBy { it.manga.id }.toMutableMap()
        val deletedMap = currentData.settings.deletedHistoryIds.toMutableMap()
        entries.forEach { entry ->
            byId[entry.manga.id] = entry
            deletedMap.remove(entry.manga.id)
        }
        currentData = currentData.copy(
            history = byId.values.sortedByDescending { it.updatedAt },
            settings = currentData.settings.copy(deletedHistoryIds = deletedMap)
        )
        saveToDisk()
    }

    @Synchronized
    fun resetReadChapters(mangaId: Long) {
        val existing = getHistoryForManga(mangaId) ?: return
        val updatedEntry = existing.copy(
            lastPageIndex = 0,
            readChapterIds = emptySet(),
            updatedAt = System.currentTimeMillis()
        )
        val others = currentData.history.filterNot { it.manga.id == mangaId }
        currentData = currentData.copy(history = listOf(updatedEntry) + others)
        saveToDisk()
    }

    private fun parseAndroidMangaObject(obj: JsonObject): SavedManga? {
        val id = obj["manga_id"]?.jsonPrimitive?.longOrNull
            ?: obj["id"]?.jsonPrimitive?.longOrNull
            ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return null
        val publicUrl = obj["public_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["publicUrl"]?.jsonPrimitive?.contentOrNull
            ?: url
        val coverUrl = obj["cover_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["coverUrl"]?.jsonPrimitive?.contentOrNull
        val largeCoverUrl = obj["large_cover_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["largeCoverUrl"]?.jsonPrimitive?.contentOrNull
        val rating = obj["rating"]?.jsonPrimitive?.contentOrNull?.toFloatOrNull() ?: -1f
        val stateName = obj["state"]?.jsonPrimitive?.contentOrNull
        val rawSource = obj["source"]?.jsonPrimitive?.contentOrNull ?: return null
        val sourceName = rawSource.substringAfter("plugin.jar:")
        val author = obj["author"]?.jsonPrimitive?.contentOrNull
        val altTitle = obj["alt_title"]?.jsonPrimitive?.contentOrNull
        val isNsfw = obj["nsfw"]?.jsonPrimitive?.booleanOrNull
            ?: (obj["content_rating"]?.jsonPrimitive?.contentOrNull in setOf("ADULT", "SUGGESTIVE"))

        return SavedManga(
            id = id,
            title = title,
            altTitles = listOfNotNull(altTitle).filter { it.isNotBlank() }.toSet(),
            url = url,
            publicUrl = publicUrl,
            rating = rating,
            coverUrl = coverUrl,
            largeCoverUrl = largeCoverUrl,
            stateName = stateName,
            sourceName = sourceName,
            authors = listOfNotNull(author).filter { it.isNotBlank() }.toSet(),
            isNsfw = isNsfw
        )
    }

    /**
     * Imports favorites and reading history from an official Android Kotatsu `.bk.zip` backup file,
     * merging them safely with existing desktop data.
     */
    @Synchronized
    fun importKotatsuAndroidZip(zipFile: File): Pair<Int, Int> {
        var favouritesJsonText: String? = null
        var historyJsonText: String? = null

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val entryName = entry.name.substringAfterLast('/').substringBefore('.')
                    when (entryName.lowercase()) {
                        "favourites", "favorites" -> {
                            favouritesJsonText = zis.readBytes().toString(Charsets.UTF_8)
                        }
                        "history" -> {
                            historyJsonText = zis.readBytes().toString(Charsets.UTF_8)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val importedFavorites = mutableListOf<SavedManga>()
        favouritesJsonText?.let { raw ->
            val root: JsonElement = json.parseToJsonElement(raw)
            if (root is JsonArray) {
                for (item in root) {
                    val itemObj = item.jsonObject
                    val mangaObj = itemObj["manga"]?.jsonObject ?: itemObj
                    parseAndroidMangaObject(mangaObj)?.let { importedFavorites.add(it) }
                }
            }
        }

        val importedHistory = mutableListOf<ReadingHistoryEntry>()
        historyJsonText?.let { raw ->
            val root: JsonElement = json.parseToJsonElement(raw)
            if (root is JsonArray) {
                for (item in root) {
                    val itemObj = item.jsonObject
                    val mangaObj = itemObj["manga"]?.jsonObject ?: continue
                    val savedManga = parseAndroidMangaObject(mangaObj) ?: continue
                    val chapterId = itemObj["chapter_id"]?.jsonPrimitive?.longOrNull
                        ?: itemObj["chapterId"]?.jsonPrimitive?.longOrNull
                        ?: 0L
                    val pageIndex = itemObj["page"]?.jsonPrimitive?.intOrNull ?: 0
                    val updatedAt = itemObj["updated_at"]?.jsonPrimitive?.longOrNull
                        ?: itemObj["updatedAt"]?.jsonPrimitive?.longOrNull
                        ?: System.currentTimeMillis()

                    importedHistory.add(
                        ReadingHistoryEntry(
                            manga = savedManga,
                            lastChapterId = chapterId,
                            lastChapterTitle = if (chapterId != 0L) "Chapter (Imported)" else "Started",
                            lastChapterNumber = 0f,
                            lastPageIndex = pageIndex,
                            readChapterIds = if (chapterId != 0L) setOf(chapterId) else emptySet(),
                            updatedAt = updatedAt
                        )
                    )
                }
            }
        }

        // Merge with existing desktop Favorites & History without duplicates
        val existingFavIds = currentData.favorites.map { it.id }.toSet()
        val mergedFavorites = currentData.favorites + importedFavorites.filter { it.id !in existingFavIds }

        val existingHistIds = currentData.history.map { it.manga.id }.toSet()
        val mergedHistory = (currentData.history + importedHistory.filter { it.manga.id !in existingHistIds })
            .sortedByDescending { it.updatedAt }

        currentData = currentData.copy(
            favorites = mergedFavorites,
            history = mergedHistory
        )
        saveToDisk()

        return importedFavorites.size to importedHistory.size
    }

    @Synchronized
    fun updateFavoriteNewChapterCount(mangaId: Long, newCount: Int, latestTotalChapters: Int) {
        val updatedFavorites = currentData.favorites.map { fav ->
            if (fav.id == mangaId) {
                fav.copy(
                    newChaptersCount = newCount.coerceAtLeast(0),
                    lastCheckedChapterCount = latestTotalChapters.coerceAtLeast(fav.lastCheckedChapterCount)
                )
            } else fav
        }
        currentData = currentData.copy(favorites = updatedFavorites)
        saveToDisk()
    }

    @Synchronized
    fun clearFavoriteNewChapterBadge(mangaId: Long, currentTotalChapters: Int = 0) {
        val updatedFavorites = currentData.favorites.map { fav ->
            if (fav.id == mangaId) {
                fav.copy(
                    newChaptersCount = 0,
                    lastCheckedChapterCount = currentTotalChapters.coerceAtLeast(fav.lastCheckedChapterCount)
                )
            } else fav
        }
        currentData = currentData.copy(favorites = updatedFavorites)
        saveToDisk()
        clearNewChaptersBadge(mangaId)
    }

    @Synchronized
    fun toggleFavoriteNotify(mangaId: Long): Boolean {
        var updatedState = true
        currentData = currentData.copy(
            favorites = currentData.favorites.map { fav ->
                if (fav.id == mangaId) {
                    updatedState = !fav.notifyOnUpdates
                    fav.copy(notifyOnUpdates = updatedState)
                } else fav
            }
        )
        saveToDisk()
        return updatedState
    }

    fun isNotifyEnabled(mangaId: Long): Boolean =
        currentData.favorites.find { it.id == mangaId }?.notifyOnUpdates == true

    @Synchronized
    fun toggleHistoryNotify(entry: ReadingHistoryEntry): Boolean {
        val existingFav = currentData.favorites.find { it.id == entry.manga.id }
        return if (existingFav != null) {
            toggleFavoriteNotify(entry.manga.id)
        } else {
            val newFav = entry.manga.copy(
                addedAt = System.currentTimeMillis(),
                notifyOnUpdates = true
            )
            currentData = currentData.copy(favorites = listOf(newFav) + currentData.favorites)
            saveToDisk()
            true
        }
    }

    fun getTrackedBindings(mangaId: Long): List<TrackedMangaBinding> =
        currentData.trackedManga[mangaId].orEmpty()

    @Synchronized
    fun saveTrackedBinding(mangaId: Long, binding: TrackedMangaBinding) {
        val existing = currentData.trackedManga[mangaId].orEmpty()
            .filterNot { it.trackerId == binding.trackerId }
        currentData = currentData.copy(
            trackedManga = currentData.trackedManga + (mangaId to (existing + binding))
        )
        saveToDisk()
    }

    @Synchronized
    fun removeTrackedBinding(mangaId: Long, trackerId: String) {
        val updated = currentData.trackedManga[mangaId].orEmpty()
            .filterNot { it.trackerId == trackerId }
        currentData = currentData.copy(
            trackedManga = if (updated.isEmpty()) currentData.trackedManga - mangaId
            else currentData.trackedManga + (mangaId to updated)
        )
        saveToDisk()
    }

    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun applyRemoteProgress(
        manga: Manga,
        source: MangaParserSource,
        chapters: List<MangaChapter>,
        remoteChapterNumber: Int
    ): Int {
        if (remoteChapterNumber <= 0 || chapters.isEmpty()) return 0

        val matchingChapters = chapters.filter { ch ->
            val num = if (ch.number > 0f) ch.number
            else Regex("(\\d+(?:\\.\\d+)?)").find(ch.title.orEmpty())?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
            num > 0f && num <= remoteChapterNumber.toFloat()
        }
        if (matchingChapters.isEmpty()) return 0

        val latestReached = matchingChapters.maxByOrNull { ch ->
            if (ch.number > 0f) ch.number
            else Regex("(\\d+(?:\\.\\d+)?)").find(ch.title.orEmpty())?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
        } ?: return 0

        val existing = getHistoryForManga(manga.id)
        val combinedReadIds = (existing?.readChapterIds ?: emptySet()) + matchingChapters.map { it.id }

        val updatedEntry = ReadingHistoryEntry(
            manga = existing?.manga ?: SavedManga.fromKotatsuManga(manga, source),
            lastChapterId = latestReached.id,
            lastChapterTitle = latestReached.title ?: "Chapter ${latestReached.number}",
            lastChapterNumber = latestReached.number,
            lastPageIndex = if (existing?.lastChapterId == latestReached.id) existing.lastPageIndex else 0,
            readChapterIds = combinedReadIds,
            updatedAt = System.currentTimeMillis()
        )

        val otherEntries = currentData.history.filterNot { it.manga.id == manga.id }
        currentData = currentData.copy(history = listOf(updatedEntry) + otherEntries)
        saveToDisk()
        return matchingChapters.size
    }

    // --- CUSTOM FAVORITES CATEGORIES ---

    fun getAllTrackedBindings(): Map<Long, List<TrackedMangaBinding>> = currentData.trackedManga

    fun getCategories(): List<FavoriteCategory> = currentData.categories.sortedBy { it.order }

    @Synchronized
    fun renameCategory(categoryId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        currentData = currentData.copy(
            categories = currentData.categories.map { if (it.id == categoryId) it.copy(name = clean) else it }
        )
        saveToDisk()
    }

    @Synchronized
    fun reorderCategories(orderedIds: List<String>) {
        val orderMap = orderedIds.withIndex().associate { it.value to it.index }
        currentData = currentData.copy(
            categories = currentData.categories.map { cat ->
                cat.copy(order = orderMap[cat.id] ?: cat.order)
            }.sortedBy { it.order }
        )
        saveToDisk()
    }

    @Synchronized
    fun createCategory(name: String): FavoriteCategory? {
        val clean = name.trim()
        if (clean.isBlank()) return null
        val newCat = FavoriteCategory(
            id = "cat_${System.currentTimeMillis()}",
            name = clean,
            order = currentData.categories.size
        )
        currentData = currentData.copy(categories = currentData.categories + newCat)
        saveToDisk()
        return newCat
    }

    @Synchronized
    fun deleteCategory(categoryId: String) {
        currentData = currentData.copy(
            categories = currentData.categories.filterNot { it.id == categoryId },
            favorites = currentData.favorites.map { fav ->
                fav.copy(categoryIds = fav.categoryIds - categoryId)
            }
        )
        saveToDisk()
    }

    @Synchronized
    fun setFavoriteCategories(mangaId: Long, categoryIds: Set<String>) {
        currentData = currentData.copy(
            favorites = currentData.favorites.map { fav ->
                if (fav.id == mangaId) fav.copy(categoryIds = categoryIds) else fav
            }
        )
        saveToDisk()
    }

    // --- PERIODIC AUTOMATIC BACKUP WITH ROTATION ---

    fun getPeriodicBackupDir(): File = File(appDir, "backups").apply { mkdirs() }

    fun runPeriodicBackupIfDue(settings: AppSettings, onSettingsUpdated: (AppSettings) -> Unit): File? {
        if (!settings.periodicBackupEnabled) return null
        val intervalMs = settings.periodicBackupIntervalHours.coerceAtLeast(1) * 3_600_000L
        val now = System.currentTimeMillis()
        if (now - settings.lastPeriodicBackupMillis < intervalMs) return null

        return createRollingBackup(keepCount = settings.periodicBackupKeepCount).also {
            onSettingsUpdated(settings.copy(lastPeriodicBackupMillis = now))
        }
    }

    fun createRollingBackup(keepCount: Int = 5): File {
        val backupDir = getPeriodicBackupDir()
        val stamp = java.time.LocalDateTime.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
        val target = File(backupDir, "kotatsu_auto_$stamp.json")
        exportBackupTo(target)

        // Prune oldest rolling backups beyond keepCount
        val allBackups = backupDir.listFiles { f -> f.isFile && f.name.startsWith("kotatsu_auto_") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        allBackups.drop(keepCount.coerceAtLeast(1)).forEach { runCatching { it.delete() } }
        return target
    }

    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun migrateMangaSource(
        oldMangaId: Long,
        newManga: Manga,
        newSource: MangaParserSource
    ) {
        val newSaved = SavedManga.fromKotatsuManga(newManga, newSource)

        // 1. Migrate Favorite entry (preserving categories, addedAt, and notification flag)
        val oldFav = currentData.favorites.find { it.id == oldMangaId }
        val updatedFavorites = if (oldFav != null) {
            val migratedFav = newSaved.copy(
                addedAt = oldFav.addedAt,
                notifyOnUpdates = oldFav.notifyOnUpdates,
                categoryIds = oldFav.categoryIds
            )
            listOf(migratedFav) + currentData.favorites.filterNot { it.id == oldMangaId || it.id == newManga.id }
        } else {
            currentData.favorites
        }

        // 2. Migrate Reading History entry (preserving last chapter number & page)
        val oldHist = currentData.history.find { it.manga.id == oldMangaId }
        val updatedHistory = if (oldHist != null) {
            val migratedHist = oldHist.copy(
                manga = newSaved,
                updatedAt = System.currentTimeMillis()
            )
            listOf(migratedHist) + currentData.history.filterNot { it.manga.id == oldMangaId || it.manga.id == newManga.id }
        } else {
            currentData.history
        }

        // 3. Migrate Tracker Bindings (AniList / MangaBaka)
        val oldTrackers = currentData.trackedManga[oldMangaId]
        val updatedTrackers = if (!oldTrackers.isNullOrEmpty()) {
            (currentData.trackedManga - oldMangaId) + (newManga.id to oldTrackers)
        } else {
            currentData.trackedManga
        }

        currentData = currentData.copy(
            favorites = updatedFavorites,
            history = updatedHistory,
            trackedManga = updatedTrackers
        )
        saveToDisk()
    }

    fun getNewChaptersCount(mangaId: Long): Int {
        val favCount = currentData.favorites.find { it.id == mangaId }?.newChaptersCount ?: 0
        val cacheCount = currentData.cachedDetails[mangaId]?.newChaptersCount ?: 0
        return maxOf(favCount, cacheCount)
    }

    fun getWatchedTitlesForUpdateCheck(includeAllTitles: Boolean): List<SavedManga> {
        val watchedFavs = if (includeAllTitles) {
            currentData.favorites
        } else {
            currentData.favorites.filter { it.notifyOnUpdates }
        }
        if (!includeAllTitles) return watchedFavs

        // Combine Favorites + History without duplicate manga IDs
        val seenIds = watchedFavs.map { it.id }.toMutableSet()
        val extraFromHistory = currentData.history
            .map { it.manga }
            .filter { seenIds.add(it.id) }
        return watchedFavs + extraFromHistory
    }

    fun getUpdateFeed(): List<UpdateFeedItem> =
        currentData.updateFeed.sortedByDescending { it.foundAt }

    @Synchronized
    fun recordUpdateFeedItem(
        manga: SavedManga,
        newChaptersCount: Int,
        latestChapterTitle: String
    ) {
        if (newChaptersCount <= 0) return
        val existing = currentData.updateFeed.find { it.mangaId == manga.id }
        val updatedEntry = UpdateFeedItem(
            id = "feed_${manga.id}_${System.currentTimeMillis()}",
            mangaId = manga.id,
            mangaTitle = manga.title,
            coverUrl = manga.coverUrl,
            sourceName = manga.sourceName,
            newChaptersCount = (existing?.newChaptersCount ?: 0) + newChaptersCount,
            latestChapterTitle = latestChapterTitle.ifBlank { existing?.latestChapterTitle.orEmpty() },
            foundAt = System.currentTimeMillis()
        )
        val others = currentData.updateFeed.filterNot { it.mangaId == manga.id }
        currentData = currentData.copy(updateFeed = listOf(updatedEntry) + others)
        saveToDisk()
    }

    @Synchronized
    fun removeUpdateFeedItem(mangaId: Long) {
        currentData = currentData.copy(
            updateFeed = currentData.updateFeed.filterNot { it.mangaId == mangaId }
        )
        saveToDisk()
    }

    @Synchronized
    fun clearAllUpdateFeed() {
        currentData = currentData.copy(
            updateFeed = emptyList(),
            favorites = currentData.favorites.map { it.copy(newChaptersCount = 0) },
            cachedDetails = currentData.cachedDetails.mapValues { (_, d) -> d.copy(newChaptersCount = 0) }
        )
        saveToDisk()
    }

    private fun SavedManga.toSyncMangaJson(): JsonObject =
        kotlinx.serialization.json.buildJsonObject {
            put("manga_id", kotlinx.serialization.json.JsonPrimitive(id))
            put("title", kotlinx.serialization.json.JsonPrimitive(title))
            put("alt_title", kotlinx.serialization.json.JsonPrimitive(altTitles.firstOrNull().orEmpty()))
            put("url", kotlinx.serialization.json.JsonPrimitive(url))
            put("public_url", kotlinx.serialization.json.JsonPrimitive(publicUrl))
            put("rating", kotlinx.serialization.json.JsonPrimitive(rating))
            put("content_rating", kotlinx.serialization.json.JsonPrimitive(if (isNsfw) "ADULT" else "SAFE"))
            put("cover_url", kotlinx.serialization.json.JsonPrimitive(coverUrl.orEmpty()))
            put("large_cover_url", kotlinx.serialization.json.JsonPrimitive(largeCoverUrl.orEmpty()))
            put("tags", kotlinx.serialization.json.buildJsonArray { })
            put(
                "state",
                stateName?.takeIf { it.isNotBlank() }?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                    ?: kotlinx.serialization.json.JsonNull
            )
            put("author", kotlinx.serialization.json.JsonPrimitive(authors.firstOrNull().orEmpty()))
            put("source", kotlinx.serialization.json.JsonPrimitive(sourceName.substringAfter("plugin.jar:")))
            put("nsfw", kotlinx.serialization.json.JsonPrimitive(isNsfw))
        }
    @Synchronized
    fun mergeAndBuildKotatsuSyncFavouritesPayload(remoteRoot: JsonObject): JsonObject {
        val remoteCategories = remoteRoot["categories"]?.jsonArray.orEmpty()
        val remoteFavourites = remoteRoot["favourites"]?.jsonArray.orEmpty()

        val maxAllowedTs = minOf(System.currentTimeMillis(), 1777207068871L)
        fun clampTs(ts: Long): Long = if (ts <= 0L) 0L else minOf(ts, maxAllowedTs)

        val remoteMangaJsonById = LinkedHashMap<Long, JsonObject>()
        val remoteCategoryJsonById = LinkedHashMap<Long, JsonObject>()

        // 1. Merge Categories with unique numeric IDs
        val categoriesById = LinkedHashMap<String, FavoriteCategory>()
        val deletedCatIds = currentData.settings.deletedCategoryIds.toMutableMap()

        for (el in remoteCategories) {
            val obj = el.jsonObject
            val numId = obj["category_id"]?.jsonPrimitive?.longOrNull ?: continue
            remoteCategoryJsonById[numId] = obj
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: continue
            val deletedAt = obj["deleted_at"]?.jsonPrimitive?.longOrNull ?: 0L
            val desktopId = "sync_$numId"

            if (deletedAt > 0L) {
                categoriesById.remove(desktopId)
                deletedCatIds[numId] = deletedAt
            } else if (numId !in deletedCatIds) {
                val order = obj["sort_key"]?.jsonPrimitive?.intOrNull ?: categoriesById.size
                categoriesById[desktopId] = FavoriteCategory(
                    id = desktopId,
                    name = title,
                    order = order
                )
            }
        }

        // Keep only non-default custom desktop categories if remote categories exist
        currentData.categories.forEach { localCat ->
            if (localCat.id.startsWith("sync_")) {
                if (localCat.id in categoriesById) categoriesById[localCat.id] = localCat
            } else if (remoteCategories.isEmpty() || localCat.name.lowercase() !in setOf("reading", "default")) {
                categoriesById[localCat.id] = localCat
            }
        }

        if (categoriesById.isEmpty()) {
            categoriesById["sync_1"] = FavoriteCategory(id = "sync_1", name = "Default", order = 0)
        }


        val usedNumIds = categoriesById.keys.mapNotNull { it.removePrefix("sync_").toLongOrNull() }.toMutableSet()
        var nextFreeCatId = (usedNumIds.maxOrNull() ?: 0L) + 1L
        val desktopToNumericCatId = LinkedHashMap<String, Long>()
        categoriesById.values.forEach { cat ->
            val parsed = cat.id.removePrefix("sync_").toLongOrNull()
            if (parsed != null) {
                desktopToNumericCatId[cat.id] = parsed
            } else {
                val assigned = nextFreeCatId++
                usedNumIds.add(assigned)
                desktopToNumericCatId[cat.id] = assigned
            }
        }

        // 2. Merge Favorites
        val favsByMangaId = LinkedHashMap<Long, SavedManga>()
        currentData.favorites.forEach { favsByMangaId[it.id] = it }
        val deletedFavs = currentData.settings.deletedFavoriteIds.toMutableMap()

        for (el in remoteFavourites) {
            val obj = el.jsonObject
            val mangaObj = obj["manga"]?.jsonObject ?: continue
            val parsedManga = parseAndroidMangaObject(mangaObj) ?: continue
            remoteMangaJsonById[parsedManga.id] = mangaObj

            val catNumId = obj["category_id"]?.jsonPrimitive?.longOrNull ?: 1L
            val createdAt = obj["created_at"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
            val deletedAt = obj["deleted_at"]?.jsonPrimitive?.longOrNull ?: 0L
            val desktopCatId = "sync_$catNumId"

            if (deletedAt > 0L) {
                val localFav = favsByMangaId[parsedManga.id]
                if (localFav != null && deletedAt >= localFav.addedAt) {
                    favsByMangaId.remove(parsedManga.id)
                    deletedFavs[parsedManga.id] = deletedAt
                }
            } else {
                val localDeletedAt = deletedFavs[parsedManga.id] ?: 0L
                if (createdAt > localDeletedAt) {
                    deletedFavs.remove(parsedManga.id)
                    val existing = favsByMangaId[parsedManga.id]
                    favsByMangaId[parsedManga.id] = (existing ?: parsedManga.copy(addedAt = createdAt)).copy(
                        categoryIds = (existing?.categoryIds.orEmpty()) + desktopCatId
                    )
                }
            }
        }

        currentData = currentData.copy(
            categories = categoriesById.values.toList(),
            favorites = favsByMangaId.values.toList(),
            settings = currentData.settings.copy(
                deletedFavoriteIds = deletedFavs,
                deletedCategoryIds = deletedCatIds
            )
        )
        saveToDisk()

        // 3. Build payload matching sync.kotatsuredo.app FavouritesPackage 1-to-1
        val defaultCatNumId = desktopToNumericCatId.values.firstOrNull() ?: 1L

        val outCategories = kotlinx.serialization.json.buildJsonArray {
            categoriesById.values.forEach { cat ->
                val numId = desktopToNumericCatId[cat.id] ?: defaultCatNumId
                val existingRemote = remoteCategoryJsonById[numId]
                if (existingRemote != null) {
                    add(existingRemote)
                } else {
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("category_id", kotlinx.serialization.json.JsonPrimitive(numId))
                        put("created_at", kotlinx.serialization.json.JsonPrimitive(maxAllowedTs))
                        put("sort_key", kotlinx.serialization.json.JsonPrimitive(cat.order))
                        put("track", kotlinx.serialization.json.JsonPrimitive(true))
                        put("title", kotlinx.serialization.json.JsonPrimitive(cat.name))
                        put("order", kotlinx.serialization.json.JsonPrimitive("NEWEST"))
                        put("deleted_at", kotlinx.serialization.json.JsonPrimitive(0L))
                        put("show_in_lib", kotlinx.serialization.json.JsonPrimitive(true))
                    })
                }
            }
        }

        val remoteCatIdsByMangaId = LinkedHashMap<Long, MutableSet<Long>>()
        for (el in remoteFavourites) {
            val obj = el.jsonObject
            val mid = obj["manga_id"]?.jsonPrimitive?.longOrNull ?: continue
            val cid = obj["category_id"]?.jsonPrimitive?.longOrNull ?: continue
            remoteCatIdsByMangaId.getOrPut(mid) { LinkedHashSet() }.add(cid)
        }

        val addedPairs = HashSet<Pair<Long, Long>>()
        val outFavourites = kotlinx.serialization.json.buildJsonArray {
            favsByMangaId.values.forEach { fav ->
                val targetCatIds = remoteCatIdsByMangaId[fav.id]?.toList()?.ifEmpty { null }
                    ?: fav.categoryIds
                        .mapNotNull { desktopToNumericCatId[it] ?: it.removePrefix("sync_").toLongOrNull() }
                        .distinct()
                        .ifEmpty { listOf(defaultCatNumId) }

                targetCatIds.forEach { catNum ->
                    if (!addedPairs.add(fav.id to catNum)) return@forEach
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("manga_id", kotlinx.serialization.json.JsonPrimitive(fav.id))
                        val rawMangaJson = remoteMangaJsonById[fav.id] ?: fav.toSyncMangaJson()
                        put("manga", sanitizeSyncMangaJson(rawMangaJson))
                        put("category_id", kotlinx.serialization.json.JsonPrimitive(catNum))
                        put("sort_key", kotlinx.serialization.json.JsonPrimitive(0))
                        put("pinned", kotlinx.serialization.json.JsonPrimitive(false))
                        put("created_at", kotlinx.serialization.json.JsonPrimitive(clampTs(fav.addedAt)))
                        put("deleted_at", kotlinx.serialization.json.JsonPrimitive(0L))
                    })
                }
            }
            deletedFavs.forEach { (deletedId, delTime) ->
                if (!addedPairs.add(deletedId to defaultCatNumId)) return@forEach
                val stub = SavedManga(id = deletedId, title = "", url = "", publicUrl = "", sourceName = "MANGADEX")
                add(kotlinx.serialization.json.buildJsonObject {
                    put("manga_id", kotlinx.serialization.json.JsonPrimitive(deletedId))
                    put("manga", remoteMangaJsonById[deletedId] ?: stub.toSyncMangaJson())
                    put("category_id", kotlinx.serialization.json.JsonPrimitive(defaultCatNumId))
                    put("sort_key", kotlinx.serialization.json.JsonPrimitive(0))
                    put("pinned", kotlinx.serialization.json.JsonPrimitive(false))
                    put("created_at", kotlinx.serialization.json.JsonPrimitive(0L))
                    put("deleted_at", kotlinx.serialization.json.JsonPrimitive(delTime))
                })
            }
        }

        return kotlinx.serialization.json.buildJsonObject {
            put("categories", outCategories)
            put("favourites", outFavourites)
            put("timestamp", System.currentTimeMillis())
        }
    }

    @Synchronized
    fun mergeAndBuildKotatsuSyncHistoryPayload(remoteRoot: JsonObject): JsonObject {
        val remoteHistory = remoteRoot["history"]?.jsonArray.orEmpty()
        val remoteMangaJsonById = LinkedHashMap<Long, JsonObject>()
        val historyByMangaId = LinkedHashMap<Long, ReadingHistoryEntry>()
        currentData.history.forEach { historyByMangaId[it.manga.id] = it }
        val deletedHist = currentData.settings.deletedHistoryIds.toMutableMap()
        for (el in remoteHistory) {
            val obj = el.jsonObject
            val mangaObj = obj["manga"]?.jsonObject ?: continue
            val parsedManga = parseAndroidMangaObject(mangaObj) ?: continue
            remoteMangaJsonById[parsedManga.id] = mangaObj
            val chapterId = obj["chapter_id"]?.jsonPrimitive?.longOrNull ?: 0L
            val page = obj["page"]?.jsonPrimitive?.intOrNull ?: 0
            val updatedAt = obj["updated_at"]?.jsonPrimitive?.longOrNull ?: 0L
            val deletedAt = obj["deleted_at"]?.jsonPrimitive?.longOrNull ?: 0L
            if (deletedAt > 0L) {
                val localEntry = historyByMangaId[parsedManga.id]
                if (localEntry != null && deletedAt >= localEntry.updatedAt) {
                    historyByMangaId.remove(parsedManga.id)
                    deletedHist[parsedManga.id] = deletedAt
                }
            } else {
                val localDeletedAt = deletedHist[parsedManga.id] ?: 0L
                if (updatedAt > localDeletedAt) {
                    deletedHist.remove(parsedManga.id)
                    val local = historyByMangaId[parsedManga.id]
                    if (local == null || updatedAt > local.updatedAt) {
                        val combinedRead = (local?.readChapterIds.orEmpty()) +
                                (if (chapterId != 0L) setOf(chapterId) else emptySet())
                        historyByMangaId[parsedManga.id] = ReadingHistoryEntry(
                            manga = local?.manga ?: parsedManga,
                            lastChapterId = if (chapterId != 0L) chapterId else (local?.lastChapterId ?: 0L),
                            lastChapterTitle = local?.takeIf { it.lastChapterId == chapterId }?.lastChapterTitle
                                ?: "Chapter (Synced)",
                            lastChapterNumber = local?.takeIf { it.lastChapterId == chapterId }?.lastChapterNumber ?: 0f,
                            lastPageIndex = page,
                            readChapterIds = combinedRead,
                            updatedAt = updatedAt
                        )
                    }
                }
            }
        }
        currentData = currentData.copy(
            history = historyByMangaId.values.sortedByDescending { it.updatedAt },
            settings = currentData.settings.copy(deletedHistoryIds = deletedHist)
        )
        saveToDisk()
        // Also covers chapters read on the phone
        currentData.history.forEach { clearBadgeIfLatestRead(it.manga.id, it.lastChapterId) }
        val sampleHistObj = remoteHistory.firstOrNull()?.jsonObject
        val outHistory = kotlinx.serialization.json.buildJsonArray {
            historyByMangaId.values.forEach { entry ->
                add(kotlinx.serialization.json.buildJsonObject {
                    put("manga_id", kotlinx.serialization.json.JsonPrimitive(entry.manga.id))
                    val rawMangaJson = remoteMangaJsonById[entry.manga.id] ?: entry.manga.toSyncMangaJson()
                    put("manga", sanitizeSyncMangaJson(rawMangaJson))
                    put("created_at", kotlinx.serialization.json.JsonPrimitive(entry.manga.addedAt))
                    put("updated_at", kotlinx.serialization.json.JsonPrimitive(entry.updatedAt))
                    put("chapter_id", kotlinx.serialization.json.JsonPrimitive(entry.lastChapterId))
                    put("page", kotlinx.serialization.json.JsonPrimitive(entry.lastPageIndex))
                    put("scroll", kotlinx.serialization.json.JsonPrimitive(0))
                    put("percent", kotlinx.serialization.json.JsonPrimitive(0f))
                    if (sampleHistObj == null || "chapters" in sampleHistObj) {
                        put("chapters", kotlinx.serialization.json.JsonPrimitive(entry.readChapterIds.size))
                    }
                    put("deleted_at", kotlinx.serialization.json.JsonPrimitive(0L))
                })
            }
        }
        return kotlinx.serialization.json.buildJsonObject {
            put("history", outHistory)
            put("timestamp", System.currentTimeMillis())
        }
    }

    private fun sanitizeSyncMangaJson(obj: JsonObject): JsonObject =
        kotlinx.serialization.json.buildJsonObject {
            put("manga_id", obj["manga_id"] ?: kotlinx.serialization.json.JsonPrimitive(0L))
            put("title", kotlinx.serialization.json.JsonPrimitive(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("alt_title", kotlinx.serialization.json.JsonPrimitive(obj["alt_title"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("url", kotlinx.serialization.json.JsonPrimitive(obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("public_url", kotlinx.serialization.json.JsonPrimitive(obj["public_url"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("rating", obj["rating"] ?: kotlinx.serialization.json.JsonPrimitive(-1f))
            put("content_rating", obj["content_rating"] ?: kotlinx.serialization.json.JsonNull)
            put("cover_url", kotlinx.serialization.json.JsonPrimitive(obj["cover_url"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("large_cover_url", kotlinx.serialization.json.JsonPrimitive(obj["large_cover_url"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put("tags", obj["tags"] ?: kotlinx.serialization.json.buildJsonArray { })
            put("state", obj["state"] ?: kotlinx.serialization.json.JsonNull)
            put("author", kotlinx.serialization.json.JsonPrimitive(obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty()))
            put(
                "source",
                kotlinx.serialization.json.JsonPrimitive(
                    obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty().substringAfter("plugin.jar:")
                )
            )
            put("nsfw", obj["nsfw"] ?: kotlinx.serialization.json.JsonPrimitive(false))
        }

    // --- Page Bookmarks ---

    @Synchronized
    fun getBookmarks(): List<PageBookmark> =
        currentData.bookmarks.sortedByDescending { it.createdAt }

    @Synchronized
    fun isPageBookmarked(mangaId: Long, chapterId: Long, pageIndex: Int): Boolean =
        currentData.bookmarks.any {
            it.mangaId == mangaId && it.chapterId == chapterId && it.pageIndex == pageIndex
        }

    @OptIn(DirectParsersAccess::class)
    @Synchronized
    fun toggleBookmark(
        manga: Manga,
        source: MangaParserSource,
        chapter: MangaChapter,
        pageIndex: Int,
        note: String = ""
    ): Boolean {
        val existing = currentData.bookmarks.find {
            it.mangaId == manga.id && it.chapterId == chapter.id && it.pageIndex == pageIndex
        }
        return if (existing != null) {
            currentData = currentData.copy(
                bookmarks = currentData.bookmarks.filterNot { it.id == existing.id }
            )
            saveToDisk()
            false
        } else {
            val id = "${manga.id}_${chapter.id}_$pageIndex"
            val chLabel = chapter.title?.takeIf { it.isNotBlank() }
                ?: if (chapter.number > 0f) "Chapter ${chapter.number}" else "Chapter"
            val entry = PageBookmark(
                id = id,
                mangaId = manga.id,
                mangaTitle = manga.title,
                coverUrl = manga.coverUrl,
                publicUrl = manga.publicUrl,
                sourceName = source.name,
                chapterId = chapter.id,
                chapterTitle = chLabel,
                chapterNumber = chapter.number,
                pageIndex = pageIndex,
                note = note
            )
            currentData = currentData.copy(
                bookmarks = listOf(entry) + currentData.bookmarks.filterNot { it.id == id }
            )
            saveToDisk()
            true
        }
    }

    @Synchronized
    fun removeBookmark(bookmarkId: String) {
        currentData = currentData.copy(
            bookmarks = currentData.bookmarks.filterNot { it.id == bookmarkId }
        )
        saveToDisk()
    }

    // --- Download History & Persisted Queue ---

    @Synchronized
    fun getDownloadHistory(): List<DownloadHistoryEntry> =
        currentData.downloadHistory.sortedByDescending { it.completedAt }

    @Synchronized
    fun recordDownloadHistory(entry: DownloadHistoryEntry) {
        currentData = currentData.copy(
            downloadHistory = (listOf(entry) + currentData.downloadHistory).take(200)
        )
        saveToDisk()
    }

    @Synchronized
    fun clearDownloadHistory() {
        currentData = currentData.copy(downloadHistory = emptyList())
        saveToDisk()
    }

    @Synchronized
    fun getPersistedDownloads(): List<PersistedDownloadTask> =
        currentData.persistedDownloads

    @Synchronized
    fun savePersistedDownloads(tasks: List<PersistedDownloadTask>) {
        currentData = currentData.copy(persistedDownloads = tasks)
        saveToDisk()
    }

    @Synchronized
    fun resetSettingsToDefaults(): AppSettings {
        val defaults = AppSettings()
        currentData = currentData.copy(settings = defaults)
        saveToDisk()
        return defaults
    }
}


