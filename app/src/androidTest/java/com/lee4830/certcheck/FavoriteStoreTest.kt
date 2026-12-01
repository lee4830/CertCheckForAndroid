package com.lee4830.certcheck
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*

class FavoriteStoreTest {
    private fun prefs() = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("favorite_migration_test",0).also { it.edit().clear().commit() }
    private val endpoint = Endpoint("example.com",443)
    private fun cert(fp: String = "A") = Inspection(0,1900000000000,"subject","issuer",fp,"TLSv1.3",true,true,null)
    @Test fun migrationRetainsLastKnownCertificateAfterClearingLegacyHistory() {
        val p=prefs()
        LocalStore(p).addHistory(HistoryEntry("old",endpoint,100,cert(),null))
        p.edit().putString("favorites", "[{\"host\":\"example.com\",\"port\":443}]").commit()
        val migrated=LocalStore(p)
        migrated.clearHistory()
        assertEquals("A",migrated.favoriteItems().single().inspection?.fingerprint)
    }
    @Test fun oldFavoritesGainMetadataWithoutLosingEndpoints() {
        val p=prefs()
        p.edit().putString("favorites", "[{\"host\":\"example.com\",\"port\":443}]").commit()
        val store=LocalStore(p)
        assertEquals(listOf(endpoint), store.favorites())
        assertEquals("", store.favoriteItems().single().nickname)
        assertFalse(store.favoriteItems().single().alertsEnabled)
        store.setNickname(endpoint,"  운영 서버  ")
        store.setFavoriteAlerts(endpoint,true)
        val reload=LocalStore(p).favoriteItems().single()
        assertEquals("운영 서버",reload.nickname)
        assertTrue(reload.alertsEnabled)
        store.addFavorite(endpoint)
        assertEquals(reload,store.favoriteItems().single())
    }
    @Test fun deliveryIsDeduplicatedAndRenewalResetsStagesWithoutLosingNickname() {
        val store=LocalStore(prefs())
        store.addFavorite(endpoint)
        store.setNickname(endpoint,"production")
        store.setFavoriteAlerts(endpoint,true)
        store.setNotificationsEnabled(true)
        store.updateFavoriteCertificate(endpoint,cert(),100)
        var deliveries=0
        assertTrue(store.deliverAlert(endpoint,cert(),30) { deliveries++; true })
        assertFalse(store.deliverAlert(endpoint,cert(),30) { deliveries++; true })
        assertTrue(store.deliverAlert(endpoint,cert(),15) { deliveries++; true })
        assertFalse(store.deliverAlert(endpoint,cert(),3) { false })
        assertTrue(store.deliverAlert(endpoint,cert(),3) { deliveries++; true })
        assertEquals(3,deliveries)
        store.updateFavoriteCertificate(endpoint,cert("B"),200)
        assertTrue(store.deliverAlert(endpoint,cert("B"),30) { deliveries++; true })
        assertFalse(store.deliverAlert(endpoint,cert(),3) { deliveries++; true })
        assertEquals("production",store.favoriteItems().single().nickname)
        store.setFavoriteAlerts(endpoint,false)
        assertFalse(store.deliverAlert(endpoint,cert("B"),15) { deliveries++; true })
        store.removeFavorite(endpoint)
        store.updateFavoriteCertificate(endpoint,cert(),300)
        assertTrue(store.favoriteItems().isEmpty())
    }
    @Test fun fullDetailsPersistInHistoryAndFavoriteEvenAfterHistoryCleared() {
        val store=LocalStore(prefs())
        val result=cert().copy(certificateDetails="FULL PEM CONTENT",cipherSuite="TLS_AES_256_GCM_SHA384")
        store.addHistory(HistoryEntry("one",endpoint,100,result,null))
        store.addFavorite(endpoint)
        assertEquals("FULL PEM CONTENT",store.history().single().inspection!!.certificateDetails)
        store.clearHistory()
        assertEquals("FULL PEM CONTENT",store.favoriteItems().single().inspection!!.certificateDetails)
    }
}
