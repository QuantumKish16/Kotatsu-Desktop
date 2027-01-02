package com.kishore.kotatsu

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koitharu.kotatsu.parsers.DirectParsersAccess

/** Scheduled new-chapter check. Needs no window, so it also works when the app starts hidden. */
object BackgroundUpdateChecker {
    // Stops the hidden-start loop and the open window from scanning at the same time
    private val mutex = Mutex()

    /** Returns a summary when new chapters were found, otherwise null. */
    @OptIn(DirectParsersAccess::class)
    suspend fun runIfDue(userStore: UserDataStore, service: MangaService): String? = mutex.withLock {
        val settings = userStore.getSettings()
        val intervalMillis = settings.updateCheckIntervalHours.coerceAtLeast(1) * 3_600_000L
        if (!settings.autoCheckUpdatesEnabled ||
            System.currentTimeMillis() - settings.lastAutoUpdateCheckMillis < intervalMillis
        ) return@withLock null

        val targets = userStore.getWatchedTitlesForUpdateCheck(settings.notifyAllTitles)
        val updatedTitles = mutableListOf<String>()
        var totalNew = 0
        var checked = 0

        service.checkFavoritesForUpdates(targets).collect { result ->
            checked++
            val chapters = result.freshDetails.chapters.orEmpty()
            val newlyDetected = userStore.updateCachedDetails(
                manga = result.freshDetails,
                source = result.source,
                freshChapters = chapters,
                isBackgroundUpdateCheck = true
            )
            val saved = result.savedManga
            val baseline = saved.lastCheckedChapterCount
            val countDiff = if (baseline > 0) (chapters.size - baseline).coerceAtLeast(0) else 0
            val diff = maxOf(newlyDetected, countDiff)
            if (diff > 0) {
                userStore.updateFavoriteNewChapterCount(saved.id, saved.newChaptersCount + diff, chapters.size)
                userStore.recordUpdateFeedItem(
                    manga = saved,
                    newChaptersCount = diff,
                    latestChapterTitle = chapters.lastOrNull()?.title.orEmpty()
                )
                updatedTitles.add("${saved.title} (+$diff)")
                totalNew += diff
            } else if (chapters.isNotEmpty() && baseline == 0) {
                userStore.updateFavoriteNewChapterCount(saved.id, saved.newChaptersCount, chapters.size)
            }
        }

        // Nothing answered (e.g. Wi-Fi not up yet after boot): leave the check due so it retries
        if (checked == 0) return@withLock null
        userStore.updateSettings(userStore.getSettings().copy(lastAutoUpdateCheckMillis = System.currentTimeMillis()))
        if (totalNew == 0) return@withLock null

        val summary = if (updatedTitles.size == 1) {
            "${updatedTitles.first()} is now available!"
        } else {
            "$totalNew new chapters across ${updatedTitles.size} manga: ${updatedTitles.take(3).joinToString(", ")}"
        }
        if (settings.notifyOnNewChapters) {
            DesktopNotifier.notifyNewChapters("New Manga Chapters Available", summary)
        }
        summary
    }
}
