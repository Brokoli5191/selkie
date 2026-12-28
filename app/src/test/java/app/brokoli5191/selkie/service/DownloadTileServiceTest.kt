package app.brokoli5191.selkie.service

import android.app.Application
import android.app.LocaleManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.LocaleList
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.QuickDownloadActivity
import app.brokoli5191.selkie.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [FakeQuickSettings::class, FakeTile::class])
class DownloadTileServiceTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val service = Robolectric.setupService(DownloadTileService::class.java)
    private val quickSettings = Shadow.extract<FakeQuickSettings>(service)

    /** Since version 14, Android only takes it wrapped in a [PendingIntent]. */
    private val opened: Intent?
        get() = quickSettings.opened?.let { shadowOf(it).savedIntent }

    @Test
    fun `says what it does and never looks as if it were turned on`() {
        service.onStartListening()

        val tile = quickSettings.tile
        assertEquals("Download link", tile.label)
        assertEquals("From clipboard", tile.subtitle)
        assertEquals(Tile.STATE_INACTIVE, tile.state)
        assertEquals(1, Shadow.extract<FakeTile>(tile).updates)

        service.onClick()
        assertEquals(Tile.STATE_INACTIVE, tile.state)
    }

    @Test
    fun `speaks the language of Selkie and not the one of the phone`() {
        val locales = application.getSystemService<LocaleManager>()!!
        locales.applicationLocales = LocaleList.forLanguageTags("de")

        service.onStartListening()

        assertEquals("Link laden", quickSettings.tile.label)
        assertEquals("Zwischenablage", quickSettings.tile.subtitle)
    }

    @Test
    fun `a tap opens the sheet for what is in the clipboard`() {
        service.onClick()

        assertTrue(QuickDownloadActivity.forClipboard(application).filterEquals(opened))
        assertTrue(opened!!.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(shadowOf(quickSettings.opened).isActivity)
        assertTrue(quickSettings.opened!!.isImmutable)
    }

    @Test
    fun `on a locked phone it waits until the user has unlocked it`() {
        quickSettings.locked = true

        service.onClick()
        assertEquals(null, opened)

        quickSettings.unlock()
        assertTrue(QuickDownloadActivity.forClipboard(application).filterEquals(opened))
    }

    @Test
    fun `Android finds it, and nobody else may use it`() {
        val packages = application.packageManager
        val tile: ServiceInfo =
            packages
                .queryIntentServices(
                    Intent(TileService.ACTION_QS_TILE),
                    PackageManager.GET_META_DATA,
                )
                .map { it.serviceInfo }
                .single { it.packageName == application.packageName }

        assertEquals(DownloadTileService::class.java.name, tile.name)
        assertTrue(tile.exported)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.permission)
        assertEquals("Download link", tile.loadLabel(packages))
        assertEquals(R.drawable.ic_download, tile.icon)
    }
}

/** The quick settings, on a phone that can be locked. */
@Implements(TileService::class)
class FakeQuickSettings {
    val tile: Tile = ReflectionHelpers.callConstructor(Tile::class.java)
    var locked = false
    var opened: PendingIntent? = null
        private set

    private var waiting: Runnable? = null

    fun unlock() {
        locked = false
        waiting?.run()
    }

    @Implementation fun getQsTile(): Tile = tile

    @Implementation fun isLocked(): Boolean = locked

    @Implementation
    fun unlockAndRun(action: Runnable) {
        waiting = action
    }

    @Implementation
    fun startActivityAndCollapse(intent: PendingIntent) {
        opened = intent
    }
}

@Implements(Tile::class)
class FakeTile {
    /** How often the quick settings were told about a change. */
    var updates = 0
        private set

    @Implementation
    fun updateTile() {
        updates++
    }
}
