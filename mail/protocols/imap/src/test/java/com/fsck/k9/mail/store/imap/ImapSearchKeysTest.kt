package com.fsck.k9.mail.store.imap

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.Test

class ImapSearchKeysTest {

    @Test
    fun `single word should search headers like before`() {
        // Act
        val result = ImapSearchKeys.create("query", performFullTextSearch = false)

        // Assert
        assertThat(result).isEqualTo(
            """OR OR OR OR SUBJECT "query" FROM "query" TO "query" CC "query" BCC "query"""",
        )
    }

    @Test
    fun `words should each have to match`() {
        // Act
        val result = ImapSearchKeys.create("amazon \"your order\"", performFullTextSearch = true)

        // Assert
        assertThat(result).isEqualTo("""TEXT "amazon" TEXT "your order"""")
    }

    @Test
    fun `operators should become search keys`() {
        // Act
        val result = ImapSearchKeys.create(
            "from:example.com to:shop@own.example subject:\"Your order\" is:unread -is:starred " +
                "after:2024/1/5 before:2024/12/31",
            performFullTextSearch = true,
        )

        // Assert
        assertThat(result).isEqualTo(
            """FROM "example.com" OR OR TO "shop@own.example" CC "shop@own.example" BCC "shop@own.example" """ +
                """SUBJECT "Your order" UNSEEN NOT FLAGGED SINCE 5-Jan-2024 BEFORE 31-Dec-2024""",
        )
    }

    @Test
    fun `text should be encoded as quoted string`() {
        // Act
        val result = ImapSearchKeys.create("C:\\temp", performFullTextSearch = true)

        // Assert
        assertThat(result).isEqualTo("""TEXT "C:\\temp"""")
    }

    @Test
    fun `OR should nest and negation should apply to the whole key`() {
        // Act
        val result = ImapSearchKeys.create("from:a OR from:b OR cc:c -spam", performFullTextSearch = true)

        // Assert
        assertThat(result).isEqualTo("""OR FROM "a" OR FROM "b" CC "c" NOT TEXT "spam"""")
    }

    @Test
    fun `terms IMAP can't search for should be left out, with their OR clause`() {
        // Act
        val result = ImapSearchKeys.create("has:attachment in:sent OR from:bob invoice", performFullTextSearch = true)

        // Assert
        assertThat(result).isEqualTo("""TEXT "invoice"""")
    }

    @Test
    fun `query without searchable terms should return null`() {
        // Act
        val result = ImapSearchKeys.create("has:attachment in:sent", performFullTextSearch = false)

        // Assert
        assertThat(result).isNull()
    }
}
