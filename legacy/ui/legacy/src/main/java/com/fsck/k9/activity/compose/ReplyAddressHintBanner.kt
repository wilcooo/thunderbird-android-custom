package com.fsck.k9.activity.compose

import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.view.isVisible
import com.fsck.k9.helper.ReplyAddressHint
import com.fsck.k9.helper.ReplyAddressHintFinder
import com.fsck.k9.mail.Message
import com.fsck.k9.ui.R
import java.util.function.Consumer
import net.thunderbird.components.ui.bolt.molecule.notification.NotificationActionButton
import net.thunderbird.components.ui.bolt.organism.banner.inline.InfoBannerInlineNotificationCard
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.android.account.Identity
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.core.android.account.LegacyAccountManager
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider

/**
 * Shows a hint under the sender address when replying to a message that was sent to another address at the domain of
 * one of the user's identities, see [ReplyAddressHintFinder]. It offers to reply from that address, or from every
 * address at the domain by making the identity a catch-all identity.
 */
class ReplyAddressHintBanner(
    private val accountManager: LegacyAccountManager,
    private val themeProvider: FeatureThemeProvider,
) {
    /**
     * Shows the hint for a reply to [message] from [senderIdentity] in [view], or hides [view] if there's none.
     *
     * @param onIdentityChosen Switches the sender identity.
     */
    fun show(
        view: ComposeView?,
        account: LegacyAccount,
        message: Message,
        senderIdentity: Identity,
        onIdentityChosen: Consumer<Identity>,
    ) {
        val hint = ReplyAddressHintFinder.find(account, message)
        if (view == null || hint == null) {
            view?.isVisible = false
            return
        }

        fun replyFromAddress() {
            view.isVisible = false
            onIdentityChosen.accept(hint.replyIdentity)
        }

        view.isVisible = true
        view.setContent {
            themeProvider.WithTheme {
                ReplyAddressHintCard(
                    address = hint.address,
                    domain = hint.domain,
                    senderAddress = senderIdentity.email.orEmpty(),
                    onReplyFromAddressClick = ::replyFromAddress,
                    onUseEveryAddressClick = {
                        if (useEveryAddress(account, hint)) {
                            Toast.makeText(
                                view.context,
                                view.context.getString(R.string.reply_address_hint_every_address_used, hint.domain),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        replyFromAddress()
                    },
                )
            }
        }
    }

    /**
     * Makes the identity of [hint] a catch-all identity, so replies to any address at its domain come from that
     * address.
     *
     * @return Whether replies to the address of [hint] now come from that address. Not if the identity was changed in
     * the meantime.
     */
    private fun useEveryAddress(account: LegacyAccount, hint: ReplyAddressHint): Boolean {
        val updatedAccount = accountManager.updateSync(account.id) { latestAccount ->
            latestAccount.copy(
                identities = latestAccount.identities.map { identity ->
                    if (identity == hint.identity) identity.copy(catchAll = true) else identity
                },
            )
        }
        return updatedAccount?.identities.orEmpty().any { identity -> identity.isCatchAllFor(hint.address) }
    }
}

@Composable
private fun ReplyAddressHintCard(
    address: String,
    domain: String,
    senderAddress: String,
    onReplyFromAddressClick: () -> Unit,
    onUseEveryAddressClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InfoBannerInlineNotificationCard(
        title = stringResource(R.string.reply_address_hint_title, address),
        supportingText = stringResource(R.string.reply_address_hint_text, senderAddress, domain),
        actions = {
            NotificationActionButton(
                text = stringResource(R.string.reply_address_hint_reply_from_address_action),
                onClick = onReplyFromAddressClick,
            )
            NotificationActionButton(
                text = stringResource(R.string.reply_address_hint_use_every_address_action),
                onClick = onUseEveryAddressClick,
            )
        },
        modifier = modifier.padding(horizontal = BoltTheme.spacings.double, vertical = BoltTheme.spacings.half),
    )
}
