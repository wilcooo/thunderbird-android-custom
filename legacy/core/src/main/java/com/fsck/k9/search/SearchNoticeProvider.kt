package com.fsck.k9.search

import app.k9mail.legacy.mailstore.FolderTypeMapper
import com.fsck.k9.mail.search.SearchQuery
import com.fsck.k9.mail.search.SearchQueryParser
import com.fsck.k9.mail.search.SearchTerm
import net.thunderbird.core.android.account.LegacyAccount
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderType
import net.thunderbird.feature.mail.folder.api.Folder

/**
 * Explains a search: which folders it looked in, whether they're synced, and which parts of the query it didn't
 * understand, with a corrected query where possible.
 */
class SearchNoticeProvider(
    private val searchQueryParser: SearchQueryParser,
    private val searchFolderResolver: SearchFolderResolver,
    private val getFolders: (AccountId) -> List<SearchableFolder>,
) {
    /**
     * @param query The query as the user entered it.
     * @param account The account that was searched, or `null` if several accounts were searched.
     * @param searchedFolderIds The folders that were searched, or an empty list if all folders were searched.
     */
    fun getNotices(query: String, account: LegacyAccount?, searchedFolderIds: List<FolderId>): SearchNotices {
        val parsedQuery = searchQueryParser.parse(query)

        val notices = buildList {
            addAll(getTextNotices(query, parsedQuery))
            if (account != null) {
                addAll(getFolderNotices(query, parsedQuery, account, searchedFolderIds))
            }
        }

        return SearchNotices(notices)
    }

    /**
     * Returns the folders a search looks in that are on the server, to search them there too. Like for
     * [SearchNotice.UnsyncedFolders], a search in all folders leaves out trash, spam and excluded folders.
     *
     * @param query The query as the user entered it.
     * @param account The account that was searched.
     * @param searchedFolderIds The folders that were searched, or an empty list if all folders were searched.
     */
    fun getServerSearchFolderIds(
        query: String,
        account: LegacyAccount,
        searchedFolderIds: List<FolderId>,
    ): List<FolderId> {
        val scope = searchFolderResolver.resolve(searchQueryParser.parse(query), account)
        return searchedFolders(scope, getFolders(account.id), account, searchedFolderIds)
            .filter { folder -> !folder.isLocalOnly }
            .map { folder -> folder.id }
    }

    private fun getTextNotices(query: String, parsedQuery: SearchQuery): List<SearchNotice> {
        return parsedQuery.clauses.flatten()
            .filterIsInstance<SearchTerm.Text>()
            .filter { term -> !term.isPhrase }
            .mapNotNull { term -> getTextNotice(query, term.text) }
            .distinct()
    }

    private fun getTextNotice(query: String, text: String): SearchNotice? {
        val match = OPERATOR_LIKE_REGEX.matchEntire(text) ?: return null
        val operator = match.groupValues[1].lowercase()
        val value = match.groupValues[2].trim('"')

        return when {
            operator in NOT_OPERATORS -> null

            operator in SearchQueryParser.OPERATORS -> {
                val suggestion = OPERATOR_VALUES[operator]?.let { values -> findSimilar(value.lowercase(), values) }
                SearchNotice.InvalidValue(
                    text = text,
                    operator = operator,
                    suggestion = suggestion,
                    betterQuery = suggestion?.let { replaceToken(query, text, "$operator:$it") },
                )
            }

            else -> {
                val suggestion = findSimilar(operator, SearchQueryParser.OPERATORS)
                SearchNotice.UnknownOperator(
                    text = text,
                    operator = operator,
                    suggestion = suggestion,
                    betterQuery = suggestion?.let { replaceToken(query, text, "$it:${match.groupValues[2]}") },
                )
            }
        }
    }

    private fun getFolderNotices(
        query: String,
        parsedQuery: SearchQuery,
        account: LegacyAccount,
        searchedFolderIds: List<FolderId>,
    ): List<SearchNotice> {
        val scope = searchFolderResolver.resolve(parsedQuery, account)
        val folders = getFolders(account.id)
        val isAllFolders = searchedFolderIds.isEmpty()

        val unknownFolderNotices = scope.unknownFolderNames.distinct().map { name ->
            val suggestion = findSimilar(name, folders.map { it.name.lowercase() } + ROLE_NAMES)?.let { similarName ->
                folders.firstOrNull { it.name.equals(similarName, ignoreCase = true) }?.name ?: similarName
            }
            SearchNotice.UnknownFolder(
                name = name,
                suggestion = suggestion,
                betterQuery = suggestion?.let { replaceFolderToken(query, name, it) },
            )
        }

        val searchedFolders = searchedFolders(scope, folders, account, searchedFolderIds)

        val searchedFoldersNotice = if (isAllFolders) {
            null
        } else {
            SearchNotice.SearchedFolders(
                folders = searchedFolders.map { it.toFolder(account) },
                betterQuery = searchAllFoldersQuery(query),
            )
        }

        val unsyncedFolders = searchedFolders.filter { !it.isLocalOnly && !it.isSyncEnabled }
        val unsyncedFoldersNotice = if (unsyncedFolders.isEmpty()) {
            null
        } else {
            SearchNotice.UnsyncedFolders(unsyncedFolders.map { it.toFolder(account) })
        }

        return unknownFolderNotices + listOfNotNull(searchedFoldersNotice, unsyncedFoldersNotice)
    }

    private fun searchedFolders(
        scope: SearchFolderScope,
        folders: List<SearchableFolder>,
        account: LegacyAccount,
        searchedFolderIds: List<FolderId>,
    ): List<SearchableFolder> {
        return if (searchedFolderIds.isEmpty()) {
            // Trash and spam rarely matter, and are often not synced on purpose.
            val ignoredFolderIds = scope.excludedFolderIds + listOfNotNull(account.trashFolderId, account.spamFolderId)
            folders.filter { it.id !in ignoredFolderIds }
        } else {
            folders.filter { it.id in searchedFolderIds }
        }
    }

    private fun SearchableFolder.toFolder(account: LegacyAccount): Folder {
        // The only local folder without a role of its own is the outbox.
        val type = FolderTypeMapper.folderTypeOf(account, id)
            .let { type -> if (type == FolderType.REGULAR && isLocalOnly) FolderType.OUTBOX else type }
        return Folder(id = id, name = name, type = type, isLocalOnly = isLocalOnly)
    }

    /**
     * Returns the query with its `in:` terms replaced by `in:anywhere`. Excluded folders (`-in:`) stay excluded.
     */
    private fun searchAllFoldersQuery(query: String): String {
        val queryWithoutFolders = FOLDER_TOKEN_REGEX
            .replace(query) { match -> if (match.groupValues[1].isEmpty()) " " else match.value }
            .trim()
            .replace(WHITESPACE_REGEX, " ")
        return "$queryWithoutFolders in:anywhere".trim()
    }

    /**
     * Returns the query with the `in:` term for [name] (lowercase) changed to [newName].
     */
    private fun replaceFolderToken(query: String, name: String, newName: String): String? {
        val value = FOLDER_TOKEN_REGEX.findAll(query)
            .firstOrNull { match -> match.groupValues[3].trim('"').lowercase() == name }
            ?.groups?.get(3) ?: return null

        val unquotedName = newName.replace("\"", "")
        val quotedName = if (unquotedName.any { it.isWhitespace() }) "\"$unquotedName\"" else unquotedName
        return query.replaceRange(value.range, quotedName)
    }

    /**
     * Returns the query with the first token that's exactly [text] replaced by [replacement], or `null` if there's no
     * such token.
     */
    private fun replaceToken(query: String, text: String, replacement: String): String? {
        val match = Regex("""(?<=^|\s|-)${Regex.escape(text)}(?=\s|$)""").find(query) ?: return null
        return query.replaceRange(match.range, replacement)
    }

    /**
     * Returns the candidate that's most similar to [text]: one that starts with it, or one that's at most a typo or
     * two away. Returns `null` if no candidate is similar enough, or if [text] is one of the candidates.
     */
    private fun findSimilar(text: String, candidates: Collection<String>): String? {
        if (text.isEmpty() || text in candidates) return null

        val maxDistance = when {
            text.length < MIN_LENGTH_FOR_ONE_TYPO -> 0
            text.length < MIN_LENGTH_FOR_TWO_TYPOS -> 1
            else -> 2
        }

        return candidates
            .map { candidate ->
                val distance = if (text.length >= MIN_PREFIX_LENGTH && candidate.startsWith(text)) {
                    1
                } else {
                    editDistance(text, candidate)
                }
                candidate to distance
            }
            .filter { (_, distance) -> distance in 1..maxDistance }
            .minByOrNull { (_, distance) -> distance }
            ?.first
    }

    private companion object {
        const val MIN_LENGTH_FOR_ONE_TYPO = 3
        const val MIN_LENGTH_FOR_TWO_TYPOS = 6
        const val MIN_PREFIX_LENGTH = 3

        /**
         * Text like `word:value`, which might be meant as an operator.
         */
        val OPERATOR_LIKE_REGEX = Regex("""([A-Za-z_]+):(.*)""")

        /**
         * Text before a colon that isn't meant as an operator, e.g. in links or subjects.
         */
        val NOT_OPERATORS = setOf("http", "https", "mailto", "tel", "ftp", "file", "re", "fw", "fwd", "aw", "wg", "sv")

        /**
         * The values supported by operators with a fixed set of values, see [SearchQueryParser].
         */
        val OPERATOR_VALUES = mapOf(
            "is" to setOf("unread", "read", "starred", "unstarred", "flagged", "unflagged"),
            "has" to setOf("attachment"),
        )

        val ROLE_NAMES = setOf("inbox", "sent", "drafts", "trash", "spam", "archive", "anywhere")

        /**
         * An `in:` or `label:` term, possibly excluded. Group 3 is the folder name, possibly quoted.
         */
        val FOLDER_TOKEN_REGEX = Regex("""(?<=^|\s)(-?)(in|label):("[^"]*"?|\S*)""", RegexOption.IGNORE_CASE)

        val WHITESPACE_REGEX = Regex("""\s+""")
    }
}

/**
 * The number of insertions, deletions, substitutions, and swaps of neighboring characters that turn [a] into [b].
 */
internal fun editDistance(a: String, b: String): Int {
    val distances = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else i } }

    for (i in 1..a.length) {
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var distance = minOf(distances[i - 1][j] + 1, distances[i][j - 1] + 1, distances[i - 1][j - 1] + cost)
            val isSwap = i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]
            if (isSwap) {
                distance = minOf(distance, distances[i - 2][j - 2] + 1)
            }
            distances[i][j] = distance
        }
    }

    return distances[a.length][b.length]
}
