package com.misterdownloadmanager.android

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import java.io.File

/**
 * MDM's own Download folder kept out of the phone's media lists: a `.nomedia` file in it, which
 * Android's media scan honours for the folder and everything under it, so galleries and video
 * players don't list what MDM downloaded. The files stay where they are, opened from MDM or from
 * the folder itself. It hides them from those lists only: it locks nothing.
 */
object HiddenFolder {
    fun mark(context: Context) {
        val app = context.applicationContext
        Thread {
            try {
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val folder = File(downloads, "MisterDownloadManager")
                val mark = File(folder, ".nomedia")
                if (mark.exists()) return@Thread
                folder.mkdirs()
                if (mark.createNewFile()) {
                    // What was listed before is looked at again, and leaves the lists.
                    MediaScannerConnection.scanFile(app, arrayOf(mark.path, folder.path), null, null)
                }
            } catch (e: Exception) {
                // No access to the folder yet (Android 10 and older ask first): the next start tries again.
                Log.w("mdm", "the folder isn't marked .nomedia", e)
            }
        }.start()
    }
}
