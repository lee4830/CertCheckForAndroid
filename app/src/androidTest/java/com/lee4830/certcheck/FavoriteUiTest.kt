package com.lee4830.certcheck

import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.matcher.ViewMatchers.*
import org.junit.Assert.*
import org.junit.Test

class FavoriteUiTest {
    private fun find(view: View, predicate:(View)->Boolean): View? {
        if(predicate(view)) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),predicate)?.let{return it}
        return null
    }
    @Test fun favoriteStillRefreshesAfterHistoryIsCleared() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("certcheck",0)
        prefs.edit().clear().commit()
        val store=LocalStore(prefs)
        val endpoint=Endpoint("favorite-boundary.invalid",443)
        val now=System.currentTimeMillis()
        store.addHistory(HistoryEntry("favorite-boundary",endpoint,now,
            Inspection(now-1000,now+4000,"s","i","fp","TLS",true,true,null),null))
        store.addFavorite(endpoint)
        store.clearHistory()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.showTab(1) }
            Thread.sleep(4500)
            scenario.onActivity { screen ->
                assertNotNull(find(screen.window.decorView) { it is android.widget.TextView && it.text.toString().contains("만료됨") })
            }
        }
    }
    @Test fun nicknameAndIconsAreSeparateFromEndpointAndDetailsCopyAll() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("certcheck",0)
        prefs.edit().clear().commit()
        val store=LocalStore(prefs)
        val endpoint=Endpoint("example.com",443)
        val cert=Inspection(0,1900000000000,"CN=test","CN=issuer","AA:BB","TLSv1.3",true,true,null,"SAN: example.com\n-----BEGIN CERTIFICATE-----\nFULL-CONTENT\n-----END CERTIFICATE-----","TLS_AES_256_GCM_SHA384")
        store.addHistory(HistoryEntry("details",endpoint,1234,cert,null));store.addFavorite(endpoint)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { screen ->
                screen.showTab(1)
                assertNotNull(find(screen.window.decorView){it.contentDescription=="즐겨찾기 제거"})
                assertNotNull(find(screen.window.decorView){it.contentDescription=="만료 알림 켜기"})
                requireNotNull(find(screen.window.decorView){it is Button && it.text=="별명 편집"}).performClick()
            }
            onView(withHint("예: 운영 서버")).perform(replaceText("운영 서버"))
            onView(withText("저장")).inRoot(isDialog()).perform(click())
            assertEquals("운영 서버",store.favoriteItems().single().nickname)
            assertEquals(endpoint,store.favorites().single())
            scenario.recreate()
            scenario.onActivity { screen ->
                screen.showTab(3)
                assertNotNull(find(screen.window.decorView){it.contentDescription=="만료 알림 허용"})
                screen.showTab(2)
                requireNotNull(find(screen.window.decorView){it is Button && it.text=="결과 보기"}).performClick()
                requireNotNull(find(screen.window.decorView){it is Button && it.text=="인증서 상세 정보"}).performClick()
            }
            onView(withText("전체 복사")).inRoot(isDialog()).perform(click())
            scenario.onActivity {
                val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val copied=clipboard.primaryClip!!.getItemAt(0).text.toString()
                assertTrue(copied.contains("example.com:443"))
                assertTrue(copied.contains("TLS_AES_256_GCM_SHA384"))
                assertTrue(copied.contains("FULL-CONTENT"))
                assertTrue(copied.contains("AA:BB"))
            }
            onView(withText("닫기")).inRoot(isDialog()).perform(click())
        }
    }
}
