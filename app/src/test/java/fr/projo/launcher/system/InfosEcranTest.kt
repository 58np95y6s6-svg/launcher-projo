package fr.projo.launcher.system

import fr.projo.launcher.system.InfosEcran.Ecran
import fr.projo.launcher.system.InfosEcran.Taille
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tuile « Écran » des Réglages : textes affichés selon l'interface et la sortie du boîtier. */
class InfosEcranTest {

    @Test
    fun petitBoitierEn720pSortie4K() {
        val e = Ecran(Taille(1280, 720), Taille(3840, 2160), 60f)
        assertEquals("Interface 1280 × 720 · sortie 3840 × 2160 à 60 Hz", InfosEcran.resume(e))
        assertEquals(
            "Le boîtier dessine les menus en 720p (aucune appli ne peut faire plus net) · vidéos en 4K",
            InfosEcran.remarque(e),
        )
    }

    @Test
    fun interfaceEtSortieIdentiques() {
        val e = Ecran(Taille(1920, 1080), Taille(1920, 1080), 59.94f)
        assertEquals("Interface et sortie 1920 × 1080 à 60 Hz", InfosEcran.resume(e))
        assertNull(InfosEcran.remarque(e))
    }

    @Test
    fun sortieInconnueAvantAndroid6() {
        val e = Ecran(Taille(1920, 1080), null, null)
        assertEquals("Interface 1920 × 1080", InfosEcran.resume(e))
        assertNull(InfosEcran.remarque(e))
    }

    @Test
    fun portraitRemisEnPaysage() {
        assertEquals(Taille(1920, 1080), Taille(1080, 1920))
        assertEquals("1920 × 1080", Taille(1080, 1920).toString())
    }

    @Test
    fun libellesCourts() {
        assertEquals("4K", InfosEcran.court(Taille(3840, 2160)))
        assertEquals("1440p", InfosEcran.court(Taille(2560, 1440)))
        assertEquals("1080p", InfosEcran.court(Taille(1920, 1080)))
        assertEquals("720p", InfosEcran.court(Taille(1280, 720)))
    }

    @Test
    fun proprieteSysteme() {
        assertEquals(Taille(3840, 2160), InfosEcran.lireTaille("3840x2160"))
        assertEquals(Taille(3840, 2160), InfosEcran.lireTaille(" 3840 X 2160 "))
        assertNull(InfosEcran.lireTaille(""))
        assertNull(InfosEcran.lireTaille("3840"))
        assertNull(InfosEcran.lireTaille("0x0"))
        assertNull(InfosEcran.lireTaille("abcxdef"))
    }
}
