package com.example

import com.example.data.RestaurantConfig
import com.example.data.StaffAccessLockReason
import com.example.data.StaffMember
import com.example.data.UserProfile
import com.example.data.UserRoleTier
import com.example.data.evaluateDeliveryAvailability
import com.example.data.evaluateRestaurantOpenStatus
import com.example.data.evaluateStaffAppAccess
import com.example.data.formatMinutesTo12Hour
import com.example.data.isMinuteInWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleAndAccessPolicyTest {

    @Test
    fun overnightWindowHandlesMidnightRolloverCorrectly() {
        // 12:00 PM (720) to 1:00 AM (60)
        assertTrue(isMinuteInWindow(nowMin = 720, startMin = 720, endMin = 60)) // 12:00 PM
        assertTrue(isMinuteInWindow(nowMin = 1380, startMin = 720, endMin = 60)) // 11:00 PM
        assertTrue(isMinuteInWindow(nowMin = 0, startMin = 720, endMin = 60)) // 12:00 AM
        assertTrue(isMinuteInWindow(nowMin = 60, startMin = 720, endMin = 60)) // 1:00 AM
        assertFalse(isMinuteInWindow(nowMin = 61, startMin = 720, endMin = 60)) // 1:01 AM
        assertFalse(isMinuteInWindow(nowMin = 540, startMin = 720, endMin = 60)) // 9:00 AM
    }

    @Test
    fun formatMinutesTo12HourFormatsBoundaryTimes() {
        assertEquals("12:00 AM", formatMinutesTo12Hour(0L))
        assertEquals("12:00 PM", formatMinutesTo12Hour(720L))
        assertEquals("11:30 PM", formatMinutesTo12Hour(1410L))
        assertEquals("1:15 AM", formatMinutesTo12Hour(75L))
    }

    @Test
    fun deliveryWindowBlocksOrdersOutsideHoursAndAllowsInsideHours() {
        val cfg = RestaurantConfig(
            storeOpen = true,
            codDeliveryEnabled = true,
            deliveryStartMinutes = 720L, // 12:00 PM
            deliveryEndMinutes = 1380L, // 11:00 PM
            deliveryTimeEnforced = true
        )
        assertTrue(evaluateDeliveryAvailability(cfg, nowMin = 900).allowed) // 3:00 PM
        assertFalse(evaluateDeliveryAvailability(cfg, nowMin = 600).allowed) // 10:00 AM
        assertFalse(evaluateDeliveryAvailability(cfg, nowMin = 1400).allowed) // 11:20 PM

        val unenforced = cfg.copy(deliveryTimeEnforced = false)
        assertTrue(evaluateDeliveryAvailability(unenforced, nowMin = 600).allowed)
    }

    @Test
    fun staffAppAutoLocksExactlyOneHourAfterRestaurantClose() {
        val cfg = RestaurantConfig(
            restaurantOpenMinutes = 720L, // 12:00 PM
            restaurantCloseMinutes = 1380L, // 11:00 PM
            staffAutoLockEnabled = true,
            staffAutoLockGraceMinutes = 60L, // Locks after 12:00 AM (midnight)
            staffRequireOwnerTimePermission = false
        )
        val staff = StaffMember(id = "s1", staffId = "OS-101", fullName = "Bilal", active = true, blocked = false)
        val nowMs = 1_700_000_000_000L

        // 11:30 PM (30 min after close -> within 1h grace) => ALLOWED
        val withinGrace = evaluateStaffAppAccess(
            role = UserRoleTier.STAFF,
            config = cfg,
            userProfile = null,
            staffMember = staff,
            nowMillis = nowMs,
            nowMin = 1410
        )
        assertTrue(withinGrace.allowed)

        // 12:05 AM (65 min after close -> past 1h grace) => AUTO-LOCKED
        val lockedAfterGrace = evaluateStaffAppAccess(
            role = UserRoleTier.STAFF,
            config = cfg,
            userProfile = null,
            staffMember = staff,
            nowMillis = nowMs,
            nowMin = 5
        )
        assertFalse(lockedAfterGrace.allowed)
        assertEquals(StaffAccessLockReason.AUTO_LOCKED_AFTER_CLOSE, lockedAfterGrace.reason)

        // Owner is NEVER locked out even at 3:00 AM
        val ownerAccess = evaluateStaffAppAccess(
            role = UserRoleTier.OWNER,
            config = cfg,
            userProfile = null,
            staffMember = staff,
            nowMillis = nowMs,
            nowMin = 180
        )
        assertTrue(ownerAccess.allowed)
    }

    @Test
    fun ownerTimedGrantOverridesAutoLockAndSatisfiesRequiredPermissionMode() {
        val nowMs = 1_700_000_000_000L
        val strictCfg = RestaurantConfig(
            restaurantOpenMinutes = 720L,
            restaurantCloseMinutes = 1380L,
            staffAutoLockEnabled = true,
            staffAutoLockGraceMinutes = 60L,
            staffRequireOwnerTimePermission = true
        )
        val staffWithoutGrant = StaffMember(id = "s2", staffId = "OS-102", fullName = "Usman", active = true)
        val denied = evaluateStaffAppAccess(
            role = UserRoleTier.STAFF,
            config = strictCfg,
            userProfile = null,
            staffMember = staffWithoutGrant,
            nowMillis = nowMs,
            nowMin = 900
        )
        assertFalse(denied.allowed)
        assertEquals(StaffAccessLockReason.OWNER_PERMISSION_REQUIRED, denied.reason)

        // Grant +2 hours session permission
        val staffWithEpochGrant = staffWithoutGrant.copy(
            accessGrantStartMillis = nowMs - 60_000L,
            accessGrantUntilMillis = nowMs + 7_200_000L
        )
        val granted = evaluateStaffAppAccess(
            role = UserRoleTier.STAFF,
            config = strictCfg,
            userProfile = null,
            staffMember = staffWithEpochGrant,
            nowMillis = nowMs,
            nowMin = 180 // 3:00 AM after hours
        )
        assertTrue(granted.allowed)
        assertTrue(granted.activeGrantLabel.isNotBlank())

        // Daily recurring window grant (10:00 AM – 6:00 PM)
        val staffWithDailyWindow = staffWithoutGrant.copy(
            allowedStartMinutes = 600L,
            allowedEndMinutes = 1080L
        )
        assertTrue(
            evaluateStaffAppAccess(UserRoleTier.RIDER, strictCfg, null, staffWithDailyWindow, nowMs, nowMin = 720).allowed
        )
        assertFalse(
            evaluateStaffAppAccess(UserRoleTier.RIDER, strictCfg, null, staffWithDailyWindow, nowMs, nowMin = 1200).allowed
        )
    }

    @Test
    fun blockedCustomerAndBlockedStaffAreDeniedImmediately() {
        val cfg = RestaurantConfig(storeOpen = true, staffAutoLockEnabled = false)
        val blockedCustomer = UserProfile(userId = "u1", displayName = "Spam User", blocked = true, blockedReason = "Fake COD orders")
        val custDecision = evaluateStaffAppAccess(UserRoleTier.CUSTOMER, cfg, blockedCustomer, null)
        assertFalse(custDecision.allowed)
        assertEquals(StaffAccessLockReason.USER_BLOCKED, custDecision.reason)
        assertEquals("Fake COD orders", custDecision.detail)

        val blockedStaff = StaffMember(id = "s3", staffId = "OS-103", fullName = "Suspended", active = false, blocked = true, blockedReason = "Suspended by Owner")
        val staffDecision = evaluateStaffAppAccess(UserRoleTier.STAFF, cfg, null, blockedStaff)
        assertFalse(staffDecision.allowed)
        assertEquals(StaffAccessLockReason.STAFF_BLOCKED, staffDecision.reason)

        val status = evaluateRestaurantOpenStatus(cfg, nowMin = 800)
        assertTrue(status.openNow)
    }
}
