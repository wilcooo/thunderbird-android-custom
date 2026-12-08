package com.fsck.k9.search

import com.fsck.k9.mail.search.HeaderField
import com.fsck.k9.mail.search.MessageStatus
import com.fsck.k9.mail.search.SearchDate
import com.fsck.k9.mail.search.SearchQuery
import com.fsck.k9.mail.search.SearchTerm
import java.util.GregorianCalendar
import java.util.TimeZone
import net.thunderbird.feature.search.legacy.SearchConditionTreeNode
import net.thunderbird.feature.search.legacy.api.MessageSearchField
import net.thunderbird.feature.search.legacy.api.SearchAttribute
import net.thunderbird.feature.search.legacy.api.SearchCondition

/**
 * Converts a [SearchQuery] to the conditions of a local message search.
 *
 * `in:` terms are not converted, see [SearchFolderResolver]. A clause that combines an `in:` term with other terms
 * using `OR` can't be expressed and is left out, so the search finds more messages rather than fewer.
 */
class LocalSearchQueryConverter(
    private val timeZone: () -> TimeZone = TimeZone::getDefault,
) {
    fun toConditions(query: SearchQuery): SearchConditionTreeNode? {
        return query.clauses
            .mapNotNull { clause -> clauseToNode(clause) }
            .reduceOrNull { left, right -> SearchConditionTreeNode.Builder(left).and(right).build() }
    }

    private fun clauseToNode(clause: List<SearchTerm>): SearchConditionTreeNode? {
        if (clause.any { it is SearchTerm.Folder }) return null

        return anyOf(clause.map { term -> termToNode(term) })
    }

    private fun termToNode(term: SearchTerm): SearchConditionTreeNode {
        val node = when (term) {
            is SearchTerm.Text -> textToNode(term)
            is SearchTerm.Header -> headerToNode(term)
            is SearchTerm.Status -> when (term.status) {
                MessageStatus.UNREAD -> leaf(MessageSearchField.READ, SearchAttribute.EQUALS, "0")
                MessageStatus.STARRED -> leaf(MessageSearchField.FLAGGED, SearchAttribute.EQUALS, "1")
            }
            is SearchTerm.HasAttachment -> leaf(MessageSearchField.ATTACHMENT_COUNT, SearchAttribute.NOT_EQUALS, "0")
            is SearchTerm.Date -> {
                val attribute = if (term.isBefore) SearchAttribute.LESS_THAN else SearchAttribute.GREATER_THAN_OR_EQUALS
                leaf(MessageSearchField.DATE, attribute, startOfDay(term.date).toString())
            }
            is SearchTerm.Folder -> error("Folder terms are not converted")
        }

        return if (term.isNegated) SearchConditionTreeNode.Builder(node).not().build() else node
    }

    private fun textToNode(term: SearchTerm.Text): SearchConditionTreeNode {
        val headerNodes = TEXT_HEADER_FIELDS.map { field -> leaf(field, SearchAttribute.CONTAINS, term.text) }
        val fullTextNode = createFullTextQuery(term.text, term.isPhrase)?.let { fullTextQuery ->
            leaf(MessageSearchField.MESSAGE_CONTENTS, SearchAttribute.CONTAINS, fullTextQuery)
        }

        return anyOf(headerNodes + listOfNotNull(fullTextNode))
    }

    private fun headerToNode(term: SearchTerm.Header): SearchConditionTreeNode {
        val fields = when (term.field) {
            HeaderField.FROM -> listOf(MessageSearchField.SENDER)
            HeaderField.TO -> listOf(MessageSearchField.TO, MessageSearchField.CC, MessageSearchField.BCC)
            HeaderField.CC -> listOf(MessageSearchField.CC)
            HeaderField.BCC -> listOf(MessageSearchField.BCC)
            HeaderField.SUBJECT -> listOf(MessageSearchField.SUBJECT)
        }

        return anyOf(fields.map { field -> leaf(field, SearchAttribute.CONTAINS, term.text) })
    }

    private fun anyOf(nodes: List<SearchConditionTreeNode>): SearchConditionTreeNode {
        return nodes.reduce { left, right -> SearchConditionTreeNode.Builder(left).or(right).build() }
    }

    private fun leaf(field: MessageSearchField, attribute: SearchAttribute, value: String): SearchConditionTreeNode {
        return SearchConditionTreeNode.Builder(SearchCondition(field, attribute, value)).build()
    }

    private fun startOfDay(date: SearchDate): Long {
        return GregorianCalendar(timeZone()).apply {
            clear()
            set(date.year, date.month - 1, date.dayOfMonth)
        }.timeInMillis
    }

    internal companion object {
        private val TEXT_HEADER_FIELDS = listOf(
            MessageSearchField.SENDER,
            MessageSearchField.TO,
            MessageSearchField.CC,
            MessageSearchField.BCC,
            MessageSearchField.SUBJECT,
        )

        /**
         * Characters the SQLite FTS "simple" tokenizer treats as separators: ASCII characters that aren't letters or
         * digits.
         */
        private val FULL_TEXT_SEPARATOR = Regex("[\\x00-\\x2F\\x3A-\\x40\\x5B-\\x60\\x7B-\\x7F]+")

        /**
         * Creates an FTS query for [text], or `null` if it contains no words.
         *
         * A single word matches words starting with it (`invoic` finds "invoice"). Multiple words, or a phrase, have to
         * appear next to each other, like the text the user typed. FTS syntax characters are removed and words are
         * lowercased, so user input can't form FTS operators.
         */
        fun createFullTextQuery(text: String, isPhrase: Boolean): String? {
            val words = text.lowercase().split(FULL_TEXT_SEPARATOR).filter { it.isNotEmpty() }

            return when {
                words.isEmpty() -> null
                words.size == 1 && !isPhrase -> "${words.single()}*"
                else -> words.joinToString(separator = " ", prefix = "\"", postfix = "\"")
            }
        }
    }
}
