package net.thunderbird.core.android.account

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.Test

class IdentityTest {

    @Test
    fun `isHtmlSignaturePresent should return true when signature is HTML, in use and not empty`() {
        // Arrange
        val testSubject = createIdentity()

        // Act
        val result = testSubject.isHtmlSignaturePresent

        // Assert
        assertThat(result).isTrue()
    }

    @Test
    fun `isHtmlSignaturePresent should return false when signature is plain, unused, null, or empty`() {
        // Arrange
        val identities = listOf(
            createIdentity(signatureIsHtml = false),
            createIdentity(signatureUse = false),
            createIdentity(signature = null),
            createIdentity(signature = ""),
        )

        // Act
        val anyHtmlSigPresent = identities.any { it.isHtmlSignaturePresent }

        // Assert
        assertThat(anyHtmlSigPresent).isFalse()
    }

    @Test
    fun `isCatchAllFor should return true for an address at the identity's domain, ignoring case`() {
        // Arrange
        val testSubject = Identity(email = "me@domain.example", catchAll = true)

        // Act
        val results = listOf("shop@domain.example", "Shop@DOMAIN.example", "me@domain.example")
            .map { testSubject.isCatchAllFor(it) }

        // Assert
        assertThat(results.all { it }).isTrue()
    }

    @Test
    fun `isCatchAllFor should return false when catchAll is disabled`() {
        // Arrange
        val testSubject = Identity(email = "me@domain.example", catchAll = false)

        // Act
        val result = testSubject.isCatchAllFor("shop@domain.example")

        // Assert
        assertThat(result).isFalse()
    }

    @Test
    fun `isCatchAllFor should return false for other domains, subdomains, and invalid input`() {
        // Arrange
        val testSubject = Identity(email = "me@domain.example", catchAll = true)

        // Act
        val results = listOf(
            "shop@other.example",
            "shop@sub.domain.example",
            "shop@domain.example.evil",
            "domain.example",
            "shop@",
            null,
        ).map { testSubject.isCatchAllFor(it) }

        // Assert
        assertThat(results.any { it }).isFalse()
    }

    @Test
    fun `isCatchAllFor should return false when the identity has no email address`() {
        // Arrange
        val testSubject = Identity(email = null, catchAll = true)

        // Act
        val result = testSubject.isCatchAllFor("shop@domain.example")

        // Assert
        assertThat(result).isFalse()
    }

    private fun createIdentity(
        signature: String? = "<b>Yours Truly</b>",
        signatureUse: Boolean = true,
        signatureIsHtml: Boolean = true,
    ) = Identity(
        signature = signature,
        signatureUse = signatureUse,
        signatureIsHtml = signatureIsHtml,
    )
}
