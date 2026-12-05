package io.github.lecheeel.tortoise.ui.permissions

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import androidx.fragment.app.DialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.lecheeel.tortoise.R

/**
 * Dialog fragment for managing permissions.
 *
 * Embeds the PermissionsFragment in a dialog for easy access from settings.
 */
class PermissionsDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_permissions, null)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_permissions_title)
            .setView(dialogView)
            .setPositiveButton(R.string.button_close) { dialog, _ ->
                dialog.dismiss()
            }
            .create()

        // Add fragment after dialog view is created
        dialog.setOnShowListener {
            if (childFragmentManager.findFragmentById(R.id.permissions_container) == null) {
                childFragmentManager.beginTransaction()
                    .replace(R.id.permissions_container, PermissionsFragment())
                    .commitNow()
            }
        }

        return dialog
    }
}
