package com.fsck.k9.activity.compose

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.Test

class CustomFromAddressDialogTest {

    @Test
    fun `localPartSelection should select the part before the at sign`() {
        // Arrange
        val address = "me@domain.example"

        // Act
        val result = CustomFromAddressDialog.localPartSelection(address)

        // Assert
        assertThat(address.substring(result)).isEqualTo("me")
    }

    @Test
    fun `localPartSelection should use the last at sign`() {
        // Arrange
        val address = "\"a@b\"@domain.example"

        // Act
        val result = CustomFromAddressDialog.localPartSelection(address)

        // Assert
        assertThat(address.substring(result)).isEqualTo("\"a@b\"")
    }

    @Test
    fun `localPartSelection should select everything when there is no local part`() {
        // Arrange
        val addresses = listOf("domain.example", "@domain.example", "")

        // Act
        val results = addresses.map { address ->
            address.substring(CustomFromAddressDialog.localPartSelection(address))
        }

        // Assert
        assertThat(results).isEqualTo(addresses)
    }
}
