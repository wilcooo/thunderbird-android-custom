package com.fsck.k9.search

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.fsck.k9.FakeLegacyAccount
import com.fsck.k9.mail.search.SearchQueryParser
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
                SearchableFolder(id = 10, name = "Receipts", serverId = "INBOX.Receipts"),
                SearchableFolder(id = 11, name = "Old Stuff", serverId = "Old Stuff"),
                SearchableFolder(id = 12, name = "Sent Items", serverId = "Sent Items"),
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
            SearchFolderScope(isAnywhere = false, folderIds = listOf(2L), excludedFolderIds = listOf(3L, 4L)),
        )
    }

    @Test
    fun `other names should resolve to folders by name or server ID, ignoring case`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:receipts -in:\"old stuff\" -in:inbox.receipts"), account)

        // Assert
        assertThat(result).isEqualTo(
            SearchFolderScope(isAnywhere = false, folderIds = listOf(10L), excludedFolderIds = listOf(11L, 10L)),
        )
    }

    @Test
    fun `role without special folder should fall back to a folder name`() {
        // Act
        val result = testSubject.resolve(parser.parse("in:archive in:\"sent items\""), account)

        // Assert
        assertThat(result.folderIds).isEqualTo(listOf(12L))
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
                excludedFolderIds = listOf(3L),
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
        val ROLE_FOLDER_IDS = mapOf(
            FolderRole.INBOX to 1L,
            FolderRole.SENT to 2L,
            FolderRole.TRASH to 3L,
            FolderRole.SPAM to 4L,
        )
    }
}
