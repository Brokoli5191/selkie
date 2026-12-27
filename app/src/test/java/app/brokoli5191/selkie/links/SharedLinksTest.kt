package app.brokoli5191.selkie.links

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.SpannableString
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedLinksTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clipboard = context.getSystemService<ClipboardManager>()!!
    private val link = "https://example.com/1"
    private val otherLink = "https://example.com/2"

    private fun sent(text: CharSequence?, action: String = Intent.ACTION_SEND) =
        Intent(action).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    @Test
    fun `finds the link in what another app sends along`() {
        val intent = sent("Otters holding hands\n$link").putExtra(Intent.EXTRA_SUBJECT, otherLink)

        assertEquals(listOf(link), intent.sharedLinks())
    }

    @Test
    fun `reads a text with a style`() {
        assertEquals(listOf(link), sent(SpannableString(link)).sharedLinks())
    }

    @Test
    fun `takes nothing from an intent without a link`() {
        assertEquals(emptyList<String>(), sent(null).sharedLinks())
        assertEquals(emptyList<String>(), sent("Otters holding hands").sharedLinks())
        assertEquals(emptyList<String>(), Intent(Intent.ACTION_VIEW).sharedLinks())
        assertEquals(emptyList<String>(), sent(link, Intent.ACTION_MAIN).sharedLinks())
    }

    @Test
    fun `does not download again what was shared long ago`() {
        // The list of recent apps starts an app with the intent that it had the first time.
        val intent = sent(link).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

        assertEquals(emptyList<String>(), intent.sharedLinks())
    }

    @Test
    fun `an empty clipboard has no links`() {
        clipboard.clearPrimaryClip()

        assertEquals(emptyList<String>(), context.linksInClipboard())
    }

    @Test
    fun `finds all links in the clipboard`() {
        val clip = ClipData.newPlainText("", "Look at $link and $otherLink")
        // Some apps copy every line as a part of its own.
        clip.addItem(ClipData.Item("example.com/3"))
        clip.addItem(ClipData.Item(link))
        clipboard.setPrimaryClip(clip)

        assertEquals(
            listOf(link, otherLink, "https://example.com/3"),
            context.linksInClipboard(),
        )
    }

    @Test
    fun `takes only what can be read from a copied website`() {
        val html = """<p><a href="$link">$link</a> <img src="https://example.com/pixel.gif"></p>"""
        clipboard.setPrimaryClip(ClipData.newHtmlText("", link, html))

        assertEquals(listOf(link), context.linksInClipboard())
    }

    @Test
    fun `an address that was not copied as a text counts as well`() {
        clipboard.setPrimaryClip(ClipData.newRawUri("", Uri.parse(link)))

        assertEquals(listOf(link), context.linksInClipboard())
    }

    @Test
    fun `a link is shown the way people write it`() {
        assertEquals("example.com/watch?v=1", "https://www.example.com/watch?v=1".forDisplay)
        assertEquals("example.com", "https://example.com".forDisplay)
        assertEquals("example.com?q=1", "https://example.com?q=1".forDisplay)
    }

    @Test
    fun `nobody sees the login in a link`() {
        assertEquals("example.com/1", "https://otter:secret@example.com/1".forDisplay)
        assertEquals("example.com/@otters", "https://example.com/@otters".forDisplay)
    }

    @Test
    fun `the website is what stands between the login and the page`() {
        assertEquals("example.com", "https://www.example.com/watch?v=1".host)
        assertEquals("example.com", "https://example.com?next=https://example.org/@otters".host)
        assertEquals("example.com", "https://otter:secret@www.example.com/1".host)
        // A command can have several links.
        assertEquals("example.com", "https://example.com\nhttps://example.org".host)
    }
}
