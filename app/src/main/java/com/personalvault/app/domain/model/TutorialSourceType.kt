package com.personalvault.app.domain.model

import java.net.URI

/**
 * Source platform label for saved tutorial/reference links.
 */
enum class TutorialSourceType(val displayLabel: String) {
    YOUTUBE("YouTube"),
    TIKTOK("TikTok"),
    FACEBOOK("Facebook"),
    WEB("Web"),
    OTHER("Lainnya");

    companion object {
        fun inferFromUrl(url: String): TutorialSourceType {
            val host = runCatching { URI(url.trim()).host?.lowercase().orEmpty() }.getOrDefault("")
            return when {
                host == "youtu.be" || host.endsWith("youtube.com") -> YOUTUBE
                host.endsWith("tiktok.com") -> TIKTOK
                host == "fb.watch" || host.endsWith("facebook.com") || host.endsWith("fb.com") -> FACEBOOK
                host.isNotBlank() -> WEB
                else -> OTHER
            }
        }
    }
}
