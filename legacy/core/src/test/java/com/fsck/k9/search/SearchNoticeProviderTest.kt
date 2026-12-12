package com.fsck.k9.search

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.search.SearchQueryParser
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.folder.FolderRole
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.mail.folder.api.Folder
import org.junit.Test

class SearchNoticeProviderTest {
    private val account = FakeLegacyAccount.ACCOUNT.copy(
        inboxFolderId = INBOX.id,
        sentFolderId = SENT.id,
        trashFolderId = TRASH.id,
        spamFolderId = SPAM.id,
    )
    private var folders = listOf(INBOX, SENT, TRASH, SPAM, RECEIPTS, OLD_STUFF, OUTBOX)
    private val folderIdsByRole = mapOf(
        FolderRole.INBOX to INBOX.id,
        FolderRole.SENT to SENT.id,
        FolderRole.TRASH to TRASH.id,
        FolderRole.SPAM to SPAM.id,
    )
    private val parser = SearchQueryParser()
    private val testSubject = SearchNoticeProvider(
        searchQueryParser = parser,
        searchFolderResolver = SearchFolderResolver(
            getFolderIdForRole = { _, role -> folderIdsByRole[role] },
            getFolders = { folders },
        ),
        getFolders = { folders },
    )

    @Test
    fun `valid search of all synced folders should have no notices`() {
        // Arrange
        folders = listOf(INBOX, RECEIPTS, OUTBOX)

        // Act
        val result = testSubject.getNotices("from:bob is:unread in:anywhere", account, searchedFolderIds = emptyList())

        // Assert
        assertThat(result.notices).isEmpty()
    }

    @Test
    fun `search in one folder should say so and offer to search all folders, keeping excluded folders`() {
        // Act
        val result = testSubject.getNotices("invoice in:sent -in:trash", account, searchedFolderIds = listOf(SENT.id))

        // Assert
        assertThat(result.notices).containsExactly(
            SearchNotice.SearchedFolders(
                folders = listOf(Folder(SENT.id, "Sent", FolderType.SENT, isLocalOnly = false)),
                betterQuery = "invoice -in:trash in:anywhere",
            ),
            SearchNotice.UnsyncedFolders(listOf(Folder(SENT.id, "Sent", FolderType.SENT, isLocalOnly = false))),
        )
    }

    @Test
    fun `searched folders should only be shown without results or with other notices`() {
        // Arrange
        val notices = testSubject.getNotices("invoice", account, searchedFolderIds = listOf(INBOX.id))
        val noticesWithTypo = testSubject.getNotices("is:unred", account, searchedFolderIds = listOf(INBOX.id))

        // Act
        val withoutResults = notices.visibleNotices(hasResults = false)
        val withResults = notices.visibleNotices(hasResults = true)
        val withResultsAndTypo = noticesWithTypo.visibleNotices(hasResults = true)

        // Assert
        assertThat(withoutResults).isEqualTo(notices.notices)
        assertThat(withResults).isEmpty()
        assertThat(withResultsAndTypo).isEqualTo(noticesWithTypo.notices)
    }

    @Test
    fun `unknown folder should suggest the most similar folder or role`() {
        // Act
        val result = testSubject.getNotices("bill in:recipts", account, searchedFolderIds = listOf(INBOX.id))
        val roleResult = testSubject.getNotices("in:snet", account, searchedFolderIds = listOf(INBOX.id))
        val quotedResult = testSubject.getNotices("in:\"old stuf\"", account, searchedFolderIds = listOf(INBOX.id))
        val unrelatedResult = testSubject.getNotices("in:xyz", account, searchedFolderIds = listOf(INBOX.id))

        // Assert
        assertThat(result.notices.first()).isEqualTo(
            SearchNotice.UnknownFolder(name = "recipts", suggestion = "Receipts", betterQuery = "bill in:Receipts"),
        )
        assertThat(roleResult.notices.first()).isEqualTo(
            SearchNotice.UnknownFolder(name = "snet", suggestion = "Sent", betterQuery = "in:Sent"),
        )
        assertThat(quotedResult.notices.first()).isEqualTo(
            SearchNotice.UnknownFolder(name = "old stuf", suggestion = "Old Stuff", betterQuery = "in:\"Old Stuff\""),
        )
        assertThat(unrelatedResult.notices.first()).isEqualTo(
            SearchNotice.UnknownFolder(name = "xyz", suggestion = null, betterQuery = null),
        )
    }

    @Test
    fun `unknown operator should be reported with the most similar operator`() {
        // Act
        val result = testSubject.getNotices("form:bob -subjet:hi note: http://example.com", null, emptyList())

        // Assert
        assertThat(result.notices).containsExactly(
            SearchNotice.UnknownOperator(
                text = "form:bob",
                operator = "form",
                suggestion = "from",
                betterQuery = "from:bob -subjet:hi note: http://example.com",
            ),
            SearchNotice.UnknownOperator(
                text = "subjet:hi",
                operator = "subjet",
                suggestion = "subject",
                betterQuery = "form:bob -subject:hi note: http://example.com",
            ),
            SearchNotice.UnknownOperator(text = "note:", operator = "note", suggestion = null, betterQuery = null),
        )
    }

