package com.fsck.k9.search

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.fsck.k9.mail.search.SearchQueryParser
import java.util.GregorianCalendar
import java.util.TimeZone
import net.thunderbird.feature.search.legacy.sql.SqlWhereClause
import org.junit.Test

class LocalSearchQueryConverterTest {
    private val timeZone = TimeZone.getTimeZone("Europe/Amsterdam")
    private val parser = SearchQueryParser(currentTimeMillis = { 0L }, timeZone = { timeZone })
    private val testSubject = LocalSearchQueryConverter(timeZone = { timeZone })

    @Test
    fun `text should match headers or message text`() {
        // Act
        val result = convert("Invoice")

        // Assert
        assertThat(result.selection).isEqualTo(
            "(((((sender_list LIKE ?) OR (to_list LIKE ?)) OR (cc_list LIKE ?)) OR (bcc_list LIKE ?)) " +
                "OR (subject LIKE ?)) OR (messages.id IN (SELECT docid FROM messages_fulltext WHERE fulltext MATCH ?))",
        )
        assertThat(result.selectionArgs).containsExactly(
            "%Invoice%",
            "%Invoice%",
            "%Invoice%",
            "%Invoice%",
            "%Invoice%",
            "invoice*",
        )
    }

    @Test
    fun `operators should be combined with AND`() {
        // Act
        val result = convert("from:amazon.com -is:read has:attachment")

        // Assert
        assertThat(result.selection).isEqualTo(
            "((sender_list LIKE ?) AND (read = ?)) AND (attachment_count != ?)",
        )
        assertThat(result.selectionArgs).containsExactly("%amazon.com%", "0", "0")
    }

    @Test
    fun `to should match any recipient`() {
        // Act
        val result = convert("to:shop@own.example")

        // Assert
        assertThat(result.selection).isEqualTo("((to_list LIKE ?) OR (cc_list LIKE ?)) OR (bcc_list LIKE ?)")
    }

    @Test
    fun `OR should combine alternatives and negation should wrap a term`() {
        // Act
        val result = convert("subject:alpha OR -is:starred")

        // Assert
        assertThat(result.selection).isEqualTo("(subject LIKE ?) OR (NOT (flagged = ?))")
        assertThat(result.selectionArgs).containsExactly("%alpha%", "1")
    }

    @Test
    fun `dates should compare with the start of the day in the time zone`() {
        // Act
        val result = convert("after:2024/01/31 before:2024/02/01")

        // Assert
        assertThat(result.selection).isEqualTo("(date >= ?) AND (date < ?)")
        assertThat(result.selectionArgs).containsExactly(
            startOfDay(2024, 1, 31).toString(),
            startOfDay(2024, 2, 1).toString(),
        )
    }

    @Test
    fun `folder clauses should be left out`() {
        // Act
        val conditions = testSubject.toConditions(parser.parse("in:sent in:inbox OR from:bob"))

        // Assert
        assertThat(conditions).isNull()
    }

    @Test
    fun `createFullTextQuery should prefix-match single words and quote phrases`() {
        // Act
        val results = listOf(
            LocalSearchQueryConverter.createFullTextQuery("Invoice", isPhrase = false),
            LocalSearchQueryConverter.createFullTextQuery("Invoice", isPhrase = true),
            LocalSearchQueryConverter.createFullTextQuery("order Confirmation", isPhrase = true),
            LocalSearchQueryConverter.createFullTextQuery("e-mail", isPhrase = false),
            LocalSearchQueryConverter.createFullTextQuery("NOT* \"a\" OR (b)", isPhrase = false),
            LocalSearchQueryConverter.createFullTextQuery("--", isPhrase = false),
        )

        // Assert
        assertThat(results).containsExactly(
            "invoice*",
            "\"invoice\"",
            "\"order confirmation\"",
            "\"e mail\"",
            "\"not a or b\"",
            null,
        )
    }

    private fun convert(query: String): SqlWhereClause {
        val conditions = requireNotNull(testSubject.toConditions(parser.parse(query)))
        return SqlWhereClause.Builder().withConditions(conditions).build()
    }

    private fun startOfDay(year: Int, month: Int, dayOfMonth: Int): Long {
        return GregorianCalendar(timeZone).apply {
            clear()
            set(year, month - 1, dayOfMonth)
        }.timeInMillis
    }
}
