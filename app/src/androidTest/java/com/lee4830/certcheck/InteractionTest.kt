package com.lee4830.certcheck

import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withText
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class InteractionTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val store get() = LocalStore(context.getSharedPreferences("certcheck", 0))
    @Before fun reset() { context.getSharedPreferences("certcheck", 0).edit().clear().commit() }
    private fun find(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i), predicate)?.let { return it }
        return null
    }
    private fun button(screen: MainActivity, label: String) = requireNotNull(find(screen.window.decorView) { (it is Button && it.text.toString() == label) || it.contentDescription == label })
    private fun clear(screen: MainActivity, label: String) = requireNotNull(find(screen.window.decorView) { it.contentDescription == label })

    @Test fun keyboardDoesNotQueryAndClearButtonsPersistEmptyValues() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { screen ->
                screen.findViewById<EditText>(MainActivity.DOMAIN_ID).apply {
                    setText("example.com")
                    onEditorAction(EditorInfo.IME_ACTION_NEXT)
                }
                screen.findViewById<EditText>(MainActivity.PORT_ID).apply {
                    setText("8443")
                    onEditorAction(EditorInfo.IME_ACTION_DONE)
                }
                assertTrue("Keyboard must not start lookup", button(screen, "조회하기").isEnabled)
                clear(screen, "주소 지우기").performClick()
                clear(screen, "포트 번호 지우기").performClick()
                screen.showTab(1)
                screen.showTab(0)
                assertEquals("", screen.findViewById<EditText>(MainActivity.DOMAIN_ID).text.toString())
                assertEquals("", screen.findViewById<EditText>(MainActivity.PORT_ID).text.toString())
                assertTrue(store.history().isEmpty())
            }
            scenario.recreate()
            scenario.onActivity { screen ->
                assertEquals("", screen.findViewById<EditText>(MainActivity.DOMAIN_ID).text.toString())
                assertEquals("", screen.findViewById<EditText>(MainActivity.PORT_ID).text.toString())
            }
        }
    }

    @Test fun cancellingHeldLookupRestoresInputsAndIgnoresLateCompletion() {
        ServerSocket(0).use { server ->
            server.soTimeout = 10000
            val accepted = CountDownLatch(1)
            val release = CountDownLatch(1)
            val peer = thread {
                server.accept().use { socket -> accepted.countDown(); release.await(10, TimeUnit.SECONDS) }
            }
            try {
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    scenario.onActivity { screen ->
                        screen.findViewById<EditText>(MainActivity.DOMAIN_ID).setText("127.0.0.1")
                        screen.findViewById<EditText>(MainActivity.PORT_ID).setText(server.localPort.toString())
                        button(screen, "조회하기").performClick()
                    }
                    assertTrue(accepted.await(5, TimeUnit.SECONDS))
                    scenario.recreate()
                    scenario.onActivity { screen ->
                        button(screen, "조회 취소").performClick()
                        assertTrue(screen.findViewById<EditText>(MainActivity.DOMAIN_ID).isEnabled)
                        assertEquals("127.0.0.1", screen.findViewById<EditText>(MainActivity.DOMAIN_ID).text.toString())
                        assertTrue(button(screen, "조회하기").isEnabled)
                    }
                    release.countDown()
                    peer.join(2000)
                    Thread.sleep(250)
                    scenario.onActivity { screen ->
                        assertTrue(store.history().isEmpty())
                        assertTrue(button(screen, "조회하기").isEnabled)
                    }
                }
            } finally { release.countDown(); peer.join(2000) }
        }
    }

    @Test fun historyDeletionAlwaysRequiresConfirmation() {
        val endpoint = Endpoint("example.com", 443)
        store.addFavorite(endpoint)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            listOf("삭제", "기록 전체 삭제").forEach { label ->
                store.addHistory(HistoryEntry("delete-me", endpoint, 1, null, "실패"))
                fun open() { scenario.onActivity { screen ->
                    screen.showTab(2)
                    button(screen, label).performClick()
                    assertEquals(1, store.history().size)
                } }
                open()
                onView(withText("취소")).inRoot(isDialog()).perform(click())
                assertEquals(1, store.history().size)
                open()
                onView(withText("삭제")).inRoot(isDialog()).perform(click())
                assertTrue(store.history().isEmpty())
                assertTrue(store.isFavorite(endpoint))
            }
        }
    }

    @Test fun lookupButtonStaysOutsideScrollingContent() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { screen ->
                val action = button(screen, "조회하기")
                var parent = action.parent
                while (parent is View) {
                    assertFalse("Lookup action must stay fixed", parent is android.widget.ScrollView)
                    parent = parent.parent
                }
                val scroll = find(screen.window.decorView) { it is android.widget.ScrollView } as android.widget.ScrollView
                scroll.fullScroll(View.FOCUS_DOWN)
                assertTrue(action.isShown)
                assertTrue(action.isEnabled)
            }
        }
    }

    @Test fun everyFavoriteRemovalPathRequiresConfirmation() {
        val endpoint = Endpoint("example.com", 443)
        store.addHistory(HistoryEntry("saved", endpoint, System.currentTimeMillis(), null, "연결 실패"))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            listOf("즐겨찾기 제거", "★ 즐겨찾기 해제", "★ 즐겨찾기에서 제거").forEach { label ->
                store.addFavorite(endpoint)
                fun openRemoval() {
                    scenario.onActivity { screen ->
                        if (label == "즐겨찾기 제거") screen.showTab(1) else {
                            screen.showTab(2)
                            if (label == "★ 즐겨찾기에서 제거") button(screen, "결과 보기").performClick()
                        }
                        button(screen, label).performClick()
                        assertTrue("Must wait for confirmation", store.isFavorite(endpoint))
                    }
                }
                openRemoval()
                onView(withText("취소")).inRoot(isDialog()).perform(click())
                assertTrue(store.isFavorite(endpoint))
                openRemoval()
                onView(withText("삭제")).inRoot(isDialog()).perform(click())
                scenario.onActivity { assertFalse("Removal route: $label", store.isFavorite(endpoint)) }
                assertEquals(1, store.history().size)
            }
        }
    }
}
