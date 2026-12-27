package com.kishore.kotatsu

import org.koitharu.kotatsu.parsers.DirectParsersAccess
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaParserSource

/** Picks a reader mode from the title's tags, then the source type. Null if neither tells. */
@OptIn(DirectParsersAccess::class)
internal fun detectReaderModeName(manga: Manga, source: MangaParserSource): String? {
    val tags = manga.tags.map { it.title.lowercase().replace("-", " ").trim() }
    val strip = setOf("webtoon", "webtoons", "long strip", "manhwa", "manhua")
    return when {
        tags.any { it in strip } -> ReaderMode.WEBTOON.name
        tags.any { it == "manga" } -> ReaderMode.SINGLE.name
        source.contentType.name in setOf("MANHWA", "MANHUA") -> ReaderMode.WEBTOON.name
        source.contentType.name == "MANGA" -> ReaderMode.SINGLE.name
        else -> null
    }
}
