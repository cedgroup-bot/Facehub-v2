package com.facehub.app

/**
 * Pure profile input validation shared by profile editing and username lookup.
 *
 * Count Unicode code points rather than UTF-16 code units so client-side limits
 * match PostgreSQL char_length for names and bios containing emoji.
 */
object ProfileValidation {
    private val usernamePattern = Regex("[a-z0-9_]{3,24}")

    data class Input(
        val username: String,
        val displayName: String,
        val bio: String
    )

    fun normalizeUsername(raw: String): String {
        val normalized = raw.trim().removePrefix("@").lowercase()
        require(usernamePattern.matches(normalized)) {
            "Username must be 3–24 characters: letters, numbers, or underscores."
        }
        return normalized
    }

    fun normalizeLookupUsername(raw: String): String {
        val normalized = raw.trim().removePrefix("@").lowercase()
        require(usernamePattern.matches(normalized)) {
            "Use a username with 3–24 letters, numbers, or underscores."
        }
        return normalized
    }

    fun validate(username: String, displayName: String, bio: String): Input {
        val normalizedUsername = normalizeUsername(username)
        val normalizedName = displayName.trim()
        val normalizedBio = bio.trim()
        val nameLength = normalizedName.codePointCount(0, normalizedName.length)
        val bioLength = normalizedBio.codePointCount(0, normalizedBio.length)

        require(nameLength in 1..60) {
            "Display name must contain 1–60 characters."
        }
        require(bioLength <= 300) {
            "Bio can be up to 300 characters."
        }

        return Input(
            username = normalizedUsername,
            displayName = normalizedName,
            bio = normalizedBio
        )
    }
}
