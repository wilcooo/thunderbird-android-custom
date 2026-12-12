package com.fsck.k9.search

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.search.SearchQueryParser
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import net.thunderbird.feature.mail.folder.FolderRole
import org.junit.Test

class SearchFolderResolverTest {
    private val account = FakeLegacyAccount.ACCOUNT
    private val parser = SearchQueryParser()
    private var folderLookups = 0
    private val testSubject = SearchFolderResolver(
        getFolderIdForRole = { _, role -> ROLE_FOLDER_IDS[role] },
        getFolders = {
            folderLookups++
            listOf(
                SearchableFolder(id = folderId(10), name = "Receipts", serverId = "INBOX.Receipts"),
                SearchableFolder(id = folderId(11), name = "Old Stuff", serverId = "Old Stuff"),
                SearchableFolder(id = folderId(12), name = "Sent Items", serverId = "Sent Items"),
            )
        },
    )

    @Test
    fun `query without folder terms should be unspecified and not look up folders`() {
        // Act
        val result = testSubject.resolve(parser.parse("from:bob"), account)

        // Assert
        assertThat(result.isUnspecified).isEqualTo(true)
        assertThat(folderLookups).isEqualTo(0)
    }

    @Test
    fun `roles should resolve to special folders`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:sent -in:bin -in:junk"), account)

        // Assert
        assertThat(result).isEqualTo(
            SearchFolderScope(
                isAnywhere = false,
                folderIds = listOf(folderId(2)),
                excludedFolderIds = listOf(folderId(3), folderId(4)),
            ),
        )
    }

    @Test
    fun `other names should resolve to folders by name or server ID, ignoring case`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:receipts -in:\"old stuff\" -in:inbox.receipts"), account)

        // Assert
        assertThat(result).isEqualTo(
            SearchFolderScope(
                isAnywhere = false,
                folderIds = listOf(folderId(10)),
                excludedFolderIds = listOf(folderId(11), folderId(10)),
            ),
        )
    }

    @Test
    fun `role without special folder should fall back to a folder name`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:archive in:\"sent items\""), account)

        // Assert
        assertThat(result.folderIds).isEqualTo(listOf(folderId(12)))
    }

    @Test
    fun `anywhere should search all folders and unknown folders should be ignored`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:anywhere -in:trash in:doesnotexist"), account)

        // Assert
        assertThat(result).isEqualTo(
            SearchFolderScope(
                isAnywhere = true,
                folderIds = emptyList(),
                excludedFolderIds = listOf(folderId(3)),
                unknownFolderNames = listOf("doesnotexist"),
            ),
        )
        assertThat(result.isUnspecified).isEqualTo(false)
    }

    @Test
    fun `all and everywhere should mean the same as anywhere`() {
        // Act
        val results = listOf("in:all", "in:everywhere").map { query ->
            testSubject.resolve(parser.parse(query), account)
        }

        // Assert
        assertThat(results.map { it.isAnywhere }).isEqualTo(listOf(true, true))
    }

    private companion object {
        val FOLDER_IDS = List(size = 13) { FolderIdFactory.create() }

        fun folderId(number: Int): FolderId = FOLDER_IDS[number]

        val ROLE_FOLDER_IDS = mapOf(
            FolderRole.INBOX to folderId(1),
            FolderRole.SENT to folderId(2),
            FolderRole.TRASH to folderId(3),
            FolderRole.SPAM to folderId(4),
        )
    }
}
