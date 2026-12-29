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

/** The recordings that come with the app. Where each one is from, and on what terms: docs/licenses/adhan.md. */
enum class Voice(@param:StringRes val title: Int, @param:RawRes val sound: Int, val forFajr: Boolean = false) {
    ALAFASY_1(R.string.v_alafasy_1, R.raw.adhan_alafasy_1),
    ALAFASY_2(R.string.v_alafasy_2, R.raw.adhan_alafasy_2),
    ALAFASY_3(R.string.v_alafasy_3, R.raw.adhan_alafasy_3),
    NAFEES(R.string.v_nafees, R.raw.adhan_nafees),
    ZAHRANI(R.string.v_zahrani, R.raw.adhan_zahrani),
    OZCAN(R.string.v_ozcan, R.raw.adhan_ozcan),
    AZEEZ(R.string.v_azeez, R.raw.adhan_azeez),

    /** The only one with "prayer is better than sleep". */
    MALMO(R.string.v_malmo, R.raw.adhan_fajr, forFajr = true),
}

/**
 * The two adhans a person sets: Fajr has its own. Any audio file of theirs can take the place of either one.
 * That file is copied, so it plays even if moved.
 */
enum class Recording(@param:StringRes val title: Int) {
    EVERY_DAY(R.string.al_adhan),
    FAJR(R.string.fajr_adhan);

    val voices get() = Voice.entries.filter { it.forFajr == (this == FAJR) }

    fun voice(s: Settings) = if (this == FAJR) Voice.MALMO else s.voice

    private fun own(c: Context) = File(c.filesDir, "adhan-$name")

    /** Ready to play, or null if the phone cannot play it. */
    fun open(c: Context): MediaPlayer? = (if (own(c).exists()) prepare { setDataSource(own(c).path) } else null)
        ?: open(c, voice(c.store.state.value.settings))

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

        fun open(c: Context, voice: Voice): MediaPlayer? =
            prepare { c.resources.openRawResourceFd(voice.sound).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) } }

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
    }
}
