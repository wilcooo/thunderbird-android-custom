package com.fsck.k9.ui.messagelist

import android.content.res.Resources
import android.database.Cursor
import android.database.MatrixCursor
import android.provider.BaseColumns
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import androidx.appcompat.widget.SearchView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.cursoradapter.widget.SimpleCursorAdapter
import app.k9mail.legacy.mailstore.MessageStoreManager
import com.fsck.k9.search.SearchSuggestion
import com.fsck.k9.search.SearchSuggestionProvider
import com.fsck.k9.ui.R
import net.thunderbird.feature.account.AccountId

/**
 * Shows [SearchSuggestion]s under a [SearchView] while typing a search query.
 */
class SearchSuggestions(
    private val messageStoreManager: MessageStoreManager,
    private val searchSuggestionProvider: SearchSuggestionProvider = SearchSuggestionProvider(),
) {
    /**
     * Shows suggestions under [searchView], with the folders of [accountId] after `in:`.
     */
    fun attach(searchView: SearchView, accountId: AccountId?) {
        val resources = searchView.resources
        val folderNames by lazy {
            accountId?.let { id ->
                messageStoreManager.getMessageStore(id).getFolders(excludeLocalOnly = false) { folder -> folder.name }
            }.orEmpty()
        }

        val adapter = SimpleCursorAdapter(
            searchView.context,
            android.R.layout.simple_list_item_2,
            null,
            arrayOf(COLUMN_TEXT, COLUMN_DESCRIPTION),
            intArrayOf(android.R.id.text1, android.R.id.text2),
            0,
        )
        // Used when a suggestion is selected with a keyboard
        adapter.stringConversionColumn = COLUMNS.indexOf(COLUMN_QUERY)
        adapter.viewBinder = SimpleCursorAdapter.ViewBinder { view, cursor, columnIndex ->
            if (view.id == android.R.id.text2) {
                view.isVisible = !cursor.getString(columnIndex).isNullOrEmpty()
            }
            false
        }
        // Runs on a background thread
        adapter.setFilterQueryProvider { constraint ->
            val suggestions = searchSuggestionProvider.getSuggestions(constraint?.toString().orEmpty(), folderNames)
            createCursor(suggestions, resources)
        }

        searchView.suggestionsAdapter = adapter
        // Also suggest for an empty query: all operators, when the search field gets focus
        searchView.findAutoCompleteTextView()?.threshold = 0
        searchView.setOnSuggestionListener(
            object : SearchView.OnSuggestionListener {
                override fun onSuggestionSelect(position: Int): Boolean = false

                override fun onSuggestionClick(position: Int): Boolean {
                    val cursor = adapter.cursor
                    if (cursor != null && cursor.moveToPosition(position)) {
                        searchView.setQuery(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_QUERY)), false)
                    }
                    return true
                }
            },
        )
    }

    private fun View.findAutoCompleteTextView(): AutoCompleteTextView? = when (this) {
        is AutoCompleteTextView -> this
        is ViewGroup -> children.firstNotNullOfOrNull { child -> child.findAutoCompleteTextView() }
        else -> null
    }

    private fun createCursor(suggestions: List<SearchSuggestion>, resources: Resources): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        suggestions.forEachIndexed { index, suggestion ->
            val description = descriptionOf(suggestion)?.let(resources::getString)
            cursor.addRow(arrayOf<Any?>(index, suggestion.text, description, suggestion.query))
        }
        return cursor
    }

    private fun descriptionOf(suggestion: SearchSuggestion): Int? = if (suggestion.value == null) {
        OPERATOR_DESCRIPTIONS[suggestion.operator]
    } else {
        VALUE_DESCRIPTIONS[suggestion.value]
    }

    private companion object {
        const val COLUMN_TEXT = "text"
        const val COLUMN_DESCRIPTION = "description"
        const val COLUMN_QUERY = "query"
        val COLUMNS = arrayOf(BaseColumns._ID, COLUMN_TEXT, COLUMN_DESCRIPTION, COLUMN_QUERY)

        val OPERATOR_DESCRIPTIONS = mapOf(
            "from" to R.string.search_suggestion_from,
            "to" to R.string.search_suggestion_to,
            "cc" to R.string.search_suggestion_cc,
            "bcc" to R.string.search_suggestion_bcc,
            "subject" to R.string.search_suggestion_subject,
            "in" to R.string.search_suggestion_in,
            "is" to R.string.search_suggestion_is,
            "has" to R.string.search_suggestion_has,
            "after" to R.string.search_suggestion_after,
            "before" to R.string.search_suggestion_before,
            "newer_than" to R.string.search_suggestion_newer_than,
            "older_than" to R.string.search_suggestion_older_than,
        )

        val VALUE_DESCRIPTIONS = mapOf(
            "anywhere" to R.string.search_suggestion_in_anywhere,
            "1d" to R.string.search_suggestion_relative_day,
            "7d" to R.string.search_suggestion_relative_week,
            "1m" to R.string.search_suggestion_relative_month,
            "1y" to R.string.search_suggestion_relative_year,
        )
    }
}
