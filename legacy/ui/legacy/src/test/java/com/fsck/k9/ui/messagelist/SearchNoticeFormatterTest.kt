package com.fsck.k9.ui.messagelist

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.k9mail.legacy.ui.folder.FolderNameFormatter
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.fsck.k9.search.SearchNotice
import com.fsck.k9.ui.messagelist.item.SearchNoticeAction
import com.fsck.k9.ui.messagelist.item.SearchNoticeUi
import net.thunderbird.core.android.testing.RobolectricTest
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.mail.folder.api.Folder
import org.junit.Test

class SearchNoticeFormatterTest : RobolectricTest() {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val testSubject = SearchNoticeFormatter(context.resources, FolderNameFormatter(context.resources))

    @Test
    fun `notices should explain the problem and offer the better query`() {
        // Arrange
        val notices = listOf(
            SearchNotice.UnknownFolder(name = "recipts", suggestion = "Receipts", betterQuery = "in:Receipts"),
            SearchNotice.UnknownOperator(
                text = "form:bob",
                operator = "form",
                suggestion = "from",
                betterQuery = "from:bob",
            ),
            SearchNotice.InvalidValue(
                text = "is:unred",
                operator = "is",
                suggestion = "unread",
                betterQuery = "is:unread",
            ),
            SearchNotice.InvalidValue(text = "from:", operator = "from", suggestion = null, betterQuery = null),
            SearchNotice.SearchedFolders(folders = listOf(INBOX), betterQuery = "bob in:anywhere"),
        )

        // Act
        val result = testSubject.format(notices)

        // Assert
        assertThat(result).containsExactly(
            SearchNoticeUi(
                title = "There's no folder named “recipts”",
                text = "Did you mean “Receipts”?",
                action = SearchNoticeAction.Search(label = "Search in Receipts", query = "in:Receipts"),
            ),
            SearchNoticeUi(
                title = "“form:” isn't a search operator",
                text = "It was searched for as text: “form:bob”. Did you mean from:?",
                action = SearchNoticeAction.Search(label = "Use from:", query = "from:bob"),
            ),
            SearchNoticeUi(
                title = "“is:unred” isn't valid",
                text = "Use is:unread, is:read, is:starred or is:unstarred.",
                action = SearchNoticeAction.Search(label = "Use is:unread", query = "is:unread"),
            ),
            SearchNoticeUi(
                title = "“from:” isn't valid",
                text = "Put what to search for right after from:, without a space.",
                action = null,
            ),
            SearchNoticeUi(
                title = "Searched only in Inbox",
                text = "Messages in other folders weren't searched.",
                action = SearchNoticeAction.Search(label = "Search all folders", query = "bob in:anywhere"),
            ),
        )
    }

    @Test
    fun `long folder lists should be shortened`() {
        // Arrange
        val folders = (1..6).map { number ->
            Folder(id = FolderIdFactory.create(), name = "F$number", type = FolderType.REGULAR, isLocalOnly = false)
        }

        // Act
        val result = testSubject.format(listOf(SearchNotice.UnsyncedFolders(folders)))

        // Assert
        assertThat(result).containsExactly(
            SearchNoticeUi(
                title = "6 folders aren't synced",
                text = "Search only finds messages that are on this phone, and these folders don't sync: " +
                    "F1, F2, F3 and 3 more. To include a folder, turn on Enable sync in its folder settings.",
                action = null,
            ),
        )
    }

    @Test
    fun `unsynced folders should offer to search on the server if possible`() {
        // Arrange
        val serverSearchSubject = SearchNoticeFormatter(
            context.resources,
            FolderNameFormatter(context.resources),
            canSearchServer = true,
        )

        // Act
        val result = serverSearchSubject.format(listOf(SearchNotice.UnsyncedFolders(listOf(INBOX))))

        // Assert
        assertThat(result.single().action).isEqualTo(SearchNoticeAction.SearchServer(label = "Search on server"))
    }

    private companion object {
        val INBOX = Folder(id = FolderIdFactory.create(), name = "INBOX", type = FolderType.INBOX, isLocalOnly = false)
    }
}
