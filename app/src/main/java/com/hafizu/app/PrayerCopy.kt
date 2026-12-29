package com.hafizu.app

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves the recorded prayers to a file the person keeps, and brings them back on another phone. */
object PrayerCopy {
    private const val LARGEST = 20 * 1024 * 1024

    fun save(c: Context, store: Store, file: Uri): Boolean = attempt {
        // "wt" empties the file first, in case a longer one is being replaced.
        (c.contentResolver.openOutputStream(file, "wt") ?: throw IOException("No file")).use { it.write(store.copyOfPrayers().encodeToByteArray()) }
    }

    fun restore(c: Context, store: Store, file: Uri): Boolean = attempt {
        val bytes = (c.contentResolver.openInputStream(file) ?: throw IOException("No file")).use { from ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = from.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > LARGEST) throw IOException("Too large")
            }
            out.toByteArray()
        }
        store.restorePrayers(bytes.decodeToString())
    }

    /** The file can be anything the person taps on, so whatever goes wrong with it is reported and nothing is changed. */
    private fun attempt(work: () -> Unit) = try {
        work()
        true
    } catch (e: Exception) {
        Log.w("Hafizu", "Could not save or restore a copy", e)
        false
    }
}

@Composable
fun PrayerCopySettings(store: Store) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    fun run(done: Int, failed: Int, work: () -> Boolean) = scope.launch {
        val ok = withContext(Dispatchers.IO) { work() }
        Toast.makeText(c, if (ok) done else failed, Toast.LENGTH_LONG).show()
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { file ->
        if (file != null) run(R.string.copy_saved, R.string.copy_not_saved) { PrayerCopy.save(c, store, file) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) run(R.string.copy_restored, R.string.copy_not_restored) { PrayerCopy.restore(c, store, file) }
    }
    Setting(stringResource(R.string.save_copy), stringResource(R.string.save_copy_body)) {
        save.launch("hafizu-${store.now().atZone(ZoneId.systemDefault()).toLocalDate()}.txt")
    }
    Setting(stringResource(R.string.restore_copy), stringResource(R.string.restore_copy_body)) { restore.launch(arrayOf("*/*")) }
}
