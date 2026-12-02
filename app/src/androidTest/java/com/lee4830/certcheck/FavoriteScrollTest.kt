package com.lee4830.certcheck

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.action.ViewActions.*
import org.junit.Assert.*
import org.junit.Test

class FavoriteScrollTest {
    private fun find(view: View, predicate:(View)->Boolean): View? {
        if(predicate(view)) return view
        if(view is ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),predicate)?.let { return it }
        return null
    }
    private fun scroll(screen: MainActivity) = find(screen.window.decorView){it is ScrollView} as ScrollView
    private fun card(screen: MainActivity, endpoint: Endpoint): View {
        val scroll=scroll(screen)
        var v=requireNotNull(find(scroll){it is TextView && it.text.toString()==endpoint.label})
        while(v.parent !== scroll.getChildAt(0)) v=v.parent as View
        return v
    }
    @Test fun nicknameAndRepeatedMetadataChangesKeepVisibleItemAndScrollContainer() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=context.getSharedPreferences("certcheck",Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store=LocalStore(prefs)
        val endpoints=(0..19).map { Endpoint("server-$it.invalid",443) }
        endpoints.forEach(store::addFavorite)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.showTab(1) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            lateinit var original: ScrollView
            lateinit var anchor: Endpoint
            var offset=0
            scenario.onActivity { screen ->
                original=scroll(screen)
                anchor=store.favorites()[6]
                original.scrollTo(0,card(screen,anchor).top-30)
                offset=card(screen,anchor).top-original.scrollY
                requireNotNull(find(card(screen,anchor)){it is Button && it.text=="별명 편집"}).performClick()
            }
            onView(withHint("예: 운영 서버")).inRoot(isDialog()).perform(replaceText("운영 서버"))
            onView(withText("저장")).inRoot(isDialog()).perform(click())
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { screen ->
                assertSame("Quiet refresh must retain scroll container",original,scroll(screen))
                assertTrue(original.scrollY>0)
                assertEquals(offset,card(screen,anchor).top-original.scrollY)
                // Changing the height above the viewport must not move what the user sees.
                store.setNickname(store.favorites().first(),"A very long server nickname ".repeat(3))
                store.setFavoriteAlerts(anchor,true)
                store.setNickname(anchor,"Edited again")
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { screen ->
                assertSame(original,scroll(screen))
                assertEquals(offset,card(screen,anchor).top-original.scrollY)
                store.addFavorite(Endpoint("newest.invalid",443))
                store.removeFavorite(store.favorites()[1])
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { screen -> assertEquals(offset,card(screen,anchor).top-original.scrollY) }
        }
    }
    @Test fun newestInsertionAndOneTimeLegacyMigrationPreserveEditsAndOrder() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val p=context.getSharedPreferences("order_test",0)
        p.edit().clear().putString("favorites","""[{"host":"a.invalid","port":443,"nickname":"first","alertsEnabled":true},{"host":"b.invalid","port":443,"nickname":"second"},{"host":"c.invalid","port":443,"nickname":"third"}]""").commit()
        val a=Endpoint("a.invalid",443);val b=Endpoint("b.invalid",443);val c=Endpoint("c.invalid",443);val d=Endpoint("d.invalid",443)
        val store=LocalStore(p)
        assertEquals(listOf(c,b,a),store.favorites())
        assertEquals("first",store.favoriteItems().last().nickname)
        assertTrue(store.favoriteItems().last().alertsEnabled)
        store.setNickname(a,"edited");store.addFavorite(b);store.addFavorite(d)
        assertEquals(listOf(d,c,b,a),LocalStore(p).favorites())
        store.removeFavorite(b);store.addFavorite(b)
        assertEquals(listOf(b,d,c,a),LocalStore(p).favorites())
    }
}
