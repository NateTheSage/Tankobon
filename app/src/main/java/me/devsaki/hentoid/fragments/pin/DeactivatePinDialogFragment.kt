package me.devsaki.hentoid.fragments.pin

import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.View
import me.devsaki.hentoid.R
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.toast
import me.devsaki.hentoid.util.PinHelper

class DeactivatePinDialogFragment : PinDialogFragment() {
    private var parent: Parent? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        parent = parentFragment as Parent?
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setHeaderText(R.string.pin_current)
    }

    override fun onPinAccept(pin: String) {
        when (val result = PinHelper.check(pin)) {
            PinHelper.Check.Ok -> {
                Settings.lockType = 0
                PinHelper.clearPin()
                dismiss()
                parent?.onPinDeactivateSuccess()
            }

            PinHelper.Check.Wrong -> {
                vibrate()
                clearPin()
            }

            is PinHelper.Check.LockedOut -> {
                vibrate()
                clearPin()
                context?.toast(R.string.hendroid_pin_locked_out, result.remainingSeconds)
            }
        }
    }

    override fun onCancel(dialog: DialogInterface) {
        parent?.onPinDeactivateCancel()
    }

    interface Parent {
        fun onPinDeactivateSuccess()
        fun onPinDeactivateCancel()
    }
}