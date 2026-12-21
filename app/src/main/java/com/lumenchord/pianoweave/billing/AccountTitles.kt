package com.lumenchord.pianoweave.billing

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * A title the server's administrator gave the signed-in account ("Founding pianist"), with their reason, and
 * whether it comes with unlimited transcription (the server then never charges its jobs).
 */
data class AccountTitle(
    val title: String?,
    val reason: String?,
    val unlimited: Boolean
) {
    companion object {
        /** A server's answer as a title; null when it gives none (all empty), which clears a remembered one. */
        fun of(title: String?, reason: String?, unlimited: Boolean?): AccountTitle? {
            val t = title?.trim()?.takeIf { it.isNotEmpty() }
            val r = reason?.trim()?.takeIf { it.isNotEmpty() }
            if (t == null && unlimited != true) return null
            return AccountTitle(t, r, unlimited == true)
        }
    }
}

/** The answer of `GET api/account/title`, and the same fields of the balance. */
data class AccountTitleResponse(
    @SerializedName("title") val title: String? = null,
    @SerializedName("title_reason") val titleReason: String? = null,
    @SerializedName("granted_unlimited") val grantedUnlimited: Boolean? = null
) {
    fun toTitle(): AccountTitle? = AccountTitle.of(title, titleReason, grantedUnlimited)
}

/**
 * The last known title, remembered with the Google account it belongs to, so it still shows while the official
 * server can't be reached, and never to another account.
 */
data class RememberedAccountTitle(
    @SerializedName("email") val email: String,
    @SerializedName("title") val title: String? = null,
    @SerializedName("reason") val reason: String? = null,
    @SerializedName("unlimited") val unlimited: Boolean = false
) {
    /** The title to show to [signedInEmail]: none when signed out or for another account. */
    fun shownTo(signedInEmail: String): AccountTitle? {
        if (signedInEmail.isBlank() || !email.equals(signedInEmail.trim(), ignoreCase = true)) return null
        return AccountTitle.of(title, reason, unlimited)
    }

    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()

        /**
         * What to remember after a successful answer [answer] for [email]: it replaces whatever was remembered (also
         * another account's); an empty answer leaves nothing (null).
         */
        fun after(email: String, answer: AccountTitle?): RememberedAccountTitle? {
            if (email.isBlank() || answer == null) return null
            return RememberedAccountTitle(email.trim(), answer.title, answer.reason, answer.unlimited)
        }

        fun fromJson(json: String?): RememberedAccountTitle? =
            if (json.isNullOrBlank()) null
            else runCatching { gson.fromJson(json, RememberedAccountTitle::class.java) }.getOrNull()
                ?.takeIf { (it.email as String?)?.isNotBlank() == true }
    }
}
