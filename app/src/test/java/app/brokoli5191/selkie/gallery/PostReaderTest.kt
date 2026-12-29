package app.brokoli5191.selkie.gallery

import app.brokoli5191.selkie.links.websiteName
import app.brokoli5191.selkie.media.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The samples have the shape of real answers of version 1.32.23, with made-up content. */
class PostReaderTest {
    private val link = "https://example.invalid/post"

    private fun read(answer: String, link: String = this.link): PostReader =
        PostReader(link).apply { answer.trimIndent().lines().forEach(::add) }

    private fun post(answer: String, link: String = this.link): Post = read(answer, link).result()!!

    private val tikTok =
        """
        [
          [
            2,
            {
              "author": {
                "avatarLarger": "https://p16.example.invalid/a.jpeg",
                "id": "6900000000000000001",
                "nickname": "Mira im Garten",
                "uniqueId": "mira.garten"
              },
              "category": "tiktok",
              "challenges": [
                {
                  "id": "1",
                  "title": "garten"
                }
              ],
              "desc": "Erste Paradeiser \ud83c\udf45 \"heuer\"\nund mehr [1] {2}",
              "id": "7240000000000000630",
              "selkie_page": "https://www.tiktok.com/@mira.garten/photo/7240000000000000630"
            }
          ],
          [
            3,
            "https://p16.example.invalid/one~tplv-photomode-image.jpeg?x-expires=1\u0026x-signature=a",
            {
              "category": "tiktok",
              "extension": "jpeg",
              "filename": "one~tplv-photomode-image",
              "height": 1000,
              "num": 1,
              "selkie_page": "https://www.tiktok.com/@mira.garten/photo/7240000000000000630",
              "title": "Erste Paradeiser",
              "type": "image",
              "width": 750
            }
          ],
          [
            3,
            "https://p19.example.invalid/two~tplv-photomode-image.jpeg",
            {
              "extension": "jpeg",
              "num": 2,
              "selkie_page": "https://www.tiktok.com/@mira.garten/photo/7240000000000000630",
              "type": "image",
              "width": 1080,
              "height": 1276
            }
          ],
          [
            3,
            "https://v16m.example.invalid/sound",
            {
              "duration": 29,
              "extension": "mp3",
              "height": 0,
              "num": 0,
              "selkie_page": "https://www.tiktok.com/@mira.garten/photo/7240000000000000630",
              "type": "audio",
              "width": 0
            }
          ]
        ]
        """

    @Test
    fun `reads the pictures and the music of a TikTok post`() {
        val post = post(tikTok, "https://vm.tiktok.com/ZMabcdef1/")

        assertEquals("TikTok", post.website)
        assertEquals("7240000000000000630", post.id)
        assertEquals("Erste Paradeiser \uD83C\uDF45 \"heuer\"", post.title)
        assertEquals("mira.garten", post.author)
        assertEquals("https://www.tiktok.com/@mira.garten/photo/7240000000000000630", post.url)
        assertEquals(
            listOf(MediaType.Image, MediaType.Image, MediaType.Audio),
            post.parts.map(PostPart::type),
        )
        assertEquals(listOf(1, 2, 3), post.parts.map(PostPart::number))
        assertEquals(listOf(1, 2, 1), post.parts.map(PostPart::position))
        assertEquals(listOf(2, 2, 1), post.parts.map(PostPart::siblings))

        val (first, _, sound) = post.parts
        assertEquals(
            "https://p16.example.invalid/one~tplv-photomode-image.jpeg" +
                "?x-expires=1&x-signature=a",
            first.previewUrl,
        )
        assertEquals(750 to 1000, first.width to first.height)
        assertEquals("", sound.previewUrl)
        assertEquals(29, sound.duration)
        assertNull(sound.width)
    }

    @Test
    fun `the way the answer is written does not matter`() {
        val lines = tikTok.trimIndent().lines()
        val pieces = PostReader(link).apply { add(lines.joinToString("") { it.trim() }) }

        assertEquals(read(tikTok).result(), pieces.result())
    }

