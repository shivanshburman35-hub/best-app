package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CreatorCategory(val displayName: String, val shortLabel: String) {
    VLOGGER("Vloggers", "Vlogger"),
    FUNNY_REELS("Funny Reels", "Funny Reels"),
    COMEDY_SKITS("Comedy & Skits", "Comedy"),
    FOOD_TRAVEL("Food & Travel", "Food & Travel"),
    TECH_GAMING("Tech & Gaming", "Tech & Gaming"),
    MUSIC_DANCE("Music & Dance", "Music & Dance"),
    LIFESTYLE("Lifestyle", "Lifestyle");

    companion object {
        fun fromRaw(raw: String?): CreatorCategory {
            if (raw.isNullOrBlank()) return VLOGGER
            return entries.firstOrNull { it.name == raw } ?: VLOGGER
        }
    }
}

enum class SocialPlatform(val label: String) {
    YOUTUBE("YouTube"),
    INSTAGRAM("Instagram"),
    FACEBOOK("Facebook"),
    X("X / Twitter"),
    OTHER("Website / Link")
}

data class SocialLink(
    val platform: SocialPlatform,
    val url: String
)

@Keep
@IgnoreExtraProperties
data class Creator(
    @DocumentId val id: String = "",
    val submittedBy: String = "",
    val submittedByName: String = "",
    val visibility: String = "public",
    val name: String = "",
    val handle: String = "",
    val category: String = CreatorCategory.VLOGGER.name,
    val area: String = "",
    val city: String = "",
    val state: String = "",
    val pincode: String = "",
    val bio: String = "",
    val youtubeUrl: String = "",
    val instagramUrl: String = "",
    val facebookUrl: String = "",
    val xUrl: String = "",
    val otherUrl: String = "",
    val searchKeywords: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): CreatorCategory = CreatorCategory.fromRaw(category)

    fun locationLabel(): String = buildList {
        if (area.isNotBlank()) add(area.trim())
        if (city.isNotBlank() && !city.equals(area, ignoreCase = true)) add(city.trim())
        if (state.isNotBlank() && !state.equals(city, ignoreCase = true)) add(state.trim())
    }.joinToString(", ")

    fun availableLinks(): List<SocialLink> = buildList {
        if (youtubeUrl.startsWith("https://")) add(SocialLink(SocialPlatform.YOUTUBE, youtubeUrl))
        if (instagramUrl.startsWith("https://")) add(SocialLink(SocialPlatform.INSTAGRAM, instagramUrl))
        if (facebookUrl.startsWith("https://")) add(SocialLink(SocialPlatform.FACEBOOK, facebookUrl))
        if (xUrl.startsWith("https://")) add(SocialLink(SocialPlatform.X, xUrl))
        if (otherUrl.startsWith("https://")) add(SocialLink(SocialPlatform.OTHER, otherUrl))
    }

    fun matchesSearch(query: String, categoryFilter: CreatorCategory?): Boolean {
        if (categoryFilter != null && resolvedCategory() != categoryFilter) return false
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return true
        val terms = trimmed.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
        val searchableBlob = listOf(area, city, state, pincode, name, handle, bio)
            .joinToString(" ")
            .lowercase()
        return terms.all { term ->
            searchableBlob.contains(term) || searchKeywords.any { it.contains(term) }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class SavedCreator(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val area: String = "",
    val city: String = "",
    val category: String = CreatorCategory.VLOGGER.name,
    @ServerTimestamp val savedAt: Timestamp? = null
) {
    fun resolvedCategory(): CreatorCategory = CreatorCategory.fromRaw(category)
}

data class CreatorDraft(
    val name: String = "",
    val handle: String = "",
    val category: CreatorCategory = CreatorCategory.FUNNY_REELS,
    val area: String = "",
    val city: String = "",
    val state: String = "",
    val pincode: String = "",
    val bio: String = "",
    val youtubeInput: String = "",
    val instagramInput: String = "",
    val facebookInput: String = "",
    val xInput: String = "",
    val otherInput: String = ""
)

object SocialUrlNormalizer {
    fun normalize(platform: SocialPlatform, rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return "https://" + trimmed.substring(8)
        }
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            return "https://" + trimmed.substring(7)
        }
        if (trimmed.contains(".") && !trimmed.startsWith("@")) {
            return "https://$trimmed"
        }
        val cleanHandle = trimmed.removePrefix("@").trim('/')
        if (cleanHandle.isEmpty()) return ""
        return when (platform) {
            SocialPlatform.YOUTUBE -> "https://youtube.com/@$cleanHandle"
            SocialPlatform.INSTAGRAM -> "https://instagram.com/$cleanHandle"
            SocialPlatform.FACEBOOK -> "https://facebook.com/$cleanHandle"
            SocialPlatform.X -> "https://x.com/$cleanHandle"
            SocialPlatform.OTHER -> "https://$cleanHandle"
        }
    }

    fun buildSearchKeywords(
        name: String,
        handle: String,
        area: String,
        city: String,
        state: String,
        pincode: String
    ): List<String> {
        val fullFields = listOf(area, city, state, pincode, name, handle)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        val splitTokens = fullFields
            .flatMap { it.split(Regex("[\\s,@./_-]+")) }
            .map { it.trim() }
            .filter { it.length >= 2 }
        return (fullFields + splitTokens)
            .distinct()
            .take(25)
            .ifEmpty { listOf("local") }
    }
}
