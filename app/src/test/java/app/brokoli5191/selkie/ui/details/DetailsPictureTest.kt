package app.brokoli5191.selkie.ui.details

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.selkie.ui.Samples
import app.brokoli5191.selkie.ui.component.DownloadPicture
import app.brokoli5191.selkie.ui.component.experimental.Sheet
import app.brokoli5191.selkie.ui.nobody
import app.brokoli5191.selkie.ui.theme.SelkieTheme
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
class DetailsPictureTest {
    @get:Rule val compose = createComposeRule()

    private val pictures = CopyOnWriteArrayList<Any>()

    @Before
    fun recordPictures() {
        val loader =
            ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
                .components {
                    add(
                        Interceptor { chain ->
                            pictures += chain.request.data
                            ErrorResult(image = null, chain.request, IOException())
                        },
                    )
                }
                .build()
        SingletonImageLoader.setUnsafe(loader)
    }

    @After fun forgetPictures() = SingletonImageLoader.reset()

    private fun showEntry(address: String, isFileGone: Boolean) {
        val entry = Samples.done.first().copy(thumbnailUrl = address)
        compose.setContent {
            SelkieTheme {
                Sheet(onClosed = {}) { sheet -> EntryDetails(entry, isFileGone, nobody(), sheet) }
            }
        }
        compose.onNodeWithText(entry.title).assertExists()
    }

    private val file = Samples.done.first().files.single().path

    @Test
    fun `the picture can come from the file`() {
        showEntry(address = "", isFileGone = false)

        assertEquals(listOf(DownloadPicture("", file)), pictures.distinct())
    }

    @Test
    fun `a deleted file leaves no empty space for a picture`() {
        showEntry(address = "", isFileGone = true)

        assertEquals(emptyList<Any>(), pictures)
    }

    @Test
    fun `the website may still have the picture of a deleted file`() {
        showEntry(address = "https://example.com/1.jpg", isFileGone = true)

        val picture = DownloadPicture("https://example.com/1.jpg", file)
        assertEquals(listOf(picture), pictures.distinct())
    }
}
