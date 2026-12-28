package com.a10miaomiao.bilimiao.music

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OriginalAppLoginTest {
    private val url = "https://passport.bilibili.com/h5-app/passport/auth/scan?auth_code=example%2Bcode&a=2"

    @Test
    fun encodesConfirmationOnceForBothVersionsOfTheWebRoute() {
        for (version in listOf(114L, 118L, 119L, 125L)) {
            val prefix = if (version < 119) "bilimiao://web/" else "bilimiao://web?url="
            val route = requireNotNull(confirmationRoute(url, version))
            assertTrue(route.startsWith(prefix))
            val encoded = route.removePrefix(prefix)
            assertEquals(url, URLDecoder.decode(encoded, "UTF-8"))
            assertTrue("&" !in encoded)
        }
    }

    @Test
    fun neverForwardsOtherOriginsOrInvalidConfirmationLinks() {
        listOf(
            "file:///data/local/test", "bilimiao://web", url.replace("https:", "http:"),
            url.replace(".com/", ".com.example.org/"), url.replace(".com/", ".com@other.example/"),
            url.replace(".com/", ".com:444/"), url.replace("auth/scan", "../redirect"),
            "https://passport.bilibili.com/other?test", url.substringBefore('?'), url + "#test",
        ).forEach { assertNull(confirmationRoute(it, 125)) }
    }
}
