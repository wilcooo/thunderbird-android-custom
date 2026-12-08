package com.fsck.k9.mail.search

/**
 * A parsed search query, see [SearchQueryParser].
 *
 * A message matches the query if it matches all [clauses]. A message matches a clause if it matches any of the clause's
 * terms.
 */
data class SearchQuery(val clauses: List<List<SearchTerm>>) {
    val isEmpty: Boolean get() = clauses.isEmpty()

    /**
     * The folder names of the `in:` terms that make up a clause on their own.
     */
    val folders: List<SearchTerm.Folder>
        get() = clauses.mapNotNull { clause -> clause.singleOrNull() as? SearchTerm.Folder }
}

/**
 * A single condition of a [SearchQuery].
 */
sealed interface SearchTerm {
    /**
     * `true` if a message matches when it does _not_ match this term.
     */
    val isNegated: Boolean

    /**
     * Text to find in the sender, recipients, subject, or message text.
     *
     * @property isPhrase `true` if the text was quoted, so its words are expected next to each other.
     */
    data class Text(
        val text: String,
        val isPhrase: Boolean = false,
        override val isNegated: Boolean = false,
    ) : SearchTerm

    /**
     * Text to find in a header field.
     */
    data class Header(
        val field: HeaderField,
        val text: String,
        override val isNegated: Boolean = false,
    ) : SearchTerm

    /**
     * Messages with the given status.
     */
    data class Status(
        val status: MessageStatus,
        override val isNegated: Boolean = false,
    ) : SearchTerm

    /**
     * Messages with attachments.
     */
    data class HasAttachment(
        override val isNegated: Boolean = false,
    ) : SearchTerm

    /**
     * Messages dated on or after (`isBefore == false`) or before (`isBefore == true`) the start of [date].
     */
    data class Date(
        val date: SearchDate,
        val isBefore: Boolean,
        override val isNegated: Boolean = false,
    ) : SearchTerm

    /**
     * Messages in the folder with the given name or role, e.g. `sent` or `anywhere`. Always lowercase.
     */
    data class Folder(
        val name: String,
        override val isNegated: Boolean = false,
    ) : SearchTerm
}

enum class HeaderField {
    FROM,

    /**
     * Any recipient: To, Cc, or Bcc.
     */
    TO,
    CC,
    BCC,
    SUBJECT,
}

enum class MessageStatus {
    UNREAD,
    STARRED,
}

/**
 * A calendar date.
 *
 * @property month The month, `1` to `12`.
 */
data class SearchDate(val year: Int, val month: Int, val dayOfMonth: Int)
