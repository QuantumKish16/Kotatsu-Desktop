package com.kishore.kotatsu

import androidx.compose.runtime.staticCompositionLocalOf

internal enum class AppLanguage(val label: String) {
    ENGLISH("English"),
    TAMIL("தமிழ்")
}

internal val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

// The English text is the key; anything missing falls back to English
private val tamil = mapOf(
    "Home" to "முகப்பு",
    "Browse" to "உலாவு",
    "Sources" to "மூலங்கள்",
    "Library" to "நூலகம்",
    "Categories" to "வகைகள்",
    "Updates" to "புதுப்பிப்புகள்",
    "Downloads" to "பதிவிறக்கங்கள்",
    "History" to "வரலாறு",
    "Bookmarks" to "புத்தகக்குறிகள்",
    "Trackers" to "கண்காணிப்பிகள்",
    "Statistics" to "புள்ளிவிவரங்கள்",
    "Settings" to "அமைப்புகள்",
    "App language" to "செயலி மொழி"
)

internal fun tr(text: String, language: AppLanguage): String =
    if (language == AppLanguage.TAMIL) tamil[text] ?: text else text
