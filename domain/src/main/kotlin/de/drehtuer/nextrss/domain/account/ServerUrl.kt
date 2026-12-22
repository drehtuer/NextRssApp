package de.drehtuer.nextrss.domain.account

import java.net.URI
import java.net.URISyntaxException

/** The address of the Nextcloud instance as the user enters it (nextcloud-auth "Server URL entry"). */
sealed interface ServerUrl {
    /** A normalized HTTPS URL: lower-case scheme and host, no trailing slash. */
    data class Valid(val url: String) : ServerUrl

    data class Invalid(val problem: Problem) : ServerUrl

    enum class Problem { EMPTY, NOT_HTTPS, MALFORMED }

    companion object {
        private const val HTTPS = "https://"

        /**
         * What the address field holds when [text] is entered or shown in it (nextcloud-auth "Pasted HTTPS URL"): the
         * field shows a fixed `https://` before its text, so a leading `https://` (any case, leading blanks included)
         * is dropped. Anything else is kept as it is, `http://` included, so that [parse] still rejects it.
         */
        fun fieldText(text: String): String {
            val trimmed = text.trimStart()
            return if (trimmed.startsWith(HTTPS, ignoreCase = true)) trimmed.substring(HTTPS.length) else text
        }

        /**
         * [input] checked and normalized: a missing scheme becomes `https://`; any other scheme than HTTPS, user info,
         * a query or a fragment is rejected.
         */
        fun parse(input: String): ServerUrl {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return Invalid(Problem.EMPTY)
            val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
            val uri = try {
                URI(withScheme)
            } catch (_: URISyntaxException) {
                return Invalid(Problem.MALFORMED)
            }
            if (!uri.scheme.equals("https", ignoreCase = true)) return Invalid(Problem.NOT_HTTPS)
            val wellFormed =
                uri.host != null && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null
            if (!wellFormed) return Invalid(Problem.MALFORMED)
            val port = if (uri.port == -1) "" else ":${uri.port}"
            return Valid("https://${uri.host.lowercase()}$port${uri.rawPath.trimEnd('/')}")
        }
    }
}
