package org.francestudent.melo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Last searches, newest first. */
class RecentSearches(context: Context) {
    private val preferences = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun all(): List<String> = preferences.getString(KEY, null)
        ?.let { saved -> Json.parseToJsonElement(saved).jsonArray.map { it.jsonPrimitive.content } }
        .orEmpty()

    fun add(text: String) = save(remembering(all(), text))

    fun remove(text: String) = save(all() - text)

    fun clear() = save(emptyList())

    private fun save(searches: List<String>): List<String> {
        val array = buildJsonArray { searches.forEach { add(JsonPrimitive(it)) } }
        preferences.edit { putString(KEY, array.toString()) }
        return searches
    }

    companion object {
        private const val KEY = "recents"
        const val LIMIT = 12

        /** [text] moves to the top, whatever its case was before. */
        fun remembering(searches: List<String>, text: String): List<String> =
            (listOf(text) + searches.filterNot { it.equals(text, ignoreCase = true) }).take(LIMIT)
    }
}
