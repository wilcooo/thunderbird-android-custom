package com.fsck.k9.search

import net.thunderbird.feature.mail.folder.api.Folder

/**
 * Something the user should know about a search, shown above its results. See [SearchNoticeProvider].
 */
sealed interface SearchNotice {
    /**
     * A query the user can run instead, e.g. with a typo fixed, or `null` if there's none.
     */
    val betterQuery: String?

    /**
     * The search didn't look in all folders.
     */
    data class SearchedFolders(
        val folders: List<Folder>,
        override val betterQuery: String,
    ) : SearchNotice

    /**
     * An `in:` term doesn't name a folder of the account.
     *
     * @property name The name used in the query.
     * @property suggestion The most similar folder name or role, e.g. `receipts`, or `null` if none is similar.
     */
    data class UnknownFolder(
        val name: String,
        val suggestion: String?,
        override val betterQuery: String?,
    ) : SearchNotice

    /**
     * Text that looks like an operator, but isn't one, so it was searched as text.
     *
     * @property text The text as it was searched, e.g. `form:bob`.
     * @property operator The name of the operator, e.g. `form`.
     * @property suggestion The most similar operator name, e.g. `from`, or `null` if none is similar.
     */
    data class UnknownOperator(
        val text: String,
        val operator: String,
        val suggestion: String?,
        override val betterQuery: String?,
    ) : SearchNotice

    /**
     * An operator with a value it doesn't support, so it was searched as text.
     *
     * @property text The text as it was searched, e.g. `is:unred`.
     * @property operator The name of the operator, e.g. `is`.
     * @property suggestion The most similar supported value, e.g. `unread`, or `null` if none is similar.
     */
    data class InvalidValue(
        val text: String,
        val operator: String,
        val suggestion: String?,
        override val betterQuery: String?,
    ) : SearchNotice

    /**
     * Folders that the search looked in, but that aren't synced, so the phone may not have all their messages.
     */
    data class UnsyncedFolders(val folders: List<Folder>) : SearchNotice {
        override val betterQuery: String? = null
    }
}

/**
 * The [SearchNotice]s of a search.
 */
data class SearchNotices(val notices: List<SearchNotice>) {
    /**
     * Returns the notices to show. Which folders were searched is only worth mentioning if nothing was found, or if
     * there are other notices.
     */
    fun visibleNotices(hasResults: Boolean): List<SearchNotice> {
        val isOnlyFolders = notices.all { it is SearchNotice.SearchedFolders }
        return if (hasResults && isOnlyFolders) emptyList() else notices
    }
}
