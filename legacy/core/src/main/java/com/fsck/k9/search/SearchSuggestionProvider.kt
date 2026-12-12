package com.fsck.k9.search

/**
 * A suggestion to complete the last term of a search query.
 *
 * @property operator The operator of the term, e.g. `from` or `in`.
 * @property value The value of the term, e.g. `Old Stuff`, or `null` when suggesting just the operator.
 * @property isNegated Whether the term starts with `-`.
 * @property query The whole query with the last term completed.
 */
data class SearchSuggestion(
    val operator: String,
    val value: String?,
    val isNegated: Boolean,
    val query: String,
) {
    /**
     * The completed term, e.g. `from:` or `-in:"Old Stuff"`.
     */
    val text: String get() = termText(operator, value, isNegated)
}

/**
 * Suggests search operators and their values while typing a search query, so they don't have to be remembered.
 */
class SearchSuggestionProvider {
    /**
     * Returns suggestions to complete the last term of [query].
     *
     * An empty query gets all operators. A term without `:` gets the operators that start with it. After `in:`, the
     * special folders and [folderNames] are suggested, and after `is:`, `has:`, `newer_than:` and `older_than:`
     * their values.
     */
    fun getSuggestions(query: String, folderNames: List<String>): List<SearchSuggestion> {
        val termStart = lastTermStart(query)
        val queryStart = query.substring(0, termStart)
        val term = query.substring(termStart)
        val isNegated = term.startsWith("-")
        val termBody = term.removePrefix("-")

        return when {
            ':' in termBody -> {
                val operator = termBody.substringBefore(':').lowercase()
                val typedValue = termBody.substringAfter(':').trim('"')
                valuesFor(operator, folderNames)
                    .filter { value -> value.isCompletionOf(typedValue) }
                    .take(MAX_VALUE_SUGGESTIONS)
                    .map { value ->
                        val completedQuery = queryStart + termText(operator, value, isNegated) + " "
                        SearchSuggestion(operator, value, isNegated, completedQuery)
                    }
            }

            termBody.isNotEmpty() || isNegated || query.isBlank() -> {
                OPERATORS
                    .filter { operator -> operator.startsWith(termBody, ignoreCase = true) }
                    .map { operator ->
                        val completedQuery = queryStart + termText(operator, value = null, isNegated)
                        SearchSuggestion(operator, value = null, isNegated, completedQuery)
                    }
            }

            else -> emptyList()
        }
    }

    private fun valuesFor(operator: String, folderNames: List<String>): List<String> = when (operator) {
        "in", "label" -> {
            val otherFolderNames = folderNames
                .filter { name -> name.lowercase() !in FOLDER_ROLE_NAMES && '"' !in name }
                .distinct()
            FOLDER_ROLE_NAMES + otherFolderNames
        }

        "is" -> IS_VALUES
        "has" -> HAS_VALUES
        "newer_than", "older_than" -> RELATIVE_DATE_VALUES
        else -> emptyList()
    }

    /**
     * Whether this value completes [typedValue]: it starts with it, or one of its words does.
     */
    private fun String.isCompletionOf(typedValue: String): Boolean {
        val isStartOfValue = startsWith(typedValue, ignoreCase = true) ||
            split(' ').any { word -> word.startsWith(typedValue, ignoreCase = true) }
        return isStartOfValue && !equals(typedValue, ignoreCase = true)
    }

    /**
     * Returns where the last term of [query] starts: after the last whitespace that isn't inside quotes.
     */
    private fun lastTermStart(query: String): Int {
        var isInQuotes = false
        var termStart = 0
        query.forEachIndexed { index, char ->
            if (char == '"') {
                isInQuotes = !isInQuotes
            } else if (char.isWhitespace() && !isInQuotes) {
                termStart = index + 1
            }
        }
        return termStart
    }

    private companion object {
        const val MAX_VALUE_SUGGESTIONS = 8

        /**
         * The operators to suggest, without aliases like `label:` or `since:`.
         */
        val OPERATORS = listOf(
            "from", "to", "cc", "bcc", "subject", "in", "is", "has", "after", "before", "newer_than", "older_than",
        )
        val FOLDER_ROLE_NAMES = listOf("anywhere", "inbox", "sent", "drafts", "archive", "trash", "spam")
        val IS_VALUES = listOf("unread", "read", "starred", "unstarred")
        val HAS_VALUES = listOf("attachment")
        val RELATIVE_DATE_VALUES = listOf("1d", "7d", "1m", "1y")
    }
}

private fun termText(operator: String, value: String?, isNegated: Boolean): String {
    val negation = if (isNegated) "-" else ""
    val quotedValue = when {
        value == null -> ""
        value.any { it.isWhitespace() } -> "\"$value\""
        else -> value
    }
    return "$negation$operator:$quotedValue"
}
