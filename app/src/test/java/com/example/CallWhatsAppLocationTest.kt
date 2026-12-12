package com.example

import com.example.data.OrderChannel
import com.example.services.LocationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallWhatsAppLocationTest {

    @Test
    fun extractsShortGoogleMapsLinkFromWhatsAppMessage() {
        val raw = "Assalam o Alaikum, my house location: https://maps.app.goo.gl/XyZ987AbC123, please call on gate."
        val parsed = LocationHelper.extractLocationFromPastedText(raw)
        assertEquals("https://maps.app.goo.gl/XyZ987AbC123", parsed.locationLink)
        assertNull(parsed.lat)
        assertNull(parsed.lng)
    }

    @Test
    fun extractsCoordinatesFromGoogleMapsAtUrl() {
        val raw = "https://www.google.com/maps/place/Hasilpur/@29.692214,72.545712,17z"
        val parsed = LocationHelper.extractLocationFromPastedText(raw)
        assertEquals(raw, parsed.locationLink)
        assertNotNull(parsed.lat)
        assertNotNull(parsed.lng)
        assertEquals(29.692214, parsed.lat!!, 0.0001)
        assertEquals(72.545712, parsed.lng!!, 0.0001)
    }

    @Test
    fun extractsCoordinatesFromQueryParamUrl() {
        val raw = "https://maps.google.com/?q=29.6915,72.5461"
        val parsed = LocationHelper.extractLocationFromPastedText(raw)
        assertEquals(raw, parsed.locationLink)
        assertEquals(29.6915, parsed.lat!!, 0.0001)
        assertEquals(72.5461, parsed.lng!!, 0.0001)
    }

    @Test
    fun extractsPlainCoordinatesAndBuildsMapsLink() {
        val parsed = LocationHelper.extractLocationFromPastedText("29.6922, 72.5457")
        assertEquals("https://www.google.com/maps/search/?api=1&query=29.6922,72.5457", parsed.locationLink)
        assertEquals(29.6922, parsed.lat!!, 0.0001)
        assertEquals(72.5457, parsed.lng!!, 0.0001)
    }

    @Test
    fun rejectsUnsafeJavascriptSchemeLink() {
        val parsed = LocationHelper.extractLocationFromPastedText("javascript:alert(1)")
        assertTrue(parsed.locationLink.isBlank())
        assertNull(parsed.lat)
        assertNull(parsed.lng)
    }

    @Test
    fun resolvesOrderChannelSafely() {
        assertEquals(OrderChannel.CALL, OrderChannel.fromRaw("CALL"))
        assertEquals(OrderChannel.WHATSAPP, OrderChannel.fromRaw("whatsapp"))
        assertEquals(OrderChannel.COUNTER, OrderChannel.fromRaw("COUNTER"))
        assertEquals(OrderChannel.APP, OrderChannel.fromRaw(""))
        assertEquals(OrderChannel.APP, OrderChannel.fromRaw("UNKNOWN_VALUE"))
    }
}
