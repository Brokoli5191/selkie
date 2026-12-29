package app.brokoli5191.selkie.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSitesTest {
    /** gallery-dl 1.32.23 has an extractor for each of these, and yt-dlp for hardly any. */
    @Test
    fun `some links say that there are pictures behind them`() {
        listOf(
                "https://www.tiktok.com/@mira.garten/photo/7240000000000000630",
                "https://www.tiktok.com/@mira.garten/photo/7240000000000000630?is_from_webapp=1",
                "https://i.redd.it/upjtjcx2npzz.jpg",
                "https://preview.redd.it/upjtjcx2npzz.jpg?width=640&auto=webp&s=1",
                "https://pbs.twimg.com/media/FeXmmu5VUAAyXBv?format=jpg&name=large",
                "https://pbs.twimg.com/media/FeXmmu5VUAAyXBv.jpg:large",
                "https://i.imgur.com/21yMxCS.png",
                "https://i.pinimg.com/originals/d4/f4/7f/d4f47fa2fce4c4c28475af5d94972904.jpg",
                "http://example.com/pictures/one.JPG?x=1",
                "https://www.reddit.com/gallery/hrrh23",
                "https://imgur.com/a/TcBmP",
                "https://imgur.com/gallery/some-title-eD9CT",
                "https://www.artstation.com/artwork/LQVJr",
                "https://somebody.artstation.com/projects/LQVJr",
                "https://danbooru.donmai.us/posts/294929",
                "https://www.pinterest.com/somebody/a-board/",
                "https://at.pinterest.com/somebody/a-board/",
                "https://www.flickr.com/photos/somebody/albums/72157633471741607",
                "https://www.flickr.com/photos/59437997@N05/16089302239",
                "https://flickr.com/photos/some-body/16089302239/in/photolist-qvBCYH-2nR1kLm",
                "https://m.flickr.com/photos/somebody/16089302239/",
                "https://www.deviantart.com/somebody/art/For-the-sake-10073852",
                "https://www.pixiv.net/en/artworks/966412",
                "https://www.facebook.com/photo/?fbid=10165113568399554&set=t.100064860875397",
                "https://m.facebook.com/photo.php?fbid=1221819236621541",
                "https://www.facebook.com/somebody/photos/p.1221819236621541/1221819236621541",
                "https://www.behance.net/gallery/17386197/A-Short-Story",
                "https://vk.com/album-165740836_281339889",
                "https://m.vk.ru/album-165740836_281339889",
                "https://unsplash.com/photos/lsoogGC_5dg",
                "https://www.pexels.com/photo/food-healthy-vegetables-potatoes-14302/",
                "https://500px.com/photo/222049255/queen-of-coasts",
                "https://telegra.ph/Telegraph-Test-03-28",
                "https://imgchest.com/p/3na7kr3by8d",
            )
            .forEach { assertTrue(it, PhotoSites.isPhotoLink(it)) }
    }

    @Test
    fun `others say nothing or something else`() {
        listOf(
                "https://www.tiktok.com/@mira.garten/video/7588916452304997635",
                "https://vm.tiktok.com/ZGdhVtER2/",
                "https://www.instagram.com/p/BoHk1haB5tM/",
                "https://x.com/somebody/status/894001459754180609",
                "https://x.com/somebody/status/894001459754180609/photo/1",
                "https://www.reddit.com/r/lavaporn/comments/8cqhub/a_volcanic_eruption/",
                "https://www.pinterest.com/pin/858146903966145189/",
                "https://www.pinterest.com/search/pins/?q=garden",
                "https://pin.it/Hvt8hgT",
                "https://imgur.com/21yMxCS",
                "https://www.flickr.com/photos/somebody",
                "https://www.flickr.com/photos/somebody/favorites",
                "https://www.flickr.com/photos/somebody/galleries/72157681572514792/",
                "https://i.imgur.com/21yMxCS.gifv",
                "https://www.facebook.com/watch/?v=1165557851291824",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://example.com/watch?picture=cover.jpg",
                "https://example.com/video.mp4#cover.png",
                "https://png.example.com",
                // gallery-dl takes this for the name of somebody and finds nothing.
                "https://vk.com/photo-165740836_456239017",
                "",
            )
            .forEach { assertFalse(it, PhotoSites.isPhotoLink(it)) }
    }

    @Test
    fun `knows websites whose posts can be pictures`() {
        listOf(
                "https://vm.tiktok.com/ZGdhVtER2/",
                "https://www.instagram.com/p/BoHk1haB5tM/",
                "https://x.com/somebody/status/894001459754180609",
                "https://mobile.twitter.com/i/web/status/1155074198240292865",
                "https://old.reddit.com/r/lavaporn/comments/2a00np/",
                "https://redd.it/2a00np",
                "https://www.pinterest.co.uk/pin/858146903966145189/",
                "https://at.pinterest.com/pin/858146903966145189/",
                "https://pin.it/Hvt8hgT",
                "https://bsky.app/profile/bsky.app/post/3kh5rarr3gn2n",
                "https://demo.tumblr.com/post/459265350",
                "https://m.weibo.cn/detail/4600272267522211",
            )
            .forEach { assertTrue(it, PhotoSites.hasPhotoPosts(it)) }
        listOf(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://vimeo.com/76979871",
                // gallery-dl does not support these.
                "https://www.threads.net/@somebody/post/C-abc",
                "https://www.xiaohongshu.com/explore/64f2",
                "https://nottiktok.com/@mira",
                "https://example.com/?next=https://x.com/a",
                "https://notpinterest.com/pin/1/",
            )
            .forEach { assertFalse(it, PhotoSites.hasPhotoPosts(it)) }
    }

    @Test
    fun `only some of them mix pictures with something else`() {
        listOf(
                "https://www.instagram.com/p/BoHk1haB5tM/",
                "https://www.instagram.com/stories/somebody/3570766765028588805/",
                "https://www.pinterest.at/pin/85814690396614/",
                "https://pin.it/Hvt8hgT",
                "https://www.facebook.com/somebody/posts/pfbid02mfFRpVkErLQxQ8cpD2f1h",
                "https://www.facebook.com/share/p/1abcDEF/",
                "https://vk.com/wall-165740836_281",
                "https://vk.ru/wall-165740836_281",
                "https://vk.com/somebody?w=wall-165740836_281",
            )
            .forEach { assertTrue(it, PhotoSites.mixesPicturesAndVideos(it)) }
        listOf(
                "https://vm.tiktok.com/ZGdhVtER2/",
                // The link says already that it is a video.
                "https://www.instagram.com/reel/CDg_6Y1pxWu/",
                "https://www.instagram.com/somebody/reel/CDg_6Y1pxWu/?igsh=1",
                "https://www.facebook.com/reel/1195289147628387",
                "https://m.facebook.com/watch/?v=1165557851291824",
                "https://www.facebook.com/share/v/1abcDEF/",
                "https://www.facebook.com/somebody/videos/1165557851291824/",
                "https://vk.com/video-165740836_456239017",
                "https://m.vk.com/clip-165740836_456239017",
                "https://vk.ru/video-165740836_456239017",
                "https://vk.com/somebody?z=video-165740836_456239017%2Fvideos1",
                "https://vk.com/videos1?section=all&z=video-165740836_456239017",
            )
            .forEach { assertFalse(it, PhotoSites.mixesPicturesAndVideos(it)) }
    }

    /** On X it leaves out quoted videos, and on VK all of them. */
    @Test
    fun `gallery-dl sees every video on a few websites only`() {
        assertTrue(PhotoSites.showsEveryVideo("https://www.instagram.com/p/BoHk1haB5tM/"))
        assertTrue(PhotoSites.showsEveryVideo("https://m.weibo.cn/detail/4323047042991618"))
        assertFalse(PhotoSites.showsEveryVideo("https://x.com/somebody/status/894001459754180609"))
        assertFalse(PhotoSites.showsEveryVideo("https://vk.com/wall-165740836_281"))
    }

    @Test
    fun `yt-dlp stays in the post where its text can link to anything`() {
        val tweet = "https://mobile.twitter.com/i/web/status/1155074198240292865"
        assertEquals("twitter", PhotoSites.extractorOfPost(tweet))
        assertEquals("twitter", PhotoSites.extractorOfPost("https://x.com/mira/status/20"))
        assertEquals("twitter", PhotoSites.extractorOfPost("https://fxtwitter.com/mira/status/20"))
        assertEquals(
            "bluesky",
            PhotoSites.extractorOfPost("https://bsky.app/profile/bsky.app/post/3kh5rarr3gn2n"),
        )
        listOf(
                // A player from another website is a part of these.
                "https://demo.tumblr.com/post/459265350",
                "https://pin.it/Hvt8hgT",
                "https://www.instagram.com/p/BoHk1haB5tM/",
            )
            .forEach { assertNull(it, PhotoSites.extractorOfPost(it)) }
    }

    @Test
    fun `the name of an extractor says whether yt-dlp is still in the post`() {
        fun hasLeft(url: String, extractor: String, id: String = "") =
            PhotoSites.hasLeftPost(url, extractor, id)

        val tweet = "https://x.com/mira/status/20"
        assertFalse(hasLeft(tweet, "twitter"))
        assertFalse(hasLeft(tweet, "twitter", "20"))
        assertFalse(hasLeft("https://twitter.com/statuses/20/photo/1", "twitter", "20"))
        assertTrue("another post", hasLeft(tweet, "twitter", "19"))
        assertTrue(hasLeft(tweet, "twitter:broadcast"))
        assertTrue(hasLeft(tweet, "generic"))
        assertTrue(hasLeft(tweet, "DRM"))
        assertTrue(hasLeft("https://fixupx.com/mira/status/20", "youtube"))
        assertFalse(hasLeft("https://fixupx.com/mira/status/20", "twitter", "20"))
        assertFalse(hasLeft("https://bsky.app/profile/bsky.app/post/3kh5rarr3gn2n", "Bluesky"))
        assertFalse(hasLeft("https://demo.tumblr.com/post/459265350", "Tumblr"))
        assertTrue(hasLeft("https://demo.tumblr.com/post/459265350", "youtube"))
        assertFalse(hasLeft("https://vk.com/wall-165740836_281", "vk:wallpost"))
        assertFalse(hasLeft("https://vk.com/wall-165740836_281", "vk", "456239281"))
        // Nothing is known about these.
        assertFalse(hasLeft("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "generic"))
        assertFalse(hasLeft("https://www.instagram.com/p/BoHk1haB5tM/", "generic"))
    }

    @Test
    fun `a post on X is recognized by its number`() {
        assertEquals("20", PhotoSites.numberOfPost("https://x.com/mira/status/20/photo/1?s=46"))
        assertEquals("20", PhotoSites.numberOfPost("https://mobile.twitter.com/statuses/20"))
        assertEquals("20", PhotoSites.numberOfPost("https://d.fxtwitter.com/mira/status/20.mp4"))
        assertNull(PhotoSites.numberOfPost("https://x.com/i/spaces/1eaKbrQbjoRKX"))
        assertNull(PhotoSites.numberOfPost("https://bsky.app/profile/bsky.app/post/3kh5rarr3gn2n"))
        assertNull(PhotoSites.numberOfPost("https://example.com/status/20"))
    }

    /** The links are real forms that FxTwitter explains. gallery-dl knows only the last ones. */
    @Test
    fun `gallery-dl gets the address on X`() {
        val post = "https://x.com/mira/status/20"
        for (url in
            listOf(
                "https://d.fxtwitter.com/mira/status/20",
                "https://i.fixupx.com/mira/status/20",
                "https://fxtwitter.com/mira/status/20/de",
                "https://fxtwitter.com/mira/status/20.jpg",
                "https://vxtwitter.com/mira/status/20?s=46",
                "https://x.com/mira/status/20/analytics",
                post,
            )) {
            assertEquals(url, post, PhotoSites.addressOfPost(url))
        }
        for (url in
            listOf(
                "$post/photo/1",
                "https://twitter.com/i/web/status/20",
                "https://mobile.twitter.com/mira/status/20/video/1?s=46",
                "https://x.com/mira/media",
            )) {
            assertEquals(url, PhotoSites.addressOfPost(url))
        }
    }

    @Test
    fun `on VK a post can lie above another page`() {
        fun address(url: String) = PhotoSites.addressOfPost(url)

        assertEquals("https://vk.com/wall-1_2", address("https://vk.com/somebody?w=wall-1_2"))
        assertEquals("https://m.vk.ru/wall1_2", address("https://m.vk.ru/id1?a=b&w=wall1_2&c=d#e"))
        assertEquals("https://vk.com/wall1_2", address("https://vk.com/feed?w=wall1_2_r3"))
        // gallery-dl finds nothing there, and that is better than all pictures of somebody.
        assertEquals(
            "https://vk.com/photo1_2",
            address("https://vk.com/somebody?z=photo1_2%2Falbum1_0%2Frev"),
        )
        for (url in
            listOf(
                "https://vk.com/wall-1_2",
                "https://vk.com/wall-1_2?z=photo1_2",
                "https://vk.com/album1_2?z=photo1_2%2Falbum1_2",
                "https://vk.com/somebody",
                "https://vk.com/somebody?w=page",
                "https://example.com/?next=https://vk.com/somebody?w=wall-1_2",
            )) {
            assertEquals(url, address(url))
        }
    }

    @Test
    fun `knows a profile on TikTok from a post`() {
        listOf(
                "https://www.tiktok.com/@mira.garten",
                "https://www.tiktok.com/@mira.garten/",
                "https://tiktok.com/@mira.garten?_t=8abc&_r=1",
            )
            .forEach { assertTrue(it, PhotoSites.isProfileOnTikTok(it)) }
        listOf(
                "https://www.tiktok.com/@mira.garten/video/7240000000000000630",
                "https://www.tiktok.com/@mira.garten/photo/7240000000000000630?lang=de",
                "https://vm.tiktok.com/ZGdhVtER2/",
                "https://www.youtube.com/@mira",
            )
            .forEach { assertFalse(it, PhotoSites.isProfileOnTikTok(it)) }
    }

    @Test
    fun `only on TikTok, music alone means that something is missing`() {
        assertTrue(PhotoSites.hasPicturesWithMusic("https://vm.tiktok.com/ZGdhVtER2/"))
        assertTrue(PhotoSites.hasPicturesWithMusic("https://www.tiktokv.com/share/video/72405/"))
        assertFalse(PhotoSites.hasPicturesWithMusic("https://soundcloud.com/somebody/a-song"))
    }
}
