package com.fsck.k9.search

import com.fsck.k9.mail.search.SearchQuery
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderRole

/**
 * Resolves the `in:` terms of a [SearchQuery] to folders of an account.
 *
 * A term names a special folder by role (`in:sent`, `in:trash`, …) or any folder by its name (`in:receipts`).
 * `in:anywhere` (or `in:all`, `in:everywhere`) searches all folders. Terms that don't name a folder of the account are
 * ignored, and listed in [SearchFolderScope.unknownFolderNames].
 */
class SearchFolderResolver(
    private val getFolderIdForRole: (LegacyAccount, FolderRole) -> FolderId?,
    private val getFolders: (AccountId) -> List<SearchableFolder>,
) {
    fun resolve(query: SearchQuery, account: LegacyAccount): SearchFolderScope {
        val folders by lazy { getFolders(account.id) }
        var isAnywhere = false
        val folderIds = mutableListOf<FolderId>()
        val excludedFolderIds = mutableListOf<FolderId>()
        val unknownFolderNames = mutableListOf<String>()

        for (term in query.folders) {
            if (term.name in ANYWHERE_NAMES) {
                isAnywhere = isAnywhere || !term.isNegated
            } else {
                val folderId = ROLE_NAMES[term.name]?.let { role -> getFolderIdForRole(account, role) }
                    ?: folders.firstOrNull { folder -> folder.matches(term.name) }?.id
                val targetIds = if (term.isNegated) excludedFolderIds else folderIds
                if (folderId != null) targetIds.add(folderId) else unknownFolderNames.add(term.name)
            }
        }

        return SearchFolderScope(isAnywhere, folderIds, excludedFolderIds, unknownFolderNames)
    }

    private fun SearchableFolder.matches(name: String): Boolean {
        return this.name.equals(name, ignoreCase = true) || serverId.equals(name, ignoreCase = true)
    }

    private companion object {
        val ANYWHERE_NAMES = setOf("anywhere", "all", "everywhere")

        val ROLE_NAMES = mapOf(
            "inbox" to FolderRole.INBOX,
            "sent" to FolderRole.SENT,
            "draft" to FolderRole.DRAFTS,
            "drafts" to FolderRole.DRAFTS,
            "trash" to FolderRole.TRASH,
            "bin" to FolderRole.TRASH,
            "spam" to FolderRole.SPAM,
            "junk" to FolderRole.SPAM,
            "archive" to FolderRole.ARCHIVE,
            "archives" to FolderRole.ARCHIVE,
            "outbox" to FolderRole.OUTBOX,
        )
    }
}

data class SearchableFolder(
    val id: FolderId,
    val name: String,
    val serverId: String?,
    val isLocalOnly: Boolean = false,
    val isSyncEnabled: Boolean = true,
)

/**
 * The folders a search is limited to.
 *
 * @property isAnywhere `true` if the query asked to search all folders.
 * @property folderIds The folders the query asked to search in.
 * @property excludedFolderIds The folders the query asked to leave out.
 * @property unknownFolderNames The names of the `in:` terms that don't name a folder of the account.
 */
data class SearchFolderScope(
    val isAnywhere: Boolean,
    val folderIds: List<FolderId>,
    val excludedFolderIds: List<FolderId>,
    val unknownFolderNames: List<String> = emptyList(),
) {
    /**
     * `true` if the query doesn't say which folders to search, so the default should be used.
     */
    val isUnspecified: Boolean get() = !isAnywhere && folderIds.isEmpty()
}
