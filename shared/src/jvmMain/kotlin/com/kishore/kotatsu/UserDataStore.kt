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
    val lastAutoUpdateCheckMillis: Long = 0L,
    val checkAppUpdatesOnStartup: Boolean = true,
    val skippedAppVersion: String = "",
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
)



@Serializable
data class PerMangaReaderSettings(
    val readerModeName: String = "SINGLE",
    val isRightToLeft: Boolean = false,
    val webtoonWidthPercent: Float = 0.75f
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


class UserDataStore {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Active save file stored in C:\Users\<YourName>\.kotatsu-desktop\userdata.json
    private val appDir = File(System.getProperty("user.home"), ".kotatsu-desktop").apply { mkdirs() }
    private val dataFile = File(appDir, "userdata.json")

    private var currentData: KotatsuBackupData = loadFromDisk()

    fun getSettings(): AppSettings = currentData.settings

    fun updateSettings(newSettings: AppSettings) {
        currentData = currentData.copy(settings = newSettings)
        saveToDisk()
    }

    fun clearHistory() {
        currentData = currentData.copy(history = emptyList())
        saveToDisk()
    }

    fun getStoragePath(): String = dataFile.absolutePath

    private fun loadFromDisk(): KotatsuBackupData {
        if (!dataFile.exists()) return KotatsuBackupData()
        return runCatching {
            json.decodeFromString<KotatsuBackupData>(dataFile.readText())
        }.getOrDefault(KotatsuBackupData())
    }

    private fun saveToDisk() {
        runCatching {
            dataFile.writeText(json.encodeToString(currentData))
        }.onFailure { it.printStackTrace() }
    }

    fun getFavorites(): List<SavedManga> = currentData.favorites.sortedByDescending { it.addedAt }

    fun getHistory(): List<ReadingHistoryEntry> = currentData.history.sortedByDescending { it.updatedAt }

    fun isFavorite(mangaId: Long): Boolean = currentData.favorites.any { it.id == mangaId }

    fun getHistoryForManga(mangaId: Long): ReadingHistoryEntry? =
        currentData.history.find { it.manga.id == mangaId }

    fun getPerMangaReaderSettings(mangaId: Long): PerMangaReaderSettings? =
        currentData.perMangaReaderSettings[mangaId]

    fun savePerMangaReaderSettings(mangaId: Long, prefs: PerMangaReaderSettings) {
        currentData = currentData.copy(
            perMangaReaderSettings = currentData.perMangaReaderSettings + (mangaId to prefs)
        )
        saveToDisk()
    }

    @OptIn(DirectParsersAccess::class)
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
        currentData = currentData.copy(history = listOf(newEntry) + otherEntries)
        saveToDisk()
    }




    // --- BACKUP & RESTORE ---

    fun exportBackupTo(targetFile: File) {
        val exportPayload = currentData.copy(exportedAt = System.currentTimeMillis())
        targetFile.writeText(json.encodeToString(exportPayload))
    }

    // Restores & merges a backup JSON file without losing existing newer progress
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

        currentData = currentData.copy(
            cachedDetails = currentData.cachedDetails + (manga.id to newRecord)
        )
        saveToDisk()
        return newlyFoundCount
    }

    fun removeFavorite(mangaId: Long) {
        currentData = currentData.copy(
            favorites = currentData.favorites.filterNot { it.id == mangaId }
        )
        saveToDisk()
    }

    fun removeFromHistory(mangaId: Long) {
        currentData = currentData.copy(
            history = currentData.history.filterNot { it.manga.id == mangaId }
        )
        saveToDisk()
    }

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
        val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return null
        val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return null
        val publicUrl = obj["public_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["publicUrl"]?.jsonPrimitive?.contentOrNull
            ?: url
        val coverUrl = obj["cover_url"]?.jsonPrimitive?.contentOrNull
            ?: obj["coverUrl"]?.jsonPrimitive?.contentOrNull
        val sourceName = obj["source"]?.jsonPrimitive?.contentOrNull ?: return null
        val author = obj["author"]?.jsonPrimitive?.contentOrNull
        val isNsfw = obj["nsfw"]?.jsonPrimitive?.booleanOrNull
            ?: (obj["content_rating"]?.jsonPrimitive?.contentOrNull == "ADULT")

        return SavedManga(
            id = id,
            title = title,
            url = url,
            publicUrl = publicUrl,
            coverUrl = coverUrl,
            sourceName = sourceName,
            authors = listOfNotNull(author).filter { it.isNotBlank() }.toSet(),
            isNsfw = isNsfw
        )
    }

    /**
     * Imports favorites and reading history from an official Android Kotatsu `.bk.zip` backup file,
     * merging them safely with existing desktop data.
     */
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

    fun saveTrackedBinding(mangaId: Long, binding: TrackedMangaBinding) {
        val existing = currentData.trackedManga[mangaId].orEmpty()
            .filterNot { it.trackerId == binding.trackerId }
        currentData = currentData.copy(
            trackedManga = currentData.trackedManga + (mangaId to (existing + binding))
        )
        saveToDisk()
    }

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

    fun getCategories(): List<FavoriteCategory> = currentData.categories.sortedBy { it.order }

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

    fun deleteCategory(categoryId: String) {
        currentData = currentData.copy(
            categories = currentData.categories.filterNot { it.id == categoryId },
            favorites = currentData.favorites.map { fav ->
                fav.copy(categoryIds = fav.categoryIds - categoryId)
            }
        )
        saveToDisk()
    }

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

    fun removeUpdateFeedItem(mangaId: Long) {
        currentData = currentData.copy(
            updateFeed = currentData.updateFeed.filterNot { it.mangaId == mangaId }
        )
        saveToDisk()
    }

    fun clearAllUpdateFeed() {
        currentData = currentData.copy(
            updateFeed = emptyList(),
            favorites = currentData.favorites.map { it.copy(newChaptersCount = 0) },
            cachedDetails = currentData.cachedDetails.mapValues { (_, d) -> d.copy(newChaptersCount = 0) }
        )
        saveToDisk()
    }

}
