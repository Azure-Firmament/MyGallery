package com.mygallery.offline.data

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.core.content.IntentCompat

/** Share target: saves what another app sends, then closes. */
class SaveSharedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris: List<Uri> = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            Toast.makeText(this, "Open Azure Gallery and allow all files access first", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val app = applicationContext
        Thread {
            val saved = MediaImport.save(app, uris)
            runOnUiThread {
                Toast.makeText(app, MediaImport.message(saved), Toast.LENGTH_SHORT).show()
                finish()
            }
        }.start()
    }
}
