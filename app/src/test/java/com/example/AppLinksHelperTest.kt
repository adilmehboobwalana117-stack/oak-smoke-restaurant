package com.example

import android.net.Uri
import com.example.services.AppLinksHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLinksHelperTest {

    @Test
    fun parseIncomingAppLink_httpsTableQrUrl_routesToMatchedTable() {
        val uri = Uri.parse(
            "${AppLinksHelper.APP_LINK_ORIGIN}/app.html?table=tbl_7&label=Table%207#customer"
        )
        val route = AppLinksHelper.parseIncomingAppLink(uri)
        assertTrue(route.isMatchedAppLink)
        assertFalse(route.openStaffPortal)
        assertEquals("Table 7", route.tableLabel)
    }

    @Test
    fun parseIncomingAppLink_httpsPathTableUrl_routesToMatchedTable() {
        val uri = Uri.parse("${AppLinksHelper.APP_LINK_ORIGIN}/table/5")
        val route = AppLinksHelper.parseIncomingAppLink(uri)
        assertTrue(route.isMatchedAppLink)
        assertFalse(route.openStaffPortal)
        assertEquals("Table 5", route.tableLabel)
    }

    @Test
    fun parseIncomingAppLink_httpsStaffPortalUrl_opensStaffPortal() {
        val uri = Uri.parse("${AppLinksHelper.APP_LINK_ORIGIN}/download.html?portal=staff")
        val route = AppLinksHelper.parseIncomingAppLink(uri)
        assertTrue(route.isMatchedAppLink)
        assertTrue(route.openStaffPortal)
        assertNull(route.tableLabel)
    }

    @Test
    fun parseIncomingAppLink_customSchemeStaffAndTable_routesCleanly() {
        val staffRoute = AppLinksHelper.parseIncomingAppLink(Uri.parse("oaksmoke://staff"))
        assertTrue(staffRoute.isMatchedAppLink)
        assertTrue(staffRoute.openStaffPortal)

        val tableRoute = AppLinksHelper.parseIncomingAppLink(
            Uri.parse("oaksmoke://table?table=tbl_3&label=Table%203")
        )
        assertTrue(tableRoute.isMatchedAppLink)
        assertEquals("Table 3", tableRoute.tableLabel)
    }

    @Test
    fun buildAssetLinksJson_includesHandleAllUrlsAndDeduplicatedFingerprints() {
        val fp = "2e:8d:37:c3:bf:db:b3:24:81:4e:c3:6a:b9:e0:08:c1:d8:dd:dd:ed:7b:3a:49:2b:3b:ba:4b:fc:83:d8:ed:3a"
        val json = AppLinksHelper.buildAssetLinksJson(
            packageName = "com.aistudio.oakandsmoke.hsplrk",
            sha256Fingerprints = listOf(fp, fp.uppercase())
        )
        assertTrue(json.contains("\"delegate_permission/common.handle_all_urls\""))
        assertTrue(json.contains("\"package_name\": \"com.aistudio.oakandsmoke.hsplrk\""))
        assertTrue(json.contains(fp.uppercase()))
        assertEquals(1, json.split(fp.uppercase()).size - 1)
    }
}
