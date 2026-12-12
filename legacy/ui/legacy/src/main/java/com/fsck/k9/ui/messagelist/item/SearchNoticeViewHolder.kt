package com.fsck.k9.ui.messagelist.item

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.recyclerview.widget.RecyclerView
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import net.thunderbird.components.ui.bolt.molecule.notification.NotificationActionButton
import net.thunderbird.components.ui.bolt.organism.banner.inline.InfoBannerInlineNotificationCard
import net.thunderbird.components.ui.bolt.theme.BoltTheme
import net.thunderbird.core.ui.theme.api.FeatureThemeProvider

/**
 * A notice shown above search results, e.g. about a typo in the query.
 */
data class SearchNoticeUi(
    val title: String,
    val text: String,
    val action: SearchNoticeAction?,
)

/**
 * What a notice offers to do about the search.
 */
sealed interface SearchNoticeAction {
    val label: String

    /**
     * Runs [query] instead of the current search, e.g. with a typo fixed.
     */
    data class Search(override val label: String, val query: String) : SearchNoticeAction

    /**
     * Searches the searched folders on the server, see [com.fsck.k9.search.ServerFolderSearch].
     */
    data class SearchServer(override val label: String) : SearchNoticeAction
}

class SearchNoticeViewHolder(
    private val view: ComposeView,
    private val themeProvider: FeatureThemeProvider,
    private val onActionClick: (SearchNoticeAction) -> Unit,
) : MessageListViewHolder(view) {
    init {
        view.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    }

    fun bind(notices: List<SearchNoticeUi>) {
        view.setContent {
            themeProvider.WithTheme {
                SearchNotices(notices = notices.toImmutableList(), onActionClick = onActionClick)
            }
        }
    }
}

@Composable
private fun SearchNotices(
    notices: ImmutableList<SearchNoticeUi>,
    onActionClick: (SearchNoticeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = BoltTheme.spacings.half, horizontal = BoltTheme.spacings.double),
        verticalArrangement = Arrangement.spacedBy(BoltTheme.spacings.half),
    ) {
        notices.forEach { notice ->
            InfoBannerInlineNotificationCard(
                title = notice.title,
                supportingText = notice.text,
                actions = {
                    notice.action?.let { action ->
                        NotificationActionButton(
                            text = action.label,
                            onClick = { onActionClick(action) },
                        )
                    }
                },
            )
        }
    }
}
