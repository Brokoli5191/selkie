package app.brokoli5191.selkie

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.core.content.getSystemService
import app.brokoli5191.selkie.settings.Behavior
import app.brokoli5191.selkie.settings.Memory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowClipboardManager
import org.robolectric.shadows.ShadowToast

/** What happens after a tap on the tile in the quick settings. */
@Config(shadows = [StrictClipboard::class])
class CopiedLinkTest : QuickDownloadTest() {
    private val link = "https://example.com/a"
    private val otherLink = "https://example.com/b"
    private val tap = QuickDownloadActivity.forClipboard(application)

    private fun copy(text: String) =
        application
            .getSystemService<ClipboardManager>()!!
            .setPrimaryClip(ClipData.newPlainText("", text))

    @Before
    fun startAnew() {
        StrictClipboard.looks = 0
        StrictClipboard.isOpen = false
    }

    private fun ActivityController<QuickDownloadActivity>.focus(hasFocus: Boolean) = apply {
        StrictClipboard.isOpen = hasFocus
        windowFocusChanged(hasFocus)
        queue.settle()
    }

    /** The quick settings are gone, and the activity has the focus. */
    private fun ActivityController<QuickDownloadActivity>.reveal() =
        start().resume().visible().focus(true)

    @Test
    fun `offers what is in the clipboard as soon as it may look there`() {
        copy("Look: $link and $otherLink")
        val controller = open(tap)

        assertEquals(null, offered)
        assertFalse(controller.get().isFinishing)
        assertEquals(0, StrictClipboard.looks)

        controller.reveal()
        assertEquals(listOf(link, otherLink), offered)
        assertFalse(controller.get().isFinishing)
        assertTrue(queued.isEmpty())
    }

    @Test
    fun `says so and closes if there is no link in the clipboard`() {
        copy("Otters holding hands")

        val controller = open(tap).reveal()

        assertEquals("There is no link in the clipboard.", ShadowToast.getTextOfLatestToast())
        assertTrue(controller.get().isFinishing)
        assertEquals(null, offered)
    }

    @Test
    fun `an empty clipboard is no problem`() {
        val controller = open(tap).reveal()

        assertEquals("There is no link in the clipboard.", ShadowToast.getTextOfLatestToast())
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun `downloads at once if the user does not want to be asked`() {
        settings[Behavior.AskFirst] = false
        settings[Memory.AskedForNotifications] = true
        copy(link)

        val controller = open(tap).reveal()
        settle()

        assertEquals(listOf(link), queued)
        assertEquals("Download started", ShadowToast.getTextOfLatestToast())
        assertTrue(controller.get().isFinishing)
    }

    @Test
    fun `looks only once, however often it gets the focus`() {
        copy(link)
        val controller = open(tap).reveal()

        copy(otherLink)
        controller.focus(false).focus(true)

        assertEquals(listOf(link), offered)
        assertEquals(1, StrictClipboard.looks)
    }

    @Test
    fun `does not look again after a rotation`() {
        copy(link)
        val controller = open(tap).reveal()

        copy(otherLink)
        controller.recreate().focus(true)

        assertEquals(listOf(link), offered)
        assertEquals(1, StrictClipboard.looks)
    }

    @Test
    fun `still looks if the phone was turned before it could`() {
        copy(link)
        val controller = open(tap).start().resume()
        assertEquals(0, StrictClipboard.looks)

        // The new one gets the focus at once.
        StrictClipboard.isOpen = true
        controller.recreate()
        queue.settle()

        assertEquals(listOf(link), offered)
        assertEquals(1, StrictClipboard.looks)
    }

    @Test
    fun `offers the same links again if Android killed the process behind the sheet`() {
        copy(link)
        val state = Bundle()
        open(tap).reveal().pause().stop().saveInstanceState(state)

        copy(otherLink)
        open(tap, state).reveal()

        assertEquals(listOf(link), offered)
        assertEquals(1, StrictClipboard.looks)
    }

    // The quick settings lie above the sheet and have the focus until they are gone.
    @Test
    fun `takes the place of a sheet for other links`() {
        val controller = open(share(otherLink)).reveal()
        assertEquals(listOf(otherLink), offered)
        copy(link)

        controller.focus(false).pause().newIntent(tap)
        assertEquals(null, offered)
        assertEquals(0, StrictClipboard.looks)

        controller.resume().focus(true)
        assertEquals(listOf(link), offered)
        assertFalse(controller.get().isFinishing)
    }

    @Test
    fun `looks at once if it has the focus already`() {
        val controller = open(share(otherLink)).reveal()
        copy(link)

        controller.newIntent(tap)

        assertEquals(listOf(link), offered)
    }

    @Test
    fun `a second tap looks again`() {
        copy(link)
        val controller = open(tap).reveal()

        copy(otherLink)
        controller.focus(false).newIntent(tap).focus(true)

        assertEquals(listOf(otherLink), offered)
    }

    @Test
    fun `a shared link does not wait for the clipboard`() {
        copy(link)
        val controller = open(tap)

        controller.newIntent(share(otherLink))
        controller.reveal()

        assertEquals(listOf(otherLink), offered)
        assertEquals(0, StrictClipboard.looks)
    }

    // The list of recent apps starts an app with the intent that it had the first time.
    @Test
    fun `leaves the clipboard alone if somebody comes from the recent apps`() {
        copy(link)

        val controller = open(tap.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))

        assertTrue(controller.get().isFinishing)
        assertEquals(0, StrictClipboard.looks)
        assertEquals(null, ShadowToast.getLatestToast())
    }
}

/**
 * Like the one of Android: it is empty for everybody who does not have the focus. That of
 * Robolectric shows its content to everybody.
 */
@Implements(ClipboardManager::class)
class StrictClipboard : ShadowClipboardManager() {
    @Implementation
    public override fun getPrimaryClip(): ClipData? {
        looks++
        return if (isOpen) super.getPrimaryClip() else null
    }

    companion object {
        /** Whether the app has the focus. */
        var isOpen = false

        /** How often somebody has tried to read it. */
        var looks = 0
    }
}
