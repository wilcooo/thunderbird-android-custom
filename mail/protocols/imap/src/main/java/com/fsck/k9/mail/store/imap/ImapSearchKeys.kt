package com.fsck.k9.mail.store.imap

import com.fsck.k9.mail.search.HeaderField
import com.fsck.k9.mail.search.MessageStatus
import com.fsck.k9.mail.search.SearchDate
import com.fsck.k9.mail.search.SearchQueryParser
import com.fsck.k9.mail.search.SearchTerm

/**
 * Converts a search query (see [SearchQueryParser]) to IMAP SEARCH keys (RFC 9051, section 6.4.4).
 *
 * Terms that IMAP can't express (`has:attachment`, `in:`) are left out, as is a clause that combines them with other
 * terms using `OR`. The server then returns more messages than asked for; the local search narrows them down.
 */
internal object ImapSearchKeys {
    private val parser = SearchQueryParser()

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /**
     * Returns the search keys for [query], separated by spaces, or `null` if there are none.
     *
     * @param performFullTextSearch Search text in the whole message (`TEXT`) rather than only in the subject, sender,
     *   and recipients.
     */
    @JvmStatic
    fun create(query: String, performFullTextSearch: Boolean): String? {
        return parser.parse(query).clauses
            .mapNotNull { clause -> clauseToKey(clause, performFullTextSearch) }
            .joinToString(separator = " ")
            .ifEmpty { null }
    }

    private fun clauseToKey(clause: List<SearchTerm>, performFullTextSearch: Boolean): String? {
        val keys = clause.map { term -> termToKey(term, performFullTextSearch) ?: return null }
        return keys.reduceRight { key, otherKeys -> "OR $key $otherKeys" }
    }

    private fun termToKey(term: SearchTerm, performFullTextSearch: Boolean): String? {
        val key = when (term) {
            is SearchTerm.Text -> textToKey(ImapUtility.encodeString(term.text), performFullTextSearch)
            is SearchTerm.Header -> headerToKey(term.field, ImapUtility.encodeString(term.text))
            is SearchTerm.Status -> when (term.status) {
                MessageStatus.UNREAD -> "UNSEEN"
                MessageStatus.STARRED -> "FLAGGED"
            }
            is SearchTerm.Date -> (if (term.isBefore) "BEFORE " else "SINCE ") + formatDate(term.date)
            is SearchTerm.HasAttachment, is SearchTerm.Folder -> null
        } ?: return null

        return if (term.isNegated) "NOT $key" else key
    }

    private fun textToKey(text: String, performFullTextSearch: Boolean): String {
        return if (performFullTextSearch) {
            "TEXT $text"
        } else {
            "OR OR OR OR SUBJECT $text FROM $text TO $text CC $text BCC $text"
        }
    }

    private fun headerToKey(field: HeaderField, text: String): String {
        return when (field) {
            HeaderField.FROM -> "FROM $text"
            HeaderField.TO -> "OR OR TO $text CC $text BCC $text"
            HeaderField.CC -> "CC $text"
            HeaderField.BCC -> "BCC $text"
            HeaderField.SUBJECT -> "SUBJECT $text"
        }
    }

    private fun formatDate(date: SearchDate): String {
        return "${date.dayOfMonth}-${MONTHS[date.month - 1]}-${date.year}"
    }
}