    @Test
    fun `a post with pictures and a video offers both`() {
        val post =
            post(
                """
                [
                  [2, {"author": {"name": "nola", "nick": "Nola K."}, "category": "twitter",
                       "content": "two of them", "tweet_id": 1577000000000000696}],
                  [3, "https://pbs.twimg.com/media/FeX?format=jpg&name=orig",
                      {"extension": "jpg", "num": 1, "type": "photo", "width": 1800, "height": 2000}],
                  [3, "https://video.twimg.com/ext_tw_video/1/pu/vid/720x800/k.mp4",
                      {"bitrate": 2176000, "duration": 2.466, "extension": "mp4", "num": 2,
                       "type": "video"}]
                ]
                """,
            )

        assertEquals("Twitter", post.website)
        assertEquals("1577000000000000696", post.id)
        assertEquals("Nola K.", post.author)
        assertEquals("two of them", post.title)
        assertEquals(link, post.url)
        assertEquals(1, post.count(MediaType.Image))
        assertEquals(1, post.count(MediaType.Video))
        assertEquals(
            "https://pbs.twimg.com/media/FeX?format=jpg&name=small",
            post.parts[0].previewUrl,
        )
        assertEquals(2, post.parts[1].duration)
    }

    @Test
    fun `what is not offered counts all the same`() {
        val post =
            post(
                """
                [
                  [2, {"category": "pinterest", "id": "851", "grid_title": "A story"}],
                  [3, "https://i.pinimg.com/originals/bf/ee/47/a.png", {"extension": "png", "num": 1}],
                  [3, "text:Some words", {"extension": "txt", "num": 2}],
                  [3, "ytdl:https://v1.pinimg.com/videos/a.m3u8",
                      {"extension": "mp4", "num": 3, "duration": 42883,
                       "thumbnail": "https://i.pinimg.com/videos/a.jpg"}],
                  [3, "https://example.invalid/model.mview", {"extension": "mview", "num": 4}],
                  [3, "https://i.pinimg.com/originals/69/be/b3/b.jpg", {"extension": "jpg", "num": 5}]
                ]
                """,
            )

        assertEquals(listOf(1, 3, 5), post.parts.map(PostPart::number))
        assertEquals("https://i.pinimg.com/474x/bf/ee/47/a.jpg", post.parts[0].previewUrl)
        assertEquals("https://i.pinimg.com/videos/a.jpg", post.parts[1].previewUrl)
        assertEquals(MediaType.Video, post.parts[1].type)
    }

    // yt-dlp divides it by 1000 as well.
    @Test
    fun `only Pinterest counts in milliseconds`() {
        fun duration(website: String, duration: String) =
            post(
                    """
                    [
                      [2, {"category": "$website", "id": "851", "title": "A story"}],
                      [3, "https://example.invalid/a.mp4",
                          {"extension": "mp4", "duration": $duration}]
                    ]
                    """,
                )
                .parts
                .single()
                .duration

        assertEquals(43, duration("pinterest", "42883"))
        assertEquals(3600, duration("pinterest", "3600000"))
        assertNull(duration("pinterest", "42"))
        assertEquals(42883, duration("twitter", "42883"))
        assertEquals(43, duration("twitter", "42.883"))
        assertNull(duration("twitter", "0"))
        assertNull(duration("twitter", "null"))
    }

    @Test
    fun `an album has the name of the album and not of its first picture`() {
        val post =
            post(
                """
                [
                  [2, {"category": "imgur", "id": "693j2Kr", "title": "one", "num": 1,
                       "album": {"id": "TcBmQ", "title": "Holiday", "image_count": 2}}],
                  [3, "https://i.imgur.com/693j2Kr.jpg", {"extension": "jpg", "size": 316390}],
                  [2, {"category": "imgur", "id": "ZNalkAC", "title": "two", "num": 2,
                       "album": {"id": "TcBmQ", "title": "Holiday", "image_count": 2}}],
                  [3, "https://i.imgur.com/ZNalkAC.png", {"extension": "png", "size": "305390"}]
                ]
                """,
            )

        assertEquals("TcBmQ", post.id)
        assertEquals("Holiday", post.title)
        assertEquals("", post.author)
        assertEquals(listOf(316390L, 305390L), post.parts.map(PostPart::size))
        assertEquals("https://i.imgur.com/693j2Krl.jpg", post.parts[0].previewUrl)
    }

    @Test
    fun `counts anew on every page`() {
        fun file(page: String) =
            """[3, "https://example.invalid/a.png", {"extension": "png", "selkie_page": "$page"}]"""
        val a = "https://example.invalid/a"
        val b = "https://example.invalid/b"

        val post = post("""[[2, {"category": "site"}], ${file(a)}, ${file(a)}, ${file(b)}]""")

        assertEquals(listOf(a to 1, a to 2, b to 1), post.parts.map { it.page to it.number })
        assertEquals(link, post.url)
        assertEquals(listOf(1, 2, 3), post.parts.map(PostPart::position))
    }

