package com.fsck.k9.search

import app.k9mail.legacy.message.controller.MessagingListener
import app.k9mail.legacy.message.controller.SimpleMessagingListener
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.uuid.Uuid
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.mail.folder.FolderId

/**
 * Searches several folders on the server, one after the other. Like a server search in one folder, it downloads the
 * messages it finds, so they show up in the local search results.
 *
 * The listener is told about it as one search: it starts with the first folder and finishes after the last one, and
 * hears about the first failure only.
 *
 * @param searchFolder Searches one folder on the server, like `MessagingController.searchRemoteMessagesSynchronous()`.
 */
class ServerFolderSearch(
    private val searchFolder: (
        accountId: AccountId,
        folderId: FolderId,
        query: String?,
        listener: MessagingListener,
    ) -> Unit,
    private val executor: ExecutorService = Executors.newSingleThreadExecutor(),
) {
    /**
     * Searches [folderIds] for [query] in the background. Cancel the returned [Future] with interruption to stop.
     */
    fun search(accountId: AccountId, folderIds: List<FolderId>, query: String?, listener: MessagingListener): Future<*> {
        return executor.submit { searchSynchronous(accountId, folderIds, query, listener) }
    }

    internal fun searchSynchronous(
        accountId: AccountId,
        folderIds: List<FolderId>,
        query: String?,
        listener: MessagingListener,
    ) {
        val folderListener = FolderSearchListener(listener)
        try {
            for (folderId in folderIds) {
                if (Thread.currentThread().isInterrupted) break
                searchFolder(accountId, folderId, query, folderListener)
            }
        } finally {
            listener.remoteSearchFinished(folderIds.lastOrNull() ?: NO_FOLDER_ID, folderListener.numResults, 0, null)
        }
    }

    private class FolderSearchListener(private val listener: MessagingListener) : SimpleMessagingListener() {
        var numResults = 0
            private set
        private var isStarted = false
        private var isFailed = false

        override fun remoteSearchStarted(folderId: FolderId) {
            if (!isStarted) {
                isStarted = true
                listener.remoteSearchStarted(folderId)
            }
        }

        override fun remoteSearchServerQueryComplete(folderId: FolderId, numResults: Int, maxResults: Int) {
            if (numResults > 0) {
                this.numResults += numResults
                listener.remoteSearchServerQueryComplete(folderId, numResults, maxResults)
            }
        }

        override fun remoteSearchFailed(folderServerId: String?, err: String?) {
            if (!isFailed) {
                isFailed = true
                listener.remoteSearchFailed(folderServerId, err)
            }
        }

        // Each folder's search finishes, but the search of all folders finishes after the last one.
        override fun remoteSearchFinished(
            folderId: FolderId,
            numResults: Int,
            maxResults: Int,
            extraResults: List<String>?,
        ) = Unit
    }

    companion object {
        /**
         * Used to report about a search that isn't in one folder.
         */
        val NO_FOLDER_ID = FolderId(Uuid.NIL)
    }
}
