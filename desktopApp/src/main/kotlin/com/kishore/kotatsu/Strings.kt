package com.kishore.kotatsu

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

internal enum class AppLanguage(val label: String) {
    ENGLISH("English"),
    TAMIL("தமிழ்")
}

internal val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

// The English text is the key; anything missing falls back to English
private val tamil = mapOf(
    "More languages such as Russian and Indonesian are coming soon." to "ரஷ்யன், இந்தோனேசியன் போன்ற மேலும் பல மொழிகள் விரைவில் வரும்.",
    "All Sources" to "அனைத்து மூலங்கள்",
    "Assign Categories" to "வகைகளை ஒதுக்கு",
    "Cancel" to "ரத்து செய்",
    "Category Name (e.g. Reading, Completed)" to "வகையின் பெயர் (எ.கா. படிப்பவை, முடித்தவை)",
    "Chapter Updates" to "அத்தியாயப் புதுப்பிப்புகள்",
    "Check for Feeds" to "புதியவற்றைத் தேடு",
    "Check for Updates" to "புதுப்பிப்புகளைச் சரிபார்",
    "Clear All Updates" to "அனைத்துப் புதுப்பிப்புகளையும் அழி",
    "Clear All" to "அனைத்தையும் அழி",
    "Clear Entire History?" to "முழு வரலாற்றையும் அழிக்கவா?",
    "Clear NEW Badge" to "புதியது குறியை நீக்கு",
    "Continue Reading" to "தொடர்ந்து படி",
    "Continue" to "தொடர்",
    "Create Favorites Category" to "விருப்ப வகையை உருவாக்கு",
    "Create" to "உருவாக்கு",
    "Customize Home Dashboard" to "முகப்புப் பக்கத்தை மாற்றியமை",
    "Customize" to "மாற்றியமை",
    "Dismiss" to "மூடு",
    "Done" to "முடிந்தது",
    "Loading popular titles..." to "பிரபலமானவை ஏற்றப்படுகின்றன...",
    "Mark All Read / Clear Badge" to "அனைத்தையும் படித்ததாகக் குறி",
    "New Category" to "புதிய வகை",
    "No new chapter updates yet" to "புதிய அத்தியாயங்கள் இன்னும் இல்லை",
    "Open Manga" to "மங்காவைத் திற",
    "Popular Manga" to "பிரபல மங்கா",
    "Reading History" to "படித்த வரலாறு",
    "Reading Statistics" to "படிப்புப் புள்ளிவிவரங்கள்",
    "Remove from Favorites" to "விருப்பங்களிலிருந்து நீக்கு",
    "Remove from History" to "வரலாற்றிலிருந்து நீக்கு",
    "Reset Read Chapters" to "படித்த அத்தியாயங்களை மீட்டமை",
    "Save manga" to "மங்காவைச் சேமி",
    "Save" to "சேமி",
    "Search history by title, chapter, or source..." to "தலைப்பு, அத்தியாயம் அல்லது மூலத்தைக் கொண்டு வரலாற்றில் தேடு...",
    "See all" to "அனைத்தையும் காண்",
    "Select All" to "அனைத்தையும் தேர்ந்தெடு",
    "The whole manga" to "முழு மங்கா",
    "Undo" to "செயல்தவிர்",
    "View Cover Image" to "அட்டைப்படத்தைக் காண்",
    "View Details" to "விவரங்களைக் காண்",
    "Welcome back" to "மீண்டும் வருக",
    "Theme & Visuals" to "தோற்றம்",
    "App theme" to "செயலியின் தீம்",
    "Custom theme studio" to "தனிப்பயன் தீம்",
    "Animations" to "அசைவூட்டங்கள்",
    "Falling snow overlay" to "பனிப்பொழிவு விளைவு",
    "Smooth mouse-wheel scrolling" to "மென்மையான சுட்டி உருட்டல்",
    "Hide NSFW / adult content" to "வயதுவந்தோர் உள்ளடக்கத்தை மறை",
    "Translate" to "மொழிபெயர்",
    "Selected area" to "தேர்ந்தெடுத்த பகுதி",
    "Drag a box around a speech bubble. Press Esc to cancel." to "உரையாடல் குமிழைச் சுற்றி ஒரு பெட்டியை வரையவும். ரத்து செய்ய Esc அழுத்தவும்.",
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

// Compose state, so screens redraw when the language changes; usable outside composables too
internal var currentLanguage by mutableStateOf(AppLanguage.ENGLISH)

internal fun t(text: String): String = tr(text, currentLanguage)
