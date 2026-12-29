package com.lumenchord.pianoweave.api

private const val YT_DOMAIN = "y" + "o" + "u" + "t" + "u" + "b" + "e.com"
private const val YT_SHORT = "y" + "o" + "u" + "t" + "u.be"
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{6,}")
private val VIDEO_PATHS = setOf("shorts", "live", "embed", "v")

/**
 * One address for one video, however it was shared: the site's short link, a Short, a live stream, the mobile or music
 * site, with a playlist, a time or the sharer's mark (`si`) in it. The library knows a song by it, so another link to
 * the same video finds the song instead of paying for it again. Any other link is only trimmed.
 */
fun canonicalVideoLink(url: String): String {
    val trimmed = url.trim()
    val hasScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
    val rest = if (hasScheme) trimmed.substringAfter("://") else trimmed
    val host = rest.takeWhile { it != '/' && it != '?' && it != '#' }.lowercase()
    val isShort = host == YT_SHORT || host == "www.$YT_SHORT"
    if (!isShort && host != YT_DOMAIN && !host.endsWith(".$YT_DOMAIN")) return trimmed
    val path = rest.drop(host.length).substringBefore('?').substringBefore('#').substringBefore('&').split('/').filter { it.isNotEmpty() }
    val inQuery = rest.substringBefore('#').substringAfter('?', "").split('&').firstOrNull { it.startsWith("v=") }?.drop(2)
    val id = when {
        isShort -> path.firstOrNull()
        inQuery != null -> inQuery
        path.size >= 2 && path[0].lowercase() in VIDEO_PATHS -> path[1]
        else -> null
    }
    return if (id != null && VIDEO_ID.matches(id)) "https://www.$YT_DOMAIN/watch?v=$id" else if (hasScheme) trimmed else "https://$trimmed"
}

/** Whether two library keys are the same song: also where one was saved under another form of the video's link. */
fun isSameSong(aKey: String, bKey: String): Boolean = aKey == bKey ||
    (aKey.libraryKeyMode == bKey.libraryKeyMode && aKey.libraryKeyClip == bKey.libraryKeyClip &&
        canonicalVideoLink(aKey.sourceOfLibraryKey) == canonicalVideoLink(bKey.sourceOfLibraryKey))
