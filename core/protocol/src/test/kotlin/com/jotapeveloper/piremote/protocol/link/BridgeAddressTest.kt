package com.jotapeveloper.piremote.protocol.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BridgeAddressTest {

    private fun p(s: String) = BridgeAddress.parse(s)!!

    @Test
    fun bareIpGetsTheBridgePort() {
        val a = p("100.64.1.2")
        assertEquals("http://100.64.1.2:8770/", a.base.toString())
        assertEquals("100.64.1.2:8770", a.display)
    }

    @Test
    fun explicitPortIsKept() {
        assertEquals("http://100.64.1.2:9000/", p("100.64.1.2:9000").base.toString())
        // explicit :80 is kept as the port (OkHttp just doesn't print the default)
        assertEquals(80, p("http://host:80").base.port)
    }

    @Test
    fun startupLinkCarriesTheToken() {
        val a = p("http://100.64.1.2:8770/?token=abc_DEF-123")
        assertEquals("abc_DEF-123", a.token)
        assertNull(a.pairCode)
    }

    @Test
    fun qrLinkCarriesThePairCode() {
        val a = p("http://100.64.1.2:8770/?pair=XyZ")
        assertEquals("XyZ", a.pairCode)
        assertNull(a.token)
    }

    @Test
    fun httpsTailscaleServeUsesItsDefaultPort() {
        val a = p("https://box.tail1234.ts.net/")
        assertEquals("https://box.tail1234.ts.net/", a.base.toString())
        assertEquals("box.tail1234.ts.net", a.display)
        assertEquals("wss://box.tail1234.ts.net/ws?token=t", a.wsUrl("t"))
    }

    @Test
    fun wsUrlEncodesTheToken() {
        assertEquals("ws://h:8770/ws?token=a%2Bb%26c", p("h").wsUrl("a+b&c"))
    }

    @Test
    fun pathAndJunkAreDropped() {
        assertEquals("http://h:8770/", p("  http://h:8770/some/path#x  ").base.toString())
    }

    @Test
    fun garbageIsRejected() {
        assertNull(BridgeAddress.parse(""))
        assertNull(BridgeAddress.parse("two words"))
        assertNull(BridgeAddress.parse("http://"))
        assertNull(BridgeAddress.parse("ftp://h"))
    }
}
