package com.fsck.k9

import android.content.Context
import app.k9mail.legacy.mailstore.MessageStoreManager
import net.thunderbird.core.android.common.coreAndroidCommonDiModule
import com.fsck.k9.autocrypt.autocryptDiModule
import com.fsck.k9.controller.MessagingController
import com.fsck.k9.controller.controllerDiModule
import com.fsck.k9.controller.push.controllerPushDiModule
import com.fsck.k9.crypto.openPgpDiModule
import com.fsck.k9.helper.Contacts
import com.fsck.k9.helper.DefaultTrustedSocketFactory
import com.fsck.k9.helper.helperDiModule
import com.fsck.k9.job.jobDiModule
import com.fsck.k9.mail.search.SearchQueryParser
import com.fsck.k9.mail.ssl.LocalKeyStore
import com.fsck.k9.mail.ssl.TrustManagerFactory
import com.fsck.k9.mail.ssl.TrustedSocketFactory
import com.fsck.k9.mailstore.LocalStoreProvider
import com.fsck.k9.mailstore.legacyMailStoreDiModule
import com.fsck.k9.message.extractors.extractorDiModule
import com.fsck.k9.message.html.htmlDiModule
import com.fsck.k9.message.quote.quoteDiModule
import com.fsck.k9.notification.coreNotificationDiModule
import com.fsck.k9.power.powerDiModule
import com.fsck.k9.preferences.preferencesDiModule
import com.fsck.k9.search.LocalSearchQueryConverter
import com.fsck.k9.search.SearchFolderResolver
import com.fsck.k9.search.SearchNoticeProvider
import com.fsck.k9.search.SearchableFolder
import com.fsck.k9.search.ServerFolderSearch
import com.fsck.k9.search.folderIdFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.GlobalScope
import net.thunderbird.core.android.network.coreAndroidNetworkDiModule
import net.thunderbird.core.preference.storage.DefaultStorageProvider
import net.thunderbird.core.preference.storage.StorageProvider
import net.thunderbird.feature.account.AccountId
import net.thunderbird.feature.account.storage.legacy.featureAccountStorageLegacyDiModule
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager
import org.koin.core.qualifier.named
import org.koin.dsl.module

val legacyCoreDiModule = module {
    includes(
        coreAndroidCommonDiModule,
        coreAndroidNetworkDiModule,
        openPgpDiModule,
        autocryptDiModule,
        legacyMailStoreDiModule,
        extractorDiModule,
        htmlDiModule,
        quoteDiModule,
        coreNotificationDiModule,
        controllerDiModule,
        controllerPushDiModule,
        jobDiModule,
        helperDiModule,
        preferencesDiModule,
        powerDiModule,
        featureAccountStorageLegacyDiModule,
    )

    single<CoroutineScope>(named("AppCoroutineScope")) { GlobalScope }
    single<StorageProvider> {
        DefaultStorageProvider(
            storagePersister = get(),
        )
    }
    single { get<Context>().resources }
    single { get<Context>().contentResolver }
    single { LocalStoreProvider(logger = get()) }
    single { Contacts() }
    single { LocalKeyStore(directoryProvider = get(), logger = get()) }
    single { TrustManagerFactory.createInstance(get(), get()) }
    single { LocalKeyStoreManager(get()) }
    single<TrustedSocketFactory> { DefaultTrustedSocketFactory(get(), get(), get()) }
    factory { EmailAddressValidator() }
    factory { SearchQueryParser() }
    factory { LocalSearchQueryConverter() }
    factory {
        val outboxFolderManager = get<OutboxFolderManager>()
        SearchFolderResolver(
            getFolderIdForRole = { account, role -> account.folderIdFor(role, outboxFolderManager) },
            getFolders = get<MessageStoreManager>()::getSearchableFolders,
        )
    }
    factory {
        SearchNoticeProvider(
            searchQueryParser = get(),
            searchFolderResolver = get(),
            getFolders = get<MessageStoreManager>()::getSearchableFolders,
        )
    }
    single {
        val messagingController = get<MessagingController>()
        ServerFolderSearch(
            searchFolder = { accountId, folderId, query, listener ->
                messagingController.searchRemoteMessagesSynchronous(accountId, folderId, query, null, null, listener)
            },
        )
    }
}

private fun MessageStoreManager.getSearchableFolders(accountId: AccountId): List<SearchableFolder> {
    return getMessageStore(accountId).getFolders(excludeLocalOnly = false) { folder ->
        SearchableFolder(
            id = folder.id,
            name = folder.name,
            serverId = folder.serverId,
            isLocalOnly = folder.isLocalOnly,
            isSyncEnabled = folder.isSyncEnabled,
        )
    }
}
