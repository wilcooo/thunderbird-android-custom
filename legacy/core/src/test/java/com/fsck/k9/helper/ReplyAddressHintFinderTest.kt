package com.fsck.k9.helper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import com.fsck.k9.mail.internet.AddressHeaderBuilder
import com.fsck.k9.mail.internet.MimeMessage
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.testing.RobolectricTest
import org.junit.Test

class ReplyAddressHintFinderTest : RobolectricTest() {
    private val account = FakeLegacyAccount.ACCOUNT.copy(identities = listOf(DEFAULT_IDENTITY, OTHER_DOMAIN_IDENTITY))

    @Test
    fun `message to another address at an identity's domain should give a hint`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "someone@example.com",
            RecipientType.CC to "shop@MyDomain.example",
            RecipientType.DELIVERED_TO to "other@mydomain.example",
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isEqualTo(ReplyAddressHint(address = "shop@MyDomain.example", identity = DEFAULT_IDENTITY))
        assertThat(result?.domain).isEqualTo("MyDomain.example")
    }

    @Test
    fun `message to another address should give a hint even if it was delivered to an identity`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "shop@mydomain.example",
            RecipientType.DELIVERED_TO to DEFAULT_IDENTITY.email!!,
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isEqualTo(ReplyAddressHint(address = "shop@mydomain.example", identity = DEFAULT_IDENTITY))
    }

    @Test
    fun `mailing list message delivered to another address should give a hint`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "list@lists.example.com",
            RecipientType.X_ORIGINAL_TO to "lists@mydomain.example",
            RecipientType.DELIVERED_TO to DEFAULT_IDENTITY.email!!,
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isEqualTo(ReplyAddressHint(address = "lists@mydomain.example", identity = DEFAULT_IDENTITY))
    }

    @Test
    fun `message to an identity in To or Cc should give no hint`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "shop@mydomain.example",
            RecipientType.CC to OTHER_DOMAIN_IDENTITY.email!!,
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isNull()
    }

    @Test
    fun `message delivered to an identity before another address should give no hint`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "list@lists.example.com",
            RecipientType.X_ORIGINAL_TO to DEFAULT_IDENTITY.email!!,
            RecipientType.DELIVERED_TO to "shop@mydomain.example",
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isNull()
    }

    @Test
    fun `message to an address covered by a catch-all identity should give no hint`() {
        // Arrange
        val catchAllAccount = account.copy(identities = listOf(DEFAULT_IDENTITY.copy(catchAll = true)))
        val message = messageWithRecipients(RecipientType.TO to "shop@mydomain.example")

        // Act
        val result = ReplyAddressHintFinder.find(catchAllAccount, message)

        // Assert
        assertThat(result).isNull()
    }

    @Test
    fun `message to addresses at other domains only should give no hint`() {
        // Arrange
        val message = messageWithRecipients(
            RecipientType.TO to "list@lists.example.com",
            RecipientType.CC to "someone@example.com",
        )

        // Act
        val result = ReplyAddressHintFinder.find(account, message)

        // Assert
        assertThat(result).isNull()
    }

    @Test
    fun `reply identity should keep the identity but use the address`() {
        // Arrange
        val identity = DEFAULT_IDENTITY.copy(signature = "Bye", replyTo = "replies@mydomain.example", catchAll = true)
        val hint = ReplyAddressHint(address = "shop@mydomain.example", identity = identity)

        // Act
        val result = hint.replyIdentity

        // Assert
        assertThat(result).isEqualTo(
            identity.copy(description = "shop@mydomain.example", email = "shop@mydomain.example", catchAll = false),
        )
    }

    private fun messageWithRecipients(vararg recipients: Pair<RecipientType, String>): Message {
        return MimeMessage().apply {
            for ((recipientType, email) in recipients) {
                val headerName = when (recipientType) {
                    RecipientType.TO -> "To"
                    RecipientType.CC -> "Cc"
                    RecipientType.X_ORIGINAL_TO -> "X-Original-To"
                    RecipientType.DELIVERED_TO -> "Delivered-To"
                    else -> error("Not used in this test: $recipientType")
                }
                addHeader(headerName, AddressHeaderBuilder.createHeaderValue(arrayOf(Address(email))))
            }
        }
    }

    private companion object {
        val DEFAULT_IDENTITY = Identity(name = "Me", email = "me@mydomain.example")
        val OTHER_DOMAIN_IDENTITY = Identity(name = "Work", email = "me@work.example")
    }
}
