package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.download.FakeConnections
import app.brokoli5191.selkie.engine.ProcessOutput
import app.brokoli5191.selkie.engine.Tool
import app.brokoli5191.selkie.errors.ErrorCategory
import app.brokoli5191.selkie.errors.GalleryDlErrors
import app.brokoli5191.selkie.media.MediaType
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostLookupTest {
    private val url = "https://site.test/post/7"
    private val connections = FakeConnections()
    private val lines = mutableListOf<String>()

    private fun lookup(galleryDl: GalleryDl) =
        PostLookup(galleryDl, GalleryDlArguments("ffmpeg", File("/cache")), connections)

    private fun lookUp(play: suspend FakeGalleryDl.Run.() -> ProcessOutput) = runBlocking {
        lookup(FakeGalleryDl(play)).lookUp(url, lines::add)
    }

    private fun PostLookup.Result.error() = (this as PostLookup.Result.Failed).error

    @Test
    fun `finds the parts of a post`() {
        val result = lookUp {
            assertEquals(listOf("--", url), arguments.takeLast(2))
            print("[tiktok][info] Solving JavaScript challenge")
            answer(postJson("jpg", "jpg", "mp3"))
            end()
        }

        val post = (result as PostLookup.Result.Found).post
        assertEquals(2, post.count(MediaType.Image))
        assertEquals(1, post.count(MediaType.Audio))
        assertFalse(post.isCut)
        assertEquals(listOf("[tiktok][info] Solving JavaScript challenge"), lines)
        assertEquals(0, connections.borrowed)
    }

    @Test
    fun `what a slow website had said until then may not be all of it`() {
        val result = lookUp {
            answer(postJson("jpg", "jpg"))
            end(GalleryDlErrors.STALLED)
        }

        val post = (result as PostLookup.Result.Found).post
        assertEquals(2, post.count(MediaType.Image))
        assertTrue(post.isCut)
    }

    @Test
    fun `a phone that is too full for Python is recognized`() {
        val error = lookUp { throw IOException("No space left on device") }.error()

        assertEquals(ErrorCategory.StorageFull, error.category)
        assertEquals(Tool.GalleryDl, error.tool)
    }

    @Test
    fun `an error within the answer is an error`() {
        val result = lookUp {
            answer(
                """[[-1, {"error": "NotFoundError", "message": "Requested pin could not be found"}]]""",
            )
            end()
        }

        assertEquals(ErrorCategory.Unavailable, result.error().category)
        val message = "[gallery-dl][error] NotFoundError: Requested pin could not be found"
        assertEquals(message, result.error().message)
        // gallery-dl does not print it, so there would be no word about it in the log.
        assertEquals(listOf(message), lines)
    }

    @Test
    fun `an error has the same reason as in a download`() {
        fun error(exception: String, message: String) = lookUp {
            answer("""[[-1, {"error": "$exception", "message": "$message"}]]""")
            end()
        }
            .error()
        fun reason(exception: String, message: String) = error(exception, message).category

        assertEquals(ErrorCategory.ExtractorBroken, reason("KeyError", "'itemInfo'"))
        assertEquals(
            ErrorCategory.ExtractorBroken,
            reason("JSONDecodeError", "Expecting value: line 1 column 1 (char 0)"),
        )
        assertEquals(ErrorCategory.Network, reason("AbortExtraction", "Rate limit exceeded"))
        assertTrue(error("AbortExtraction", "Rate limit exceeded").asksForBreak)
        assertEquals(ErrorCategory.Unavailable, reason("AbortExtraction", "'Unavailable'"))
        assertEquals(
            ErrorCategory.Unavailable,
            reason("AbortExtraction", "Tweet unavailable ('None')"),
        )
        assertEquals(
            ErrorCategory.StorageFull,
            reason("OSError", "[Errno 28] No space left on device"),
        )
        // Nobody knows what this means.
        assertEquals(ErrorCategory.Unknown, reason("AbortExtraction", "Something else"))
        assertEquals(ErrorCategory.Unknown, reason("RecursionError", "maximum depth exceeded"))
    }

    @Test
    fun `a post on VK is asked for under its own address`() {
        lateinit var asked: String
        val galleryDl = FakeGalleryDl {
            asked = arguments.last()
            answer("""[[3, "https://site.test/1.jpg", {"category": "vk", "extension": "jpg"}]]""")
            end()
        }

        val result = runBlocking {
            lookup(galleryDl).lookUp("https://vk.com/somebody?w=wall1_45616")
        }

        assertEquals("https://vk.com/wall1_45616", asked)
        assertEquals("https://vk.com/wall1_45616", (result as PostLookup.Result.Found).post.url)
    }

    @Test
    fun `everything that was said is there for whoever wants to know more`() {
        val result = lookUp {
            print("[site][warning] No cookies")
            print("[site][debug] Proxy-Authorization: Basic c2Vjcm")
            answer("""[[-1, {"error": "AuthRequired", "message": "Log in"}]]""")
            end()
        }

        val log = (result as PostLookup.Result.Failed).log
        assertEquals(lines.first(), log.lines().first())
        assertEquals("[gallery-dl][error] AuthRequired: Log in", log.lines().last())
        assertFalse("c2Vjcm" in log)
        assertEquals("[gallery-dl][error] AuthRequired: Log in", result.error.message)
    }

    @Test
    fun `an error in the log counts although the answer is empty`() {
        val result = lookUp {
            print("[tiktok][error] Login required to access this post")
            answer("[]")
            end()
        }

        assertEquals(ErrorCategory.LoginRequired, result.error().category)
    }

    @Test
    fun `what is there counts more than an error about something else`() {
        val result = lookUp {
            print("[tiktok][warning] Unable to download the cover")
            answer(postJson("jpg"))
            end(4)
        }

        assertTrue(result is PostLookup.Result.Found)
    }

    @Test
    fun `an empty answer without a reason is no error`() {
        assertEquals(
            PostLookup.Result.Nothing,
            lookUp {
                print("[tiktok][info] Solving JavaScript challenge")
                answer("[]")
                end()
            },
        )
    }

    @Test
    fun `an empty answer after a warning is one`() {
        val result = lookUp {
            print("[instagram][warning] HTTP redirect to login page")
            answer("[]")
            end()
        }

        assertTrue("login page" in result.error().message)
    }

    @Test
    fun `says so if it does not know the website`() {
        val result = lookUp { end(64) }

        assertEquals(ErrorCategory.UnsupportedSite, result.error().category)
    }

    @Test
    fun `says so if it is not installed`() = runBlocking {
        val galleryDl = FakeGalleryDl { end() }
        galleryDl.version.value = null
        val lookup = lookup(galleryDl)

        assertFalse(lookup.isPossible)
        assertEquals(ErrorCategory.ComponentMissing, lookup.lookUp(url).error().category)
        assertEquals(0, connections.borrowed)
    }

    @Test
    fun `a program that cannot be started is an error and no crash`() {
        val result = lookUp { throw IOException("error=13, Permission denied") }

        assertEquals(ErrorCategory.Unknown, result.error().category)
        assertTrue("Permission denied" in result.error().message)
    }

    @Test
    fun `canceling is not an error`() = runBlocking {
        val begun = CompletableDeferred<Unit>()
        val lookup =
            lookup(
                FakeGalleryDl {
                    begun.complete(Unit)
                    awaitCancellation()
                },
            )
        var result: PostLookup.Result? = null
        val job = launch { result = lookup.lookUp(url) }
        begun.await()

        job.cancelAndJoin()

        assertEquals(null, result)
        assertEquals(0, connections.borrowed)
    }
}
