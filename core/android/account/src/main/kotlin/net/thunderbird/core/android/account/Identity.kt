package net.thunderbird.core.android.account

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class Identity(
    val description: String? = null,
    val name: String? = null,
    val email: String? = null,
    val signature: String? = null,
    val signatureUse: Boolean = false,
    val signatureIsHtml: Boolean = false,
    val replyTo: String? = null,
    val catchAll: Boolean = false,
) : Parcelable {

    val isHtmlSignaturePresent get() = signatureIsHtml && signatureUse && !signature.isNullOrEmpty()

    /**
     * Returns `true` if this is a catch-all identity and [address] is at the same domain as this identity's email
     * address.
     *
     * A catch-all identity stands for every address at its domain, e.g. when the user owns a domain and uses a
     * different address for every service.
     */
    fun isCatchAllFor(address: String?): Boolean {
        if (!catchAll || address == null) return false

        val identityDomain = email?.domainPart() ?: return false
        val addressDomain = address.domainPart() ?: return false

        return identityDomain.equals(addressDomain, ignoreCase = true)
    }

    private fun String.domainPart(): String? {
        return substringAfterLast('@', missingDelimiterValue = "").takeIf { it.isNotBlank() }
    }

    // TODO remove when callers are converted to Kotlin
    fun withName(name: String?) = copy(name = name)
    fun withSignature(signature: String?) = copy(signature = signature)
    fun withSignatureUse(signatureUse: Boolean) = copy(signatureUse = signatureUse)
    fun withSignatureIsHtml(signatureIsHtml: Boolean) = copy(signatureIsHtml = signatureIsHtml)
    fun withEmail(email: String?) = copy(email = email)
}
