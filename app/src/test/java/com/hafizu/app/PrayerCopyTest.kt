package com.hafizu.app

import android.net.Uri
import com.hafizu.core.Prayer
import com.hafizu.core.PrayerId
import com.hafizu.core.Status
import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class PrayerCopyTest {
    private val app = RuntimeEnvironment.getApplication()
    private val fajr = PrayerId(LocalDate.of(2026, 12, 20), Prayer.FAJR)
    private val file = File(app.cacheDir, "copy.txt")

    @Test fun aSavedCopyComesBackInAFreshApp() {
        file.writeText("x".repeat(5000)) // An older, longer file in the same place.
        app.store.mark(fajr, Status.ON_TIME)
        assertTrue(PrayerCopy.save(app, app.store, Uri.fromFile(file)))
        File(app.filesDir, "prayers.log").delete()
        val fresh = Store(app)
        assertEquals(0, fresh.state.value.log.streak)
        assertTrue(PrayerCopy.restore(app, fresh, Uri.fromFile(file)))
        assertEquals(Status.ON_TIME, Store(app).state.value.log.entries[fajr]!!.status)
    }

    @Test fun anotherFileChangesNothing() {
        app.store.mark(fajr, Status.ON_TIME)
        val before = app.store.state.value.log
        for (text in listOf("", "hello", app.store.copyOfPrayers() + "prayer|broken")) {
            file.writeText(text)
            assertFalse(PrayerCopy.restore(app, app.store, Uri.fromFile(file)))
        }
        file.delete()
        assertFalse(PrayerCopy.restore(app, app.store, Uri.fromFile(file)))
        assertEquals(before, app.store.state.value.log)
    }
}
