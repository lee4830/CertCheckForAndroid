package com.lee4830.certcheck
import org.junit.Test
import org.junit.Assert.*
import java.time.*

class AlertPolicyTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val today = LocalDate.of(2026, 12, 2)
    private val now = today.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
    private fun expiry(days: Long) = today.plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()
    @Test fun calendarDaysAndCatchUpChooseOnlyNearestStage() {
        listOf(31L to null,30L to 30,16L to 30,15L to 15,4L to 15,3L to 3,1L to 3,0L to 3,-1L to null).forEach { (d, expected) ->
            assertEquals("days=$d", expected, alertStage(expiry(d), now, zone))
        }
    }
    @Test fun timezoneUsesCalendarDatesNotRemainingHours() {
        assertEquals(30, calendarDays(expiry(30), now, zone))
        assertEquals(29, calendarDays(expiry(30), now, ZoneId.of("UTC")))
    }
    @Test fun completeChainDetailsIncludePemAndDecodedFields() {
        val keys = java.security.KeyStore.getInstance("PKCS12").apply {
            AlertPolicyTest::class.java.getResourceAsStream("/expired.p12").use { load(it, "test-password".toCharArray()) }
        }
        val cert = keys.getCertificate("fixture") as java.security.cert.X509Certificate
        val full = describeCertificates(listOf(cert))
        assertTrue(full.contains("localhost"))
        assertTrue(full.contains("127.0.0.1"))
        assertTrue(full.contains("RSA"))
        assertTrue(full.contains("일련번호"))
        assertTrue(full.contains("-----BEGIN CERTIFICATE-----"))
        assertTrue(full.contains(java.util.Base64.getMimeEncoder(64, byteArrayOf(10)).encodeToString(cert.encoded)))
    }
}
