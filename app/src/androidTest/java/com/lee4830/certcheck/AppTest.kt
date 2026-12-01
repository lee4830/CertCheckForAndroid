package com.lee4830.certcheck

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import org.junit.Test
import org.junit.Assert.*

class StoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun testFavoritesDeduplicateAndSurviveReload() {
        val prefs = context.getSharedPreferences("test_store", 0)
        prefs.edit().clear().commit()
        val store = LocalStore(prefs)
        val endpoint = Endpoint.parse("EXAMPLE.com", "443")
        store.addFavorite(endpoint)
        store.addFavorite(Endpoint.parse("example.com", "443"))
        store.addFavorite(Endpoint.parse("example.com", "8443"))
        assertEquals(2, LocalStore(prefs).favorites().size)
        store.removeFavorite(endpoint)
        assertEquals(listOf(Endpoint("example.com", 8443)), LocalStore(prefs).favorites())
    }
    @Test fun testHistoryIsNewestFirstBoundedAndClearDoesNotDeleteFavorites() {
        val prefs = context.getSharedPreferences("test_history", 0)
        prefs.edit().clear().commit()
        val store = LocalStore(prefs)
        val endpoint = Endpoint("example.com", 443)
        store.addFavorite(endpoint)
        repeat(205) { store.addHistory(HistoryEntry(it.toString(), endpoint, it.toLong(), null, "연결 실패")) }
        assertEquals(200, LocalStore(prefs).history().size)
        assertEquals("204", store.history().first().id)
        store.deleteHistory("204")
        assertEquals("203", store.history().first().id)
        store.clearHistory()
        assertTrue(LocalStore(prefs).history().isEmpty())
        assertEquals(1, store.favorites().size)
    }
}

class AppTest {
    private fun allText(view: android.view.View): String = when (view) {
        is android.widget.TextView -> view.text.toString()
        is android.view.ViewGroup -> (0 until view.childCount).joinToString("\n") { allText(view.getChildAt(it)) }
        else -> ""
    }
    private fun findButton(view: android.view.View, label: String): android.view.View? {
        if (view is android.widget.Button && view.text.toString() == label) return view
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) findButton(view.getChildAt(i), label)?.let { return it }
        return null
    }
    @Test fun visibleResultUpdatesWhenCertificateExpires() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = LocalStore(context.getSharedPreferences("certcheck", 0))
        store.clearHistory()
        val now = System.currentTimeMillis()
        store.addHistory(HistoryEntry("boundary", Endpoint("localhost", 443), now,
            Inspection(now - 10000, now + 4000, "CN=localhost", "CN=test", "00", "TLSv1.3", true, true, null), null))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { screen ->
                screen.showTab(2)
                requireNotNull(findButton(screen.window.decorView, "결과 보기")).performClick()
                assertTrue(allText(screen.window.decorView).contains("24시간 미만"))
            }
            Thread.sleep(4500)
            scenario.onActivity { screen -> assertTrue(allText(screen.window.decorView).contains("만료됨")) }
        }
        store.clearHistory()
    }

    @Test fun launchHasDomainPortAndThreeTabsAndRetainsInput() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { screen ->
                val domain = screen.findViewById<android.widget.EditText>(MainActivity.DOMAIN_ID)
                assertNotNull(domain)
                assertNotNull(screen.findViewById<android.view.View>(MainActivity.PORT_ID))
                domain.setText("example.com")
                screen.showTab(1)
                screen.showTab(2)
                screen.showTab(0)
                assertEquals("example.com", screen.findViewById<android.widget.EditText>(MainActivity.DOMAIN_ID).text.toString())
            }
            scenario.recreate()
            scenario.onActivity { screen ->
                assertEquals("example.com", screen.findViewById<android.widget.EditText>(MainActivity.DOMAIN_ID).text.toString())
            }
        }
    }
}
