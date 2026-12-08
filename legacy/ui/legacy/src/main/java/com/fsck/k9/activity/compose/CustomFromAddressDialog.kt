package com.fsck.k9.activity.compose

import android.content.Context
import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import com.fsck.k9.EmailAddressValidator
import com.fsck.k9.ui.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Asks the user for an arbitrary email address to send a message from.
 *
 * The field is pre-filled with the current sender address and its local part (before the `@`) is selected, so the user
 * only has to type the local part of another address at the same domain, e.g. an alias at their own domain.
 */
class CustomFromAddressDialog(
    private val emailAddressValidator: EmailAddressValidator,
) {
    fun interface Listener {
        fun onAddressChosen(address: String)
    }

    fun show(context: Context, currentAddress: String?, listener: Listener) {
        val view = LayoutInflater.from(context).inflate(R.layout.message_compose_custom_from_dialog, null)
        val addressView = view.findViewById<EditText>(R.id.custom_from_address)

        if (currentAddress != null) {
            addressView.setText(currentAddress)
            val selection = localPartSelection(currentAddress)
            addressView.setSelection(selection.first, selection.last + 1)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.send_as_custom_address_title)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                listener.onAddressChosen(addressView.text.toString().trim())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            val okButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            okButton.isEnabled = isValid(addressView.text)
            addressView.doAfterTextChanged { text -> okButton.isEnabled = isValid(text) }
            addressView.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE && okButton.isEnabled) {
                    okButton.performClick()
                    true
                } else {
                    false
                }
            }
            addressView.requestFocus()
        }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
    }

    private fun isValid(text: CharSequence?): Boolean {
        return text != null && emailAddressValidator.isValidAddressOnly(text.trim())
    }

    companion object {
        /**
         * Returns the range of the local part (before the last `@`) of [address], or the whole text if it has no `@`.
         */
        @JvmStatic
        fun localPartSelection(address: String): IntRange {
            val atIndex = address.lastIndexOf('@')
            return if (atIndex > 0) 0 until atIndex else address.indices
        }
    }
}
