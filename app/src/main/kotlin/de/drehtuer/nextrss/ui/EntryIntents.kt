package de.drehtuer.nextrss.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.navigation.NavType
import de.drehtuer.nextrss.domain.entry.EntryList
import kotlinx.serialization.json.Json

/** What a widget asks the app to show (design.md §10). */
sealed interface DeepLink {
    /** A widget row: the entry [itemId], opened from the widget's [list]. */
    data class Entry(val itemId: Long, val list: EntryList) : DeepLink

    /** A widget header: the widget's [list], which becomes the app's list. */
    data class ShowList(val list: EntryList) : DeepLink
}

/**
 * The intents the widget sends to `MainActivity`: a row opens its entry (home-widget "Open entry from widget"), the
 * header opens the widget's list (home-widget "Open the list from the header"). Everything is in the data URI, so the
 * intents of different entries or lists are different pending intents.
 */
object EntryIntents {
    private const val SCHEME = "nextrss"
    private const val ENTRY = "entry"
    private const val LIST = "list"
    private const val LIST_PARAMETER = "list"

    /** `nextrss://entry/<itemId>?list=<json>` */
    fun open(context: Context, itemId: Long, list: EntryList): Intent =
        intent(context, uri(ENTRY, list).appendPath(itemId.toString()))

    /** `nextrss://list?list=<json>` */
    fun showList(context: Context, list: EntryList): Intent = intent(context, uri(LIST, list))

    /**
     * What [intent] asks to show, or null. An entry link without a readable list, as the MVP's widget sent it, opens
     * the entry from the default list; a list link without one is ignored.
     */
    fun parse(intent: Intent?): DeepLink? {
        val uri = intent?.data?.takeIf { it.scheme == SCHEME } ?: return null
        val list = uri.getQueryParameter(LIST_PARAMETER)?.let(EntryListCodec::decode)
        return when (uri.host) {
            ENTRY -> uri.pathSegments.singleOrNull()?.toLongOrNull()?.let {
                DeepLink.Entry(it, list ?: EntryList.DEFAULT)
            }
            LIST -> list?.let(DeepLink::ShowList)
            else -> null
        }
    }

    private fun uri(host: String, list: EntryList) = Uri.Builder().scheme(SCHEME).authority(host)
        .appendQueryParameter(LIST_PARAMETER, EntryListCodec.encode(list))

    private fun intent(context: Context, uri: Uri.Builder) =
        Intent(context, MainActivity::class.java).setData(uri.build())
}

/** An [EntryList] as text in intents and routes: its JSON, `{"state":"STARRED","source":{"type":"feed","feedId":3}}` */
object EntryListCodec {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(list: EntryList): String = json.encodeToString(EntryList.serializer(), list)

    /** Null if [text] is not an [EntryList]. */
    fun decode(text: String): EntryList? = try {
        json.decodeFromString(EntryList.serializer(), text)
    } catch (_: IllegalArgumentException) {
        // SerializationException, for text that is not JSON or does not fit, is one.
        null
    }
}

/** The navigation argument type of an [EntryList], for `EntryRoute.list`. */
object EntryListNavType : NavType<EntryList>(isNullableAllowed = false) {
    override fun put(bundle: Bundle, key: String, value: EntryList) =
        bundle.putString(key, EntryListCodec.encode(value))

    override fun get(bundle: Bundle, key: String): EntryList? = bundle.getString(key)?.let(EntryListCodec::decode)

    /** The navigation decodes the route's text before it parses it. */
    override fun parseValue(value: String): EntryList =
        requireNotNull(EntryListCodec.decode(value)) { "not an entry list: $value" }

    override fun serializeAsValue(value: EntryList): String = Uri.encode(EntryListCodec.encode(value))
}
