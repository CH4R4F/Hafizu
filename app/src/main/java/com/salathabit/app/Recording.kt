package com.salathabit.app

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.salathabit.core.Prayer
import java.io.File
import java.io.IOException

/**
 * Fajr has its own adhan, with "prayer is better than sleep". Both recordings are openly licensed (docs/licenses/adhan.md),
 * and a person can put any audio file of theirs in place of either one. That file is copied, so it plays even if moved.
 */
enum class Recording(@param:StringRes val title: Int, @param:RawRes private val included: Int) {
    EVERY_DAY(R.string.al_adhan, R.raw.adhan),
    FAJR(R.string.fajr_adhan, R.raw.adhan_fajr);

    private fun own(c: Context) = File(c.filesDir, "adhan-$name")

    /** Ready to play, or null if the phone cannot play it. */
    fun open(c: Context): MediaPlayer? = (if (own(c).exists()) prepare { setDataSource(own(c).path) } else null)
        ?: prepare { c.resources.openRawResourceFd(included).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) } }

    private fun prepare(source: MediaPlayer.() -> Unit): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(AdhanService.SOUND)
            player.source()
            player.prepare()
            player
        } catch (e: IOException) {
            Log.w("Hafizu", "Could not play an adhan", e)
            player.release()
            null
        }
    }

    /** Copies the file in and returns its name, or null when it is not audio this phone can play. */
    fun use(c: Context, file: Uri): String? {
        val copy = File(c.cacheDir, "adhan-$name")
        try {
            (c.contentResolver.openInputStream(file) ?: return null).use { from ->
                copy.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > LARGEST) return null
                        to.write(buffer, 0, n)
                    }
                }
            }
            (prepare { setDataSource(copy.path) } ?: return null).release()
            copy.copyTo(own(c), overwrite = true)
            return name(c, file)
        } catch (e: IOException) {
            Log.w("Hafizu", "Could not copy the chosen adhan", e)
            return null
        } catch (e: SecurityException) {
            Log.w("Hafizu", "Could not read the chosen adhan", e)
            return null
        } finally {
            copy.delete()
        }
    }

    fun useIncluded(c: Context) { own(c).delete() }

    private fun name(c: Context, file: Uri): String {
        val shown = c.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return (shown ?: file.lastPathSegment.orEmpty()).substringBeforeLast('.')
    }

    companion object {
        private const val LARGEST = 40L * 1024 * 1024
        fun of(prayer: Prayer) = if (prayer == Prayer.FAJR) FAJR else EVERY_DAY
    }
}
