package app.brokoli5191.selkie.links

import app.brokoli5191.selkie.links.UrlNormalizer.normalize
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {
    /** All of them lead to the same thing. */
    private fun same(vararg links: String) {
        val expected = normalize(links.first())
        for (link in links) assertEquals(link, expected, normalize(link))
        assertEquals("twice", expected, normalize(expected))
    }

    /** Each of them leads to something else, or nobody can be sure that it does not. */
    private fun different(vararg links: String) {
        val byResult = links.groupBy(::normalize)
        assertEquals("$byResult", links.size, byResult.size)
    }

    @Test
    fun `the way to a website does not matter`() {
        same(
            "https://example.com/clip/7",
            "http://example.com/clip/7",
            "HTTPS://Example.COM/clip/7",
            "https://www.example.com/clip/7",
            "https://m.example.com/clip/7",
            "https://mobile.example.com/clip/7",
            "https://www.m.example.com/clip/7",
            "https://example.com:443/clip/7",
            "http://example.com:80/clip/7",
            "https://example.com/clip/7/",
            "https://example.com/clip/7?",
            "https://example.com/clip/7#comments",
            "https://example.com/clip/7#t=90",
            "https://example.com/clip/7#:~:text=hello",
        )
        same("https://example.com", "https://example.com/", "http://www.example.com/#top")
        same("https://müller.at/ä", "https://xn--mller-kva.at/%C3%A4", "https://müller.at/%c3%a4")
    }

    // Whoever types an address by hand gets there on the way.
    @Test
    fun `an address can end after the first part of it`() {
        same("https://www./x", "http://www./x")
        different("https://www./x", "https://m./x", "https://mobile./x")
    }

    @Test
    fun `everything else in an address matters`() {
        different(
            "https://example.com/clip/7",
            "https://example.com/clip/8",
            "https://example.com/clip/7/8",
            "https://example.com/Clip/7",
            "https://example.com/clip%2F7",
            "https://example.com:8080/clip/7",
            "https://somebody:secret@example.com/clip/7",
            "https://media.example.com/clip/7",
            "https://example.org/clip/7",
            "https://example.com/clip/7?a=1",
            "https://example.com/clip/7?a=2",
            "https://example.com/clip/7?a=1&a=2",
            "https://example.com/clip/7?a=2&a=1",
            "https://example.com/clip/7?a",
            "https://example.com/clip/7?A=1",
            "https://example.com/",
        )
        // These two are names of websites and not of their versions for phones.
        different("https://mobile.de/", "https://m.de/", "https://de/")
    }

    @Test
    fun `the order of parameters does not matter`() {
        same("https://example.com/?a=1&b=2&c=3", "https://example.com/?c=3&a=1&b=2")
        same("https://example.com/?a=b%20c&d=%C3%A4", "https://example.com/?d=ä&a=b+c")
    }

    @Test
    fun `parameters for the statistics do not matter`() {
        same(
            "https://example.com/watch?id=7",
            "https://example.com/watch?utm_source=app&id=7&utm_medium=social&utm_whatever=1",
            "https://example.com/watch?id=7&fbclid=IwAR0abc&gclid=x&msclkid=y",
            "https://example.com/watch?igsh=a&igshid=b&id=7&is_from_webapp=1&sender_device=pc",
        )
        // Here nobody knows what they mean.
        different(
            "https://example.com/watch",
            "https://example.com/watch?si=7",
            "https://example.com/watch?s=7",
            "https://example.com/watch?t=7",
            "https://example.com/watch?feature=7",
            "https://example.com/watch?ref=7",
        )
    }

    @Test
    fun `some websites have their pages behind the hash`() {
        different(
            "https://radiko.jp/",
            "https://radiko.jp/#!/ts/FMT/20260101000000",
            "https://radiko.jp/#!/ts/TBS/20260101000000",
            "https://music.163.com/#/song?id=1",
            "https://music.163.com/#/song?id=2",
            "https://gamejolt.com/get/soundtrack#game=1",
            "https://gamejolt.com/get/soundtrack#game=2",
        )
    }

    @Test
    fun `a video on YouTube has many addresses`() {
        same(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ?si=Zk3xYq1&t=42",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&feature=youtu.be",
            "https://www.youtube.com/watch?feature=player_embedded&v=dQw4w9WgXcQ&t=1m2s",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc&index=3&pp=ygU",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RDAMVMdQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ?feature=share",
            "https://youtube.com/shorts/dQw4w9WgXcQ/",
            "https://www.youtube.com/live/dQw4w9WgXcQ?si=abc",
            "https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1",
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/v/dQw4w9WgXcQ",
            "https://www.youtubekids.com/watch?v=dQw4w9WgXcQ",
            "http://youtube.com/watch/?v=dQw4w9WgXcQ#comments",
        )
        same(
            "https://www.youtube.com/playlist?list=PLabc_-1",
            "https://music.youtube.com/playlist?list=PLabc_-1&si=x",
            "https://m.youtube.com/playlist?list=PLabc_-1&feature=share",
        )
        same("https://www.youtube.com/@somebody", "https://youtube.com/@somebody?si=abc")
        different(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/watch?v=dqw4w9wgxcq",
            "https://www.youtube.com/watch?v=9bZkp7q19f0",
            "https://www.youtube.com/watch",
            "https://www.youtube.com/watch?list=PLabc_-1",
            "https://www.youtube.com/playlist?list=PLabc_-1",
            "https://www.youtube.com/embed/videoseries?list=PLabc_-1",
            "https://www.youtube.com/embed/live_stream?channel=UCabc",
            "https://www.youtube.com/clip/UgytZKpehg-hEMBSn3F4AaABCQ",
            "https://www.youtube.com/@somebody",
            "https://www.youtube.com/@somebody/videos",
            "https://www.youtube.com/@somebody/live",
            "https://music.youtube.com/channel/UCabc",
            "https://www.youtube.com/channel/UCabc",
        )
    }

    @Test
    fun `Twitter and X are the same`() {
        same(
            "https://x.com/somebody/status/894001459754180609",
            "https://twitter.com/somebody/status/894001459754180609",
            "https://x.com/somebody/status/894001459754180609?s=46&t=abcDEF123",
            "https://mobile.twitter.com/Somebody/status/894001459754180609?ref_src=twsrc%5Etfw",
            "https://x.com/i/status/894001459754180609",
            "https://twitter.com/i/web/status/894001459754180609",
            "https://twitter.com/statuses/894001459754180609",
            "https://fxtwitter.com/somebody/status/894001459754180609",
            "https://vxtwitter.com/somebody/status/894001459754180609/",
            "https://fixupx.com/somebody/status/894001459754180609",
        )
        same("https://x.com/i/spaces/1abc?s=20", "https://twitter.com/i/spaces/1abc")
        same("https://x.com/a/status/1/video/2", "https://twitter.com/b/status/1/video/2?s=20")
        different(
            "https://x.com/somebody/status/1",
            "https://x.com/somebody/status/2",
            "https://x.com/somebody/status/1/video/1",
            "https://x.com/somebody/status/1/video/2",
            "https://x.com/somebody/status/1/photo/1",
            "https://x.com/somebody",
            "https://x.com/somebody/media",
            "https://t.co/1",
        )
    }

    @Test
    fun `a post on TikTok is known by its number`() {
        same(
            "https://www.tiktok.com/@mira/video/7240000000000000630",
            "https://www.tiktok.com/@mira/video/7240000000000000630?is_from_webapp=1&sender_device=pc",
            "https://www.tiktok.com/@mira/video/7240000000000000630?_r=1&_t=8abc&web_id=72",
            "https://www.tiktok.com/@/video/7240000000000000630",
            "https://www.tiktok.com/@mira/photo/7240000000000000630",
            "https://m.tiktok.com/v/7240000000000000630.html?u_code=abc",
            "https://www.tiktokv.com/share/video/7240000000000000630/",
            "https://www.tiktok.com/embed/v2/7240000000000000630",
            "https://www.tiktok.com/player/v1/7240000000000000630?music_info=1",
        )
        same("https://vm.tiktok.com/ZGdhVtER2/", "https://vm.tiktok.com/ZGdhVtER2?_r=1")
        different(
            "https://www.tiktok.com/@mira/video/7240000000000000630",
            "https://www.tiktok.com/@mira/video/7240000000000000631",
            "https://vm.tiktok.com/ZGdhVtER2/",
            "https://vt.tiktok.com/ZGdhVtER2/",
            "https://www.tiktok.com/t/ZGdhVtER2/",
            "https://www.tiktok.com/@mira",
            "https://www.tiktok.com/@mira/live",
            "https://www.tiktok.com/music/original-7240000000000000630",
        )
    }

    @Test
    fun `a post on Instagram is known by its code`() {
        same(
            "https://www.instagram.com/p/Cabc_-1/",
            "https://www.instagram.com/p/Cabc_-1/?igsh=MzRlODBiNWFlZA==",
            "https://www.instagram.com/p/Cabc_-1/?img_index=2",
            "https://instagram.com/reel/Cabc_-1?utm_source=ig_web_copy_link",
            "https://www.instagram.com/reels/Cabc_-1/",
            "https://www.instagram.com/tv/Cabc_-1/",
            "https://www.instagram.com/mira/p/Cabc_-1/",
            "https://www.instagram.com/mira/reel/Cabc_-1/",
            "https://instagr.am/p/Cabc_-1/",
        )
        different(
            "https://www.instagram.com/p/Cabc_-1/",
            "https://www.instagram.com/p/cabc_-1/",
            "https://www.instagram.com/share/p/Cabc_-1/",
            "https://www.instagram.com/share/reel/Cabc_-1/",
            "https://www.instagram.com/reels/audio/1234/",
            "https://www.instagram.com/stories/mira/1234/",
            "https://www.instagram.com/mira/",
        )
    }

    @Test
    fun `other websites with several addresses for one thing`() {
        same(
            "https://www.facebook.com/watch/?v=1165557851291824",
            "https://m.facebook.com/watch/?v=1165557851291824&_rdr",
            "https://www.facebook.com/watch/live/?ref=watch_permalink&v=1165557851291824",
            "https://de-de.facebook.com/somebody/videos/1165557851291824/",
            "https://www.facebook.com/somebody/videos/a-title/1165557851291824/?mibextid=x",
            "https://www.facebook.com/video.php?v=1165557851291824",
            "https://www.facebook.com/reel/1165557851291824?fs=e&s=abc",
        )
        same(
            "https://www.facebook.com/photo/?fbid=1&set=pcb.2",
            "https://m.facebook.com/photo/?set=pcb.2&fbid=1&mibextid=abc&rdid=x",
        )
        same(
            "https://www.reddit.com/r/lavaporn/comments/8cqhub/a_volcanic_eruption/",
            "https://old.reddit.com/r/lavaporn/comments/8cqhub/",
            "https://www.reddit.com/r/lavaporn/comments/8cqhub/comment/dxi5vtx/?context=3",
            "https://reddit.com/comments/8cqhub?utm_name=iossmf&share_id=abc",
            "https://www.reddit.com/gallery/8cqhub",
            "https://redd.it/8cqhub",
        )
        same(
            "https://www.pinterest.com/pin/858146903966145189/",
            "https://www.pinterest.at/pin/858146903966145189/",
            "https://at.pinterest.com/pin/858146903966145189/?utm_source=x",
            "https://www.pinterest.co.uk/pin/a-nice-garden--858146903966145189/",
        )
        same(
            "https://www.threads.net/@zuck/post/CuW6-7KyXme",
            "https://www.threads.com/@zuck/post/CuW6-7KyXme?xmt=AQF0",
            "https://www.threads.net/t/CuW6-7KyXme",
        )
        same(
            "https://www.tumblr.com/mira/7240000630/a-title?source=share",
            "https://mira.tumblr.com/post/7240000630/a-title",
            "https://www.tumblr.com/blog/view/mira/7240000630",
        )
        same(
            "https://vimeo.com/76979871",
            "https://www.vimeo.com/76979871?share=copy",
            "https://player.vimeo.com/video/76979871?h=8272103f6e&badge=0",
            "https://vimeo.com/channels/staffpicks/76979871",
            "https://vimeo.com/showcase/123/video/76979871",
            "https://vimeo.com/groups/travelhd/videos/76979871",
            "https://vimeo.com/76979871/8272103f6e",
        )
        same(
            "https://www.dailymotion.com/video/x5kesuj",
            "https://dai.ly/x5kesuj",
            "https://www.dailymotion.com/embed/video/x5kesuj?autoplay=1",
            "https://www.dailymotion.com/video/x5kesuj_a-title_news",
            "https://www.dailymotion.com/video/x5kesuj?playlist=x7abc",
        )
        same(
            "https://www.twitch.tv/videos/6528877?t=1h2m",
            "https://m.twitch.tv/videos/6528877",
            "https://www.twitch.tv/riotgames/v/6528877",
        )
        same(
            "https://clips.twitch.tv/FaintLightGull",
            "https://www.twitch.tv/clip/FaintLightGull",
            "https://m.twitch.tv/somebody/clip/FaintLightGull?featured=false",
        )
        same(
            "https://soundcloud.com/mira/song",
            "https://m.soundcloud.com/mira/song?si=abc&utm_source=clipboard",
            "https://soundcloud.com/mira/song?in=mira/sets/all",
        )
        same(
            "https://www.xiaohongshu.com/explore/6411cf99000000001300b6d9",
            "https://www.xiaohongshu.com/discovery/item/6411cf99000000001300b6d9?xsec_token=CB3x=",
        )
    }

    @Test
    fun `other pages of these websites are not a post`() {
        different(
            "https://www.facebook.com/watch/",
            "https://www.facebook.com/somebody/videos/",
            "https://www.facebook.com/somebody/posts/1165557851291824",
            "https://www.facebook.com/permalink.php?story_fbid=1&id=2",
            "https://www.facebook.com/permalink.php?story_fbid=1&id=3",
            "https://www.facebook.com/share/v/1abc/",
            "https://www.facebook.com/share/r/1abc/",
            "https://fb.watch/1abc/",
        )
        different(
            "https://www.reddit.com/r/lavaporn/",
            "https://www.reddit.com/r/lavaporn/s/abc456GHIJ",
            "https://v.redd.it/8cqhub",
            "https://i.redd.it/8cqhub.jpg",
            "https://redd.it/8cqhub",
        )
        different(
            "https://www.pinterest.com/somebody/a-board/",
            "https://www.pinterest.at/somebody/a-board/",
            "https://pin.it/Hvt8hgT",
        )
        different(
            "https://vimeo.com/showcase/76979871",
            "https://vimeo.com/channels/76979871",
            "https://vimeo.com/ondemand/76979871",
            "https://vimeo.com/user76979871",
            "https://vimeo.com/76979871",
        )
        different(
            "https://www.twitch.tv/somebody",
            "https://www.twitch.tv/somebody/videos",
            "https://clips.twitch.tv/embed?clip=FaintLightGull",
            "https://clips.twitch.tv/embed?clip=RichLightGull",
        )
        different(
            "https://soundcloud.com/mira/song",
            "https://soundcloud.com/mira/song/s-ya8Qw",
            "https://soundcloud.com/mira/sets/all",
            "https://on.soundcloud.com/abc",
        )
        different(
            "https://www.bilibili.com/video/BV1bK411W797",
            "https://www.bilibili.com/video/BV1bK411W797?p=1",
            "https://www.bilibili.com/video/BV1bK411W797?p=2",
        )
    }

    @Test
    fun `leaves alone what is no web address`() {
        for (text in
            listOf("", "hello", "https://", "ftp://example.com/a", "https://exa mple.com")) {
            assertEquals(text, normalize(text))
        }
    }
}
