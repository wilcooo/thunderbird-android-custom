package com.fsck.k9.search

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import org.junit.Test

class SearchSuggestionProviderTest {
    private val testSubject = SearchSuggestionProvider()

    @Test
    fun `empty query should suggest all operators`() {
        // Act
        val result = testSubject.getSuggestions("", FOLDER_NAMES)

        // Assert
        assertThat(result.map { it.text }).containsExactly(
            "from:", "to:", "cc:", "bcc:", "subject:", "in:", "is:", "has:", "after:", "before:", "newer_than:",
            "older_than:",
        )
    }

    @Test
    fun `start of an operator should suggest matching operators`() {
        // Act
        val result = testSubject.getSuggestions("invoice -Su", FOLDER_NAMES)

        // Assert
        assertThat(result).containsExactly(
            SearchSuggestion(operator = "subject", value = null, isNegated = true, query = "invoice -subject:"),
        )
    }

    @Test
    fun `word followed by a space should get no suggestions`() {
        // Act
        val result = testSubject.getSuggestions("invoice ", FOLDER_NAMES)

        // Assert
        assertThat(result).isEmpty()
    }

    @Test
    fun `in should suggest special folders and folder names`() {
        // Act
        val result = testSubject.getSuggestions("bill in:s", FOLDER_NAMES)

        // Assert
        assertThat(result.map { it.query }).containsExactly(
            "bill in:sent ",
            "bill in:spam ",
            "bill in:\"Old Stuff\" ",
            "bill in:Shopping ",
        )
    }

    @Test
    fun `quoted folder name should be completed`() {
        // Act
        val result = testSubject.getSuggestions("in:\"old st", FOLDER_NAMES)

        // Assert
        assertThat(result).containsExactly(
            SearchSuggestion(operator = "in", value = "Old Stuff", isNegated = false, query = "in:\"Old Stuff\" "),
        )
        assertThat(result.single().text).isEqualTo("in:\"Old Stuff\"")
    }

    @Test
    fun `operator values should be suggested`() {
        // Act
        val isResult = testSubject.getSuggestions("is:un", FOLDER_NAMES)
        val hasResult = testSubject.getSuggestions("HAS:", FOLDER_NAMES)
        val dateResult = testSubject.getSuggestions("older_than:1", FOLDER_NAMES)

        // Assert
        assertThat(isResult.map { it.text }).containsExactly("is:unread", "is:unstarred")
        assertThat(hasResult.map { it.text }).containsExactly("has:attachment")
        assertThat(dateResult.map { it.text }).containsExactly("older_than:1d", "older_than:1m", "older_than:1y")
    }

    @Test
    fun `complete value and other operators should get no suggestions`() {
        // Act
        val completeResult = testSubject.getSuggestions("is:read", FOLDER_NAMES)
        val fromResult = testSubject.getSuggestions("from:al", FOLDER_NAMES)
        val urlResult = testSubject.getSuggestions("https://example.org", FOLDER_NAMES)

        // Assert
        assertThat(completeResult).isEmpty()
        assertThat(fromResult).isEmpty()
        assertThat(urlResult).isEmpty()
    }

    private companion object {
        val FOLDER_NAMES = listOf("INBOX", "Sent", "Receipts", "Old Stuff", "Shopping", "Say \"hi\"")
    }
}
