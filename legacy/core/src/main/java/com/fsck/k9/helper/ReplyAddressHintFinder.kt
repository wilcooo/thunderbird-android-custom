package com.fsck.k9.helper

import com.fsck.k9.mail.Address
import com.fsck.k9.mail.Message
import com.fsck.k9.mail.Message.RecipientType
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount

/**
 * An address at the domain of one of the user's identities that a message was sent to, but that isn't an identity
 * itself. A reply to the message is then sent from the default identity, which the user might not want.
 *
 * @property address The address the message was sent to, e.g. `shop@example.org`.
 * @property identity The identity at the same domain, which could be used for every address at the domain.
 */
data class ReplyAddressHint(val address: String, val identity: Identity) {
    val domain: String get() = address.substringAfterLast('@')

    /**
     * The identity to reply from [address]: [identity] with that address, like a catch-all identity would give.
     */
    val replyIdentity: Identity get() = identity.copy(description = address, email = address, catchAll = false)
}

object ReplyAddressHintFinder {
    /**
     * The recipient headers [IdentityHelper.getRecipientIdentityFromMessage] looks at, in the same order. To and Cc
     * form one group: if either names an identity, the reply is sent from it and a hint would only be noise.
     */
    private val RECIPIENT_TYPE_GROUPS = listOf(
        listOf(RecipientType.TO, RecipientType.CC),
        listOf(RecipientType.X_ORIGINAL_TO),
        listOf(RecipientType.DELIVERED_TO),
        listOf(RecipientType.X_ENVELOPE_TO),
    )

    /**
     * Returns a hint if the message was sent to an address at the domain of one of the account's identities that
     * isn't an identity itself, before any recipient that is an identity. Returns `null` otherwise.
     */
    @JvmStatic
    fun find(account: LegacyAccount, message: Message): ReplyAddressHint? {
        val recipients = RECIPIENT_TYPE_GROUPS.asSequence()
            .map { recipientTypes ->
                recipientTypes.flatMap { recipientType -> message.getRecipients(recipientType).asList() }
            }
            .firstOrNull { recipients -> recipients.any { address -> account.identityAtDomainOf(address) != null } }
            .orEmpty()

        return if (recipients.any { address -> account.findIdentity(address) != null }) {
            null
        } else {
            recipients.firstNotNullOfOrNull { address ->
                account.identityAtDomainOf(address)?.let { identity -> ReplyAddressHint(address.address, identity) }
            }
        }
    }

    /**
     * Any identity at the domain of [address]. Every identity of an address is at its domain, so recipients without
     * one can't be identities.
     */
    private fun LegacyAccount.identityAtDomainOf(address: Address): Identity? {
        val domain = address.hostname?.takeIf { it.isNotBlank() } ?: return null
        return identities.firstOrNull { identity ->
            identity.email?.substringAfterLast('@', missingDelimiterValue = "").equals(domain, ignoreCase = true)
        }
    }
}