    @Test
    fun `invalid operator value should be reported with the most similar value`() {
        // Act
        val result = testSubject.getNotices("is:unred has:attachement after:2024/13/01 from:", null, emptyList())

        // Assert
        assertThat(result.notices).containsExactly(
            SearchNotice.InvalidValue(
                text = "is:unred",
                operator = "is",
                suggestion = "unread",
                betterQuery = "is:unread has:attachement after:2024/13/01 from:",
            ),
            SearchNotice.InvalidValue(
                text = "has:attachement",
                operator = "has",
                suggestion = "attachment",
                betterQuery = "is:unred has:attachment after:2024/13/01 from:",
            ),
            SearchNotice.InvalidValue(
                text = "after:2024/13/01",
                operator = "after",
                suggestion = null,
                betterQuery = null,
            ),
            SearchNotice.InvalidValue(text = "from:", operator = "from", suggestion = null, betterQuery = null),
        )
    }

    @Test
    fun `unsynced folders should be listed, but not trash, spam, or local folders when searching all folders`() {
        // Act
        val allFolders = testSubject.getNotices("bob", account, searchedFolderIds = emptyList())
        val trash = testSubject.getNotices("bob in:trash", account, searchedFolderIds = listOf(TRASH.id))

        // Assert
        assertThat(allFolders.notices).containsExactly(
            SearchNotice.UnsyncedFolders(
                listOf(
                    Folder(SENT.id, "Sent", FolderType.SENT, isLocalOnly = false),
                    Folder(OLD_STUFF.id, "Old Stuff", FolderType.REGULAR, isLocalOnly = false),
                ),
            ),
        )
        assertThat(trash.notices.last()).isEqualTo(
            SearchNotice.UnsyncedFolders(listOf(Folder(TRASH.id, "Trash", FolderType.TRASH, isLocalOnly = false))),
        )
    }

    @Test
    fun `server search should search the searched folders that are on the server`() {
        // Act
        val allFolders = testSubject.getServerSearchFolderIds(
            "bob -in:receipts",
            account,
            searchedFolderIds = emptyList(),
        )
        val someFolders = testSubject.getServerSearchFolderIds(
            "bob in:trash in:outbox",
            account,
            searchedFolderIds = listOf(TRASH.id, OUTBOX.id),
        )

        // Assert
        assertThat(allFolders).containsExactly(INBOX.id, SENT.id, OLD_STUFF.id)
        assertThat(someFolders).containsExactly(TRASH.id)
    }

    @Test
    fun `search of several accounts should only report problems with the query, not with folders`() {
        // Act
        val result = testSubject.getNotices("form:bob in:nothing", account = null, searchedFolderIds = emptyList())

        // Assert
        assertThat(result.notices).containsExactly(
            SearchNotice.UnknownOperator(
                text = "form:bob",
                operator = "form",
                suggestion = "from",
                betterQuery = "from:bob in:nothing",
            ),
        )
    }

    @Test
    fun `edit distance should count a swap of neighboring characters as one edit`() {
        // Act
        val results = listOf(
            editDistance("form", "from"),
            editDistance("unred", "unread"),
            editDistance("", "abc"),
            editDistance("same", "same"),
        )

        // Assert
        assertThat(results).isEqualTo(listOf(1, 1, 3, 0))
    }

    private companion object {
        val INBOX = SearchableFolder(id = FolderIdFactory.create(), name = "INBOX", serverId = "INBOX")
        val SENT = SearchableFolder(
            id = FolderIdFactory.create(),
            name = "Sent",
            serverId = "Sent",
            isSyncEnabled = false,
        )
        val TRASH = SearchableFolder(
            id = FolderIdFactory.create(),
            name = "Trash",
            serverId = "Trash",
            isSyncEnabled = false,
        )
        val SPAM = SearchableFolder(
            id = FolderIdFactory.create(),
            name = "Spam",
            serverId = "Spam",
            isSyncEnabled = false,
        )
        val RECEIPTS = SearchableFolder(id = FolderIdFactory.create(), name = "Receipts", serverId = "Receipts")
        val OLD_STUFF = SearchableFolder(
            id = FolderIdFactory.create(),
            name = "Old Stuff",
            serverId = "Old Stuff",
            isSyncEnabled = false,
        )
        val OUTBOX = SearchableFolder(
            id = FolderIdFactory.create(),
            name = "Outbox",
            serverId = null,
            isLocalOnly = true,
            isSyncEnabled = false,
        )
    }
}
