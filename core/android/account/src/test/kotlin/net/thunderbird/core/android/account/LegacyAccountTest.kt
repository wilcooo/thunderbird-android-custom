package net.thunderbird.core.android.account

import assertk.all
import assertk.assertThat
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import com.fsck.k9.mail.Address
import com.fsck.k9.mail.AuthType
import com.fsck.k9.mail.ConnectionSecurity
import com.fsck.k9.mail.ServerSettings
import kotlin.test.Test
import net.thunderbird.account.fake.FakeAccountData.ACCOUNT_ID
import net.thunderbird.account.fake.FakeAccountProfileData.PROFILE_COLOR
import net.thunderbird.account.fake.FakeAccountProfileData.PROFILE_NAME
import net.thunderbird.feature.account.storage.profile.AvatarDto
import net.thunderbird.feature.account.storage.profile.AvatarTypeDto
import net.thunderbird.feature.account.storage.profile.ProfileDto

class LegacyAccountTest {
    @Test
    fun `sensitive information should not appear in toString`() {
        assertThat(validAccount.toString()).all {
            doesNotContain(OAUTH_STATE)
            doesNotContain(PASSWORD)
            doesNotContain(EMAIL)
        }
    }

    @Test
    fun `findIdentity should prefer an exact match over a catch-all identity`() {
        // Arrange
        val exactIdentity = Identity(email = "shop@catchall.example", name = "Shop")
        val testSubject = validAccount.copy(
            identities = listOf(CATCH_ALL_IDENTITY, exactIdentity),
        )

        // Act
        val result = testSubject.findIdentity(Address("shop@catchall.example"))

        // Assert
        assertThat(result).isSameInstanceAs(exactIdentity)
    }

    @Test
    fun `findIdentity should derive an identity from a catch-all identity at the address' domain`() {
        // Arrange
        val testSubject = validAccount.copy(
            identities = listOf(Identity(email = EMAIL), CATCH_ALL_IDENTITY),
        )

        // Act
        val result = testSubject.findIdentity(Address("Shop@CatchAll.example", "Some Shop"))

        // Assert
        assertThat(result).isNotNull().isEqualTo(
            CATCH_ALL_IDENTITY.copy(
                description = "Shop@CatchAll.example",
                email = "Shop@CatchAll.example",
                catchAll = false,
            ),
        )
    }

    @Test
    fun `findIdentity should return null for an address at another domain`() {
        // Arrange
        val testSubject = validAccount.copy(identities = listOf(CATCH_ALL_IDENTITY))

        // Act
        val result = testSubject.findIdentity(Address("someone@other.example"))

        // Assert
        assertThat(result).isNull()
    }

    private val validAccount get() = LegacyAccount(
        id = ACCOUNT_ID,
        name = PROFILE_NAME,
        email = EMAIL,
        profile = ProfileDto(
            id = ACCOUNT_ID,
            name = PROFILE_NAME,
            color = PROFILE_COLOR,
            avatar = AvatarDto(
                accountId = ACCOUNT_ID,
                avatarType = AvatarTypeDto.MONOGRAM,
                avatarMonogram = null,
                avatarImageUri = null,
                avatarIconName = null,
            ),
        ),
        incomingServerSettings = ServerSettings(
            type = "imap",
            host = "imap.domain.example",
            port = 993,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = "user",
            password = PASSWORD,
            clientCertificateAlias = null,
        ),
        outgoingServerSettings = ServerSettings(
            type = "smtp",
            host = "smtp.domain.example",
            port = 465,
            connectionSecurity = ConnectionSecurity.SSL_TLS_REQUIRED,
            authenticationType = AuthType.PLAIN,
            username = "user",
            password = PASSWORD,
            clientCertificateAlias = null,
        ),
        oAuthState = OAUTH_STATE,
        identities = listOf(
            Identity(
                email = EMAIL,
                name = "identityName",
            ),
        ),
    )

    private companion object {
        val CATCH_ALL_IDENTITY = Identity(
            email = "me@catchall.example",
            name = "Me",
            signature = "signature",
            signatureUse = true,
            catchAll = true,
        )
        const val EMAIL = "test@domain.example"
        const val PASSWORD = "123456"
        const val OAUTH_STATE = "{\"refreshToken\":\"secret-refresh-token\"}"
    }
}