    @Test
    fun `texts can be HTML`() {
        val post =
            post(
                """
                [
                  [2, {"category": "mastodon.social", "id": "1037",
                       "account": {"acct": "jk", "display_name": "J. K."},
                       "content": "<p>Foxes &amp; <a href=\"x\">more</a><br>Part 3 &#127754;</p><p>End</p>"}],
                  [3, "https://files.example.invalid/ca31.png", {"extension": "png"}]
                ]
                """,
            )

        assertEquals("Foxes & more", post.title)
        assertEquals("J. K.", post.author)
        assertEquals("Mastodon.social", post.website)
    }

    @Test
    fun `a single file without any description still has a name`() {
        val post =
            post(
                """
                [
                  [2, {"category": "reddit", "extension": "jpg", "filename": "upjtjcx2npzz"}],
                  [3, "https://i.redd.it/upjtjcx2npzz.jpg", {"extension": "jpg", "filename": "upjtjcx2npzz"}]
                ]
                """,
            )

        assertEquals("upjtjcx2npzz", post.title)
        assertEquals("Reddit", post.website)
        // The next post can have a file with the same name.
        assertEquals("", post.id)
    }

    /** Both IDs of the post stand for the person, or for the highlight. */
    private fun stories(type: String, vararg codes: String): Post {
        val about =
            """"category": "instagram", "type": "$type", "post_id": "1234567",
            "post_shortcode": "EtaH", "username": "mira", "user": {"full_name": "Mira"}"""
        val files = codes.map {
            """[3, "https://example.invalid/$it.jpg", {$about, "shortcode": "$it",
            "filename": "3510000000000000001", "extension": "jpg"}]"""
        }
        return post("[[2, {$about}], ${files.joinToString()}]")
    }

    @Test
    fun `each story of a person is another one`() {
        for (type in listOf("story", "highlight")) {
            val first = stories(type, "DC2Bmc5nwAB")
            val second = stories(type, "DDZjVmpYAAC")

            assertEquals("DC2Bmc5nwAB", first.id)
            assertEquals("DDZjVmpYAAC", second.id)
            assertEquals("Mira", first.title)
        }
    }

    @Test
    fun `several stories have no ID in common`() {
        val post = stories("story", "DC2Bmc5nwAB", "DDZjVmpYAAC")

        assertEquals("", post.id)
        assertEquals("Mira", post.title)
    }

    @Test
    fun `the address of a picture has the name of the file`() {
        val link = "https://www.example.com/images/Blue%20Bay.jpg?size=large"
        val data =
            """{"category": "directlink", "subcategory": "example.com", "path": "images",
            "domain": "www.example.com", "filename": "Blue Bay", "extension": "jpg"}"""
        val post = post("""[[2, $data], [3, "$link", $data]]""", link)

        assertEquals("Blue Bay", post.title)
        assertEquals("example.com", websiteName(post.website, link))
    }

    @Test
    fun `errors stand in the answer and not in the log`() {
        val reader =
            read(
                """
                [
                  [-1, {"error": "HttpError",
                        "message": "'401 Unauthorized' for 'https://www.instagram.com/api/v1/'"}]
                ]
                """,
            )

        assertNull(reader.result())
        assertEquals(
            "[gallery-dl][error] HttpError: '401 Unauthorized' for " +
                "'https://www.instagram.com/api/v1/'",
            reader.errors,
        )
    }

    @Test
    fun `an error sounds like in the log of a download`() {
        fun error(exception: String, message: String) =
            read("""[[-1, {"error": "$exception", "message": "$message"}]]""").errors

        assertEquals("[gallery-dl][error] 'Unavailable'", error("AbortExtraction", "'Unavailable'"))
        assertEquals(
            "[gallery-dl][error] An unexpected error occurred: KeyError - 'itemInfo'",
            error("KeyError", "'itemInfo'"),
        )
        assertEquals("[gallery-dl][error] AuthRequired: Log in", error("AuthRequired", "Log in"))
        assertEquals("[gallery-dl][error] HttpError", error("HttpError", ""))
    }

    @Test
    fun `a post without files is no post`() {
        assertNull(read("[]").result())
        assertNull(read("""[[2, {"category": "bluesky", "text": "only words"}]]""").result())
        assertNull(read("").result())
        assertNull(read("Traceback (most recent call last):").result())
    }

    @Test
    fun `tells if there is more than it has asked for`() {
        fun album(size: Int) =
            List(size) { """[3, "https://example.invalid/$it.png", {"extension": "png"}]""" }
                .joinToString(",\n", """[[2, {"category": "site"}],""", "]")

        assertTrue(post(album(300)).isCut)
        assertEquals(300, post(album(300)).parts.size)
        assertTrue(!post(album(299)).isCut)
    }
}
