package com.fsck.k9.mail.search

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.mail.search.SearchTerm.Date
import com.fsck.k9.mail.search.SearchTerm.Folder
import com.fsck.k9.mail.search.SearchTerm.HasAttachment
import com.fsck.k9.mail.search.SearchTerm.Header
import com.fsck.k9.mail.search.SearchTerm.Status
import com.fsck.k9.mail.search.SearchTerm.Text
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Test

class SearchQueryParserTest {
    private val timeZone = TimeZone.getTimeZone("Europe/Amsterdam")
    private val now = GregorianCalendar(timeZone).apply {
        clear()
        set(2026, 2, 31, 12, 0)
    }.timeInMillis
    private val testSubject = SearchQueryParser(currentTimeMillis = { now }, timeZone = { timeZone })

    @Test
    fun `words should become separate clauses`() {
        // Act
        val result = testSubject.parse("  amazon   invoice ")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("amazon")),
            listOf(Text("invoice")),
        )
    }

    @Test
    fun `quoted text should become a phrase`() {
        // Act
        val result = testSubject.parse("\"order confirmation\" -\"do not reply\" \"unclosed")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("order confirmation", isPhrase = true)),
            listOf(Text("do not reply", isPhrase = true, isNegated = true)),
            listOf(Text("unclosed", isPhrase = true)),
        )
    }

    @Test
    fun `header operators should be parsed, case-insensitively and with quoted values`() {
        // Act
        val result = testSubject.parse("from:example.com TO:me@own.example cc:bob bcc:carol Subject:\"Your order\"")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Header(HeaderField.FROM, "example.com")),
            listOf(Header(HeaderField.TO, "me@own.example")),
            listOf(Header(HeaderField.CC, "bob")),
            listOf(Header(HeaderField.BCC, "carol")),
            listOf(Header(HeaderField.SUBJECT, "Your order")),
        )
    }

    @Test
    fun `minus should negate terms`() {
        // Act
        val result = testSubject.parse("-from:newsletter -is:read -unsubscribe")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Header(HeaderField.FROM, "newsletter", isNegated = true)),
            listOf(Status(MessageStatus.UNREAD)),
            listOf(Text("unsubscribe", isNegated = true)),
        )
    }

    @Test
    fun `OR should combine the terms around it into one clause`() {
        // Act
        val result = testSubject.parse("from:alice OR from:bob OR from:carol invoice")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(
                Header(HeaderField.FROM, "alice"),
                Header(HeaderField.FROM, "bob"),
                Header(HeaderField.FROM, "carol"),
            ),
            listOf(Text("invoice")),
        )
    }

    @Test
    fun `OR and AND without terms around them should be ignored`() {
        // Act
        val result = testSubject.parse("OR alice AND bob OR")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("alice")),
            listOf(Text("bob")),
        )
    }

    @Test
    fun `lowercase or should be searched as text`() {
        // Act
        val result = testSubject.parse("this or that")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("this")),
            listOf(Text("or")),
            listOf(Text("that")),
        )
    }

    @Test
    fun `status operators should be parsed`() {
        // Act
        val result = testSubject.parse("is:unread is:read is:starred is:flagged is:unstarred -is:unflagged")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Status(MessageStatus.UNREAD)),
            listOf(Status(MessageStatus.UNREAD, isNegated = true)),
            listOf(Status(MessageStatus.STARRED)),
            listOf(Status(MessageStatus.STARRED)),
            listOf(Status(MessageStatus.STARRED, isNegated = true)),
            listOf(Status(MessageStatus.STARRED)),
        )
    }

    @Test
    fun `folder and attachment operators should be parsed`() {
        // Act
        val result = testSubject.parse("in:Sent label:receipts -in:trash has:attachment")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Folder("sent")),
            listOf(Folder("receipts")),
            listOf(Folder("trash", isNegated = true)),
            listOf(HasAttachment()),
        )
        assertThat(result.folders).containsExactly(
            Folder("sent"),
            Folder("receipts"),
            Folder("trash", isNegated = true),
        )
    }

    @Test
    fun `absolute dates should be parsed`() {
        // Act
        val result = testSubject.parse("after:2024/1/31 before:2024-02-29 since:2023.12.01 older:2020/01/01")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Date(SearchDate(2024, 1, 31), isBefore = false)),
            listOf(Date(SearchDate(2024, 2, 29), isBefore = true)),
            listOf(Date(SearchDate(2023, 12, 1), isBefore = false)),
            listOf(Date(SearchDate(2020, 1, 1), isBefore = true)),
        )
    }

    @Test
    fun `relative dates should be computed from the current date`() {
        // Act
        val result = testSubject.parse("newer_than:3d older_than:2w newer_than:1M older_than:1y")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Date(SearchDate(2026, 3, 28), isBefore = false)),
            listOf(Date(SearchDate(2026, 3, 17), isBefore = true)),
            listOf(Date(SearchDate(2026, 2, 28), isBefore = false)),
            listOf(Date(SearchDate(2025, 3, 31), isBefore = true)),
        )
    }

    @Test
    fun `operators with an unknown name or invalid value should be searched as text`() {
        // Act
        val result = testSubject.parse("re:hello https://example.com is:important has:drive after:2023/02/29 from: :x")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("re:hello")),
            listOf(Text("https://example.com")),
            listOf(Text("is:important")),
            listOf(Text("has:drive")),
            listOf(Text("after:2023/02/29")),
            listOf(Text("from:")),
            listOf(Text(":x")),
        )
    }

    @Test
    fun `text without letters or digits should be ignored`() {
        // Act
        val result = testSubject.parse("alice - & bob \"\" -")

        // Assert
        assertThat(result.clauses).containsExactly(
            listOf(Text("alice")),
            listOf(Text("bob")),
        )
    }

    @Test
    fun `blank query should be empty`() {
        // Act
        val result = testSubject.parse("   ")

        // Assert
        assertThat(result.clauses).isEmpty()
        assertThat(result.isEmpty).isEqualTo(true)
    }
}
