package com.lumenchord.pianoweave.ios

import platform.Foundation.NSURL
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeMIDI
import platform.darwin.NSObject

/** The Files picker for MIDI files; [onPicked] gets copies of the chosen files (the picker makes them). */
class MidiPicker(private val onPicked: (List<NSURL>) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    fun present(from: UIViewController) {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeMIDI), asCopy = true)
        picker.allowsMultipleSelection = true
        picker.delegate = this
        from.presentViewController(picker, animated = true, completion = null)
    }

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onPicked(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {}
}
