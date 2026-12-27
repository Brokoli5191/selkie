package app.brokoli5191.selkie.cookies

import androidx.test.core.app.ApplicationProvider
import okhttp3.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebAddressTest {
    /** App Startup does this on a phone. It is for the list of public suffixes in the APK. */
    @Before fun initialize() = OkHttp.initialize(ApplicationProvider.getApplicationContext())

    @Test
    fun `understands what people write and copy`() {
        val addresses =
            mapOf(
                "instagram.com" to "https://instagram.com/",
                " www.Instagram.com/ \n" to "https://www.instagram.com/",
                "instagram.com/accounts/login" to "https://instagram.com/accounts/login",
                "https://www.instagram.com/p/abc/" to "https://www.instagram.com/p/abc/",
                "Look at this: https://www.instagram.com/p/abc/!" to
                    "https://www.instagram.com/p/abc/",
                "nas.local:5001" to "https://nas.local:5001/",
                "192.168.1.5" to "https://192.168.1.5/",
                "müller.at" to "https://xn--mller-kva.at/",
            )

        assertEquals(addresses, addresses.mapValues { findWebAddress(it.key) })
    }

    // Somebody is about to type a password there.
    @Test
    fun `always opens a website with encryption`() {
        assertEquals("https://example.com/login", findWebAddress("http://example.com/login"))
        assertEquals("https://example.com/", encrypted("http://example.com"))
    }

    @Test
    fun `what is not the address of a website is not opened`() {
        for (text in
            listOf(
                "",
                "hello",
                "not an address",
                "mail@example.com",
                "javascript:alert(1)",
                "file:///data/data/app/secret.txt",
                "content://documents/1",
                "intent://example.com#Intent;scheme=https;end",
            )) {
            assertNull(text, findWebAddress(text))
        }
    }

    @Test
    fun `nobody is deceived by a name in front of the host`() {
        val address = findWebAddress("https://www.instagram.com@example.com/login")!!

        assertEquals("https://example.com/login", address)
        assertEquals("example.com", hostOf(address))
        assertEquals("example.com", hostOf("https://www.instagram.com@example.com/login"))
    }

    @Test
    fun `the first page has nothing of the rest of the address`() =
        assertEquals(
            "https://www.instagram.com/",
            homeOf("https://www.instagram.com/login?token=secret#there"),
        )

    @Test
    fun `a website has one name for all of its hosts`() {
        assertEquals("instagram.com", websiteOf("www.instagram.com"))
        assertEquals("instagram.com", websiteOf(".instagram.com"))
        assertEquals("instagram.com", websiteOf("instagram.com"))
        // Everybody can have a website below these.
        assertEquals("bbc.co.uk", websiteOf("www.bbc.co.uk"))
        assertEquals("somebody.github.io", websiteOf("somebody.github.io"))
        assertEquals("192.168.1.5", websiteOf("192.168.1.5"))
        assertEquals("localhost", websiteOf("localhost"))
    }
}
