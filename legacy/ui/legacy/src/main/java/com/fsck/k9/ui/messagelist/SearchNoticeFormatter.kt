package com.fsck.k9.ui.messagelist

import android.content.res.Resources
import app.k9mail.legacy.ui.folder.FolderNameFormatter
import com.fsck.k9.search.SearchNotice
import com.fsck.k9.ui.R
import com.fsck.k9.ui.messagelist.item.SearchNoticeAction
import com.fsck.k9.ui.messagelist.item.SearchNoticeUi
import net.thunderbird.feature.mail.folder.api.Folder

/**
 * Turns [SearchNotice]s into the texts shown above search results.
 */
class SearchNoticeFormatter(
    private val resources: Resources,
    private val folderNameFormatter: FolderNameFormatter,
    private val canSearchServer: Boolean = false,
) {
    fun format(notices: List<SearchNotice>): List<SearchNoticeUi> = notices.map(::format)

    private fun format(notice: SearchNotice): SearchNoticeUi = when (notice) {
        is SearchNotice.SearchedFolders -> SearchNoticeUi(
            title = resources.getString(R.string.search_notice_searched_folders_title, folderList(notice.folders)),
            text = resources.getString(R.string.search_notice_searched_folders_text),
            action = searchAction(
                label = resources.getString(R.string.search_notice_search_all_folders_action),
                query = notice.betterQuery,
            ),
        )

        is SearchNotice.UnknownFolder -> SearchNoticeUi(
            title = resources.getString(R.string.search_notice_unknown_folder_title, notice.name),
            text = if (notice.suggestion != null) {
                resources.getString(R.string.search_notice_unknown_folder_suggestion_text, notice.suggestion)
            } else {
                resources.getString(R.string.search_notice_unknown_folder_text)
            },
            action = searchAction(
                label = notice.suggestion?.let { suggestion ->
                    resources.getString(R.string.search_notice_unknown_folder_action, suggestion)
                },
                query = notice.betterQuery,
            ),
        )

        is SearchNotice.UnknownOperator -> SearchNoticeUi(
            title = resources.getString(R.string.search_notice_unknown_operator_title, "${notice.operator}:"),
            text = if (notice.suggestion != null) {
                resources.getString(
                    R.string.search_notice_unknown_operator_suggestion_text,
                    notice.text,
                    "${notice.suggestion}:",
                )
            } else {
                resources.getString(R.string.search_notice_unknown_operator_text, notice.text)
            },
            action = searchAction(
                label = notice.suggestion?.let { resources.getString(R.string.search_notice_use_action, "$it:") },
                query = notice.betterQuery,
            ),
        )

        is SearchNotice.InvalidValue -> SearchNoticeUi(
            title = resources.getString(R.string.search_notice_invalid_value_title, notice.text),
            text = invalidValueHint(notice.operator),
            action = searchAction(
                label = notice.suggestion?.let {
                    resources.getString(R.string.search_notice_use_action, "${notice.operator}:$it")
                },
                query = notice.betterQuery,
            ),
        )

        is SearchNotice.UnsyncedFolders -> formatUnsyncedFolders(notice)
    }

    private fun formatUnsyncedFolders(notice: SearchNotice.UnsyncedFolders) = SearchNoticeUi(
        title = resources.getQuantityString(
            R.plurals.search_notice_unsynced_folders_title,
            notice.folders.size,
            notice.folders.size,
        ),
        text = resources.getString(R.string.search_notice_unsynced_folders_text, folderList(notice.folders)),
        action = if (canSearchServer) {
            SearchNoticeAction.SearchServer(resources.getString(R.string.search_notice_search_server_action))
        } else {
            null
        },
    )

    private fun searchAction(label: String?, query: String?): SearchNoticeAction? {
        return if (label != null && query != null) SearchNoticeAction.Search(label, query) else null
    }

    private fun invalidValueHint(operator: String): String {
        val operatorWithColon = "$operator:"
        return when (operator) {
            "is" -> resources.getString(R.string.search_notice_invalid_value_is_text)
            "has" -> resources.getString(R.string.search_notice_invalid_value_has_text)
            in DATE_OPERATORS -> resources.getString(R.string.search_notice_invalid_value_date_text, operatorWithColon)
            in RELATIVE_DATE_OPERATORS -> {
                resources.getString(R.string.search_notice_invalid_value_relative_date_text, operatorWithColon)
            }
            else -> resources.getString(R.string.search_notice_invalid_value_missing_text, operatorWithColon)
        }
    }

    private fun folderList(folders: List<Folder>): String {
        val names = folders.map(folderNameFormatter::displayName)
        return if (names.size > MAX_FOLDER_NAMES) {
            val shownNames = names.take(MAX_FOLDER_NAMES - 1)
            resources.getString(
                R.string.search_notice_folder_list_more,
                shownNames.joinToString(),
                names.size - shownNames.size,
            )
        } else {
            names.joinToString()
        }
    }

    private companion object {
        const val MAX_FOLDER_NAMES = 4
        val DATE_OPERATORS = setOf("after", "since", "newer", "before", "older")
        val RELATIVE_DATE_OPERATORS = setOf("newer_than", "older_than")
    }
}
