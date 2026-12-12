package com.fsck.k9.search

import app.k9mail.legacy.message.controller.MessagingListener
import app.k9mail.legacy.message.controller.SimpleMessagingListener
import assertk.assertThat
import assertk.assertions.containsExactly
import net.thunderbird.feature.account.AccountIdFactory
import net.thunderbird.feature.mail.folder.FolderId
import net.thunderbird.feature.mail.folder.FolderIdFactory
import org.junit.After
import org.junit.Test

class ServerFolderSearchTest {
    private val searchedFolderIds = mutableListOf<FolderId>()
    private val events = mutableListOf<String>()
    private val listener = object : SimpleMessagingListener() {
        override fun remoteSearchStarted(folderId: FolderId) {
            events.add("started ${folderId.number}")
        }

        override fun remoteSearchServerQueryComplete(folderId: FolderId, numResults: Int, maxResults: Int) {
            events.add("found $numResults in ${folderId.number}")
        }

        override fun remoteSearchFailed(folderServerId: String?, err: String?) {
            events.add("failed $folderServerId")
        }

        override fun remoteSearchFinished(
            folderId: FolderId,
            numResults: Int,
            maxResults: Int,
            extraResults: List<String>?,
        ) {
            events.add("finished ${folderId.number} with $numResults")
        }
    }

    @After
    fun clearInterruption() {
        Thread.interrupted()
    }

    @Test
    fun `folders should be searched one after the other as one search`() {
        // Arrange
        val testSubject = ServerFolderSearch(searchFolder = { _, folderId, _, folderListener ->
            searchFolderLikeController(folderId, folderListener, numResults = folderId.number - 1)
        })

        // Act
        testSubject.searchSynchronous(ACCOUNT_ID, listOf(FOLDER_1, FOLDER_2, FOLDER_3), "invoice", listener)

        // Assert
        assertThat(searchedFolderIds).containsExactly(FOLDER_1, FOLDER_2, FOLDER_3)
        assertThat(events).containsExactly("started 1", "found 1 in 2", "found 2 in 3", "finished 3 with 3")
    }

    @Test
    fun `only the first failure should be reported`() {
        // Arrange
        val testSubject = ServerFolderSearch(searchFolder = { _, folderId, _, folderListener ->
            searchFolderLikeController(folderId, folderListener, numResults = 0, error = "folder ${folderId.number}")
        })

        // Act
        testSubject.searchSynchronous(ACCOUNT_ID, listOf(FOLDER_1, FOLDER_2), "invoice", listener)

        // Assert
        assertThat(searchedFolderIds).containsExactly(FOLDER_1, FOLDER_2)
        assertThat(events).containsExactly("started 1", "failed folder 1", "finished 2 with 0")
    }

    @Test
    fun `cancelled search should stop after the current folder`() {
        // Arrange
        val testSubject = ServerFolderSearch(searchFolder = { _, folderId, _, folderListener ->
            searchFolderLikeController(folderId, folderListener, numResults = 0)
            if (folderId == FOLDER_2) Thread.currentThread().interrupt()
        })

        // Act
        testSubject.searchSynchronous(ACCOUNT_ID, listOf(FOLDER_1, FOLDER_2, FOLDER_3), "invoice", listener)

        // Assert
        assertThat(searchedFolderIds).containsExactly(FOLDER_1, FOLDER_2)
        assertThat(events).containsExactly("started 1", "finished 3 with 0")
    }

    private fun searchFolderLikeController(
        folderId: FolderId,
        folderListener: MessagingListener,
        numResults: Int,
        error: String? = null,
    ) {
        searchedFolderIds.add(folderId)
        folderListener.remoteSearchStarted(folderId)
        if (error != null) {
            folderListener.remoteSearchFailed(error, "error")
        } else {
            folderListener.remoteSearchServerQueryComplete(folderId, numResults, 25)
        }
        folderListener.remoteSearchFinished(folderId, 0, 25, emptyList())
    }

    private companion object {
        val ACCOUNT_ID = AccountIdFactory.create()
        val FOLDER_1 = FolderIdFactory.create()
        val FOLDER_2 = FolderIdFactory.create()
        val FOLDER_3 = FolderIdFactory.create()

        val FolderId.number: Int get() = listOf(FOLDER_1, FOLDER_2, FOLDER_3).indexOf(this) + 1
    }
}
