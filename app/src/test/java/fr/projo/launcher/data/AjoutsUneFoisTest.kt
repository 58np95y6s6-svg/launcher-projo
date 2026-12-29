package fr.projo.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Applis ajoutées une fois au dock dès qu'elles sont installées (AirScreen). */
class AjoutsUneFoisTest {

    private fun app(paquet: String, nom: String) = AppInfo(paquet, nom, isTvApp = true)

    @Test
    fun airScreenParSonPaquet() {
        val apps = listOf(app("com.netflix.ninja", "Netflix"), app("com.ionitech.airscreen", "AirScreen"))
        assertEquals(listOf("airscreen" to "com.ionitech.airscreen"), DefaultFavorites.ajoutsUneFois(apps))
    }

    @Test
    fun airScreenParSonNom() {
        val apps = listOf(app("com.ionitech.airscreen.tv", "Air Screen"))
        assertEquals(listOf("airscreen" to "com.ionitech.airscreen.tv"), DefaultFavorites.ajoutsUneFois(apps))
    }

    @Test
    fun rienSansAirScreen() {
        assertEquals(emptyList<Pair<String, String>>(), DefaultFavorites.ajoutsUneFois(listOf(app("com.netflix.ninja", "Netflix"))))
    }
}
