package com.fsck.k9.mail.search

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * Parses search queries written in a subset of the Gmail search syntax.
 *
 * - Words must all match, in any order: `invoice 2024`
 * - Quotes keep words together: `"order confirmation"`
 * - `OR` (uppercase) matches either the term before or after it: `from:alice OR from:bob`
 * - `-` excludes a term: `-from:newsletter`
 * - `from:`, `to:` (any recipient), `cc:`, `bcc:`, `subject:` search a header field: `from:example.com`
 * - `in:` or `label:` limits the search to a folder: `in:sent`, `in:anywhere`
 * - `is:unread`, `is:read`, `is:starred` (or `is:flagged`), `is:unstarred`
 * - `has:attachment`
 * - `after:`/`since:`/`newer:` and `before:`/`older:` with a date: `after:2024/01/31`, `before:2024-02-01`
 * - `newer_than:` and `older_than:` with a number of days, weeks, months, or years: `newer_than:2w`
 *
 * Operators with an unknown name or an invalid value are searched as text.
 */
class SearchQueryParser(
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = TimeZone::getDefault,
) {
    fun parse(query: String): SearchQuery {
        val clauses = mutableListOf<MutableList<SearchTerm>>()
        var isOrPending = false

        for (token in tokenize(query)) {
            when (token) {
                Token.Or -> isOrPending = clauses.isNotEmpty()
                is Token.Term -> {
                    if (isOrPending) {
                        clauses.last().add(token.term)
                    } else {
                        clauses.add(mutableListOf(token.term))
                    }
                    isOrPending = false
                }
            }
        }

        return SearchQuery(clauses)
    }

    private fun tokenize(query: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0

        while (index < query.length) {
            if (query[index].isWhitespace()) {
                index++
                continue
            }

            val isNegated = query[index] == '-' && index + 1 < query.length && !query[index + 1].isWhitespace()
            if (isNegated) index++

            val (token, end) = readToken(query, index, isNegated)
            if (token != null) tokens.add(token)
            index = end
        }

        return tokens
    }

    private fun readToken(query: String, start: Int, isNegated: Boolean): Pair<Token?, Int> {
        if (query[start] == '"') {
            val (text, end) = readQuoted(query, start)
            return createTextToken(text, isPhrase = true, isNegated) to end
        }

        val wordEnd = findWordEnd(query, start)
        val word = query.substring(start, wordEnd)

        return when {
            !isNegated && word == "OR" -> Token.Or to wordEnd
            !isNegated && word == "AND" -> null to wordEnd
            else -> readOperatorToken(query, start, wordEnd, isNegated)
                ?: (createTextToken(word, isPhrase = false, isNegated) to wordEnd)
        }
    }

    private fun readOperatorToken(query: String, start: Int, wordEnd: Int, isNegated: Boolean): Pair<Token?, Int>? {
        val colonIndex = query.indexOf(':', start)
        val operator = query.substring(start, colonIndex.coerceIn(start, wordEnd)).lowercase()
        if (colonIndex !in (start + 1) until wordEnd || operator !in OPERATORS) return null

        val valueStart = colonIndex + 1
        val (value, end) = if (valueStart < query.length && query[valueStart] == '"') {
            readQuoted(query, valueStart)
        } else {
            query.substring(valueStart, wordEnd) to wordEnd
        }

        return createOperatorTerm(operator, value.trim(), isNegated)?.let { term -> Token.Term(term) to end }
    }

    private fun readQuoted(query: String, quoteIndex: Int): Pair<String, Int> {
        val closingQuoteIndex = query.indexOf('"', quoteIndex + 1)
        return if (closingQuoteIndex == -1) {
            query.substring(quoteIndex + 1) to query.length
        } else {
            query.substring(quoteIndex + 1, closingQuoteIndex) to closingQuoteIndex + 1
        }
    }

    private fun findWordEnd(query: String, start: Int): Int {
        var index = start
        while (index < query.length && !query[index].isWhitespace()) index++
        return index
    }

    private fun createTextToken(text: String, isPhrase: Boolean, isNegated: Boolean): Token? {
        val trimmedText = text.trim()
        if (trimmedText.none { it.isLetterOrDigit() }) return null

        return Token.Term(SearchTerm.Text(trimmedText, isPhrase, isNegated))
    }

    @Suppress("CyclomaticComplexMethod")
    private fun createOperatorTerm(operator: String, value: String, isNegated: Boolean): SearchTerm? {
        if (value.isEmpty()) return null

        return when (operator) {
            "from" -> SearchTerm.Header(HeaderField.FROM, value, isNegated)
            "to" -> SearchTerm.Header(HeaderField.TO, value, isNegated)
            "cc" -> SearchTerm.Header(HeaderField.CC, value, isNegated)
            "bcc" -> SearchTerm.Header(HeaderField.BCC, value, isNegated)
            "subject" -> SearchTerm.Header(HeaderField.SUBJECT, value, isNegated)
            "in", "label" -> SearchTerm.Folder(value.lowercase(), isNegated)
            "is" -> createStatusTerm(value.lowercase(), isNegated)
            "has" -> if (value.lowercase() in ATTACHMENT_VALUES) SearchTerm.HasAttachment(isNegated) else null
            "after", "since", "newer" -> parseDate(value)?.let { SearchTerm.Date(it, isBefore = false, isNegated) }
            "before", "older" -> parseDate(value)?.let { SearchTerm.Date(it, isBefore = true, isNegated) }
            "newer_than" -> parseRelativeDate(value)?.let { SearchTerm.Date(it, isBefore = false, isNegated) }
            "older_than" -> parseRelativeDate(value)?.let { SearchTerm.Date(it, isBefore = true, isNegated) }
            else -> null
        }
    }

    private fun createStatusTerm(value: String, isNegated: Boolean): SearchTerm? {
        return when (value) {
            "unread" -> SearchTerm.Status(MessageStatus.UNREAD, isNegated)
            "read" -> SearchTerm.Status(MessageStatus.UNREAD, !isNegated)
            "starred", "flagged" -> SearchTerm.Status(MessageStatus.STARRED, isNegated)
            "unstarred", "unflagged" -> SearchTerm.Status(MessageStatus.STARRED, !isNegated)
            else -> null
        }
    }

    private fun parseDate(value: String): SearchDate? {
        val match = DATE_REGEX.matchEntire(value) ?: return null
        val (year, month, dayOfMonth) = match.destructured.toList().map { it.toInt() }

        val isValid = month in 1..MONTHS_PER_YEAR &&
            dayOfMonth in 1..GregorianCalendar(year, month - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)

        return if (isValid) SearchDate(year, month, dayOfMonth) else null
    }

    private fun parseRelativeDate(value: String): SearchDate? {
        val match = RELATIVE_DATE_REGEX.matchEntire(value.lowercase()) ?: return null
        val amount = match.groupValues[1].toInt()
        val field = when (match.groupValues[2]) {
            "d" -> Calendar.DAY_OF_MONTH
            "w" -> Calendar.WEEK_OF_YEAR
            "m" -> Calendar.MONTH
            else -> Calendar.YEAR
        }

        val calendar = GregorianCalendar(timeZone()).apply {
            timeInMillis = currentTimeMillis()
            add(field, -amount)
        }

        return SearchDate(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH) + 1,
            dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    private sealed interface Token {
        data object Or : Token
        data class Term(val term: SearchTerm) : Token
    }

    companion object {
        private const val MONTHS_PER_YEAR = 12

        /**
         * The names of the supported operators, e.g. `from` for `from:`.
         */
        val OPERATORS = setOf(
            "from", "to", "cc", "bcc", "subject", "in", "label", "is", "has",
            "after", "since", "newer", "before", "older", "newer_than", "older_than",
        )

        private val ATTACHMENT_VALUES = setOf("attachment", "attachments")

        private val DATE_REGEX = Regex("""(\d{4})[/.-](\d{1,2})[/.-](\d{1,2})""")
        private val RELATIVE_DATE_REGEX = Regex("""(\d{1,4})([dwmy])""")
    }
}
