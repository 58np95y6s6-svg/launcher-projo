package fr.projo.launcher.data

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** AirScreen reçoit le logo AirPlay dessiné par iBiTV (captures : airplay_banniere, airplay_carre). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class LogosDessinesTest {

    @Test
    fun airScreenReconnuParSonPaquetOuSonNom() {
        assertEquals("airplay", Illustrations.parPaquet("com.ionitech.airscreen")?.id)
        assertEquals("airplay", Illustrations.parLibelle("AirScreen")?.id)
        assertEquals("airplay", Illustrations.parLibelle("AirScreen - AirPlay & Cast")?.id)
        assertTrue("airplay" in Illustrations.DESSINEES)
    }

    @Test
    fun logoDessineAuxDeuxFormats() {
        for (f in FormatVisuel.entries) {
            val art = LogosDessines.dessiner("airplay", f.largeur, f.hauteur)
            assertNotNull(art)
            art!!
            assertEquals(f.largeur, art.width)
            assertEquals(f.hauteur, art.height)
            // Fond bleu dans les coins
            val coin = art.getPixel(2, 2)
            assertTrue("coin bleu attendu", (coin and 0xFF) > 0xC0 && (coin shr 16 and 0xFF) < 0x80)
            val fichier = File("build/captures/airplay_${f.name.lowercase()}.png")
            fichier.parentFile?.mkdirs()
            fichier.outputStream().use { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertNull(LogosDessines.dessiner("inconnu", 10, 10))
    }
}
