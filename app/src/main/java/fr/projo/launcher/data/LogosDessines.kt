package fr.projo.launcher.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import kotlin.math.min

/**
 * Logos dessinés par iBiTV, sans image livrée (voir [Illustrations.DESSINEES]) :
 *  - « airplay » : pour AirScreen, qui reçoit la recopie d'écran AirPlay de l'iPhone. Écran et
 *    triangle blancs (glyphe « airplay » des icônes Material, licence Apache 2.0) sur un dégradé
 *    bleu ; la bannière 16:9 ajoute le mot « AirPlay ».
 */
internal object LogosDessines {

    /** Glyphe dans un repère 24 × 24 (dessin utile : x de 1 à 23, y de 3 à 22). */
    private const val AIRPLAY =
        "M6,22h12l-6,-6zM21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h4v-2H3V5h18v12h-4v2h4c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z"

    const val BLEU_HAUT = 0xFF3EA0FF
    const val BLEU_BAS = 0xFF0A5BD3

    /** Image [w] × [h] du logo [id] ; null si iBiTV ne sait pas le dessiner. */
    fun dessiner(id: String, w: Int, h: Int): Bitmap? = when (id) {
        "airplay" -> airPlay(w, h)
        else -> null
    }

    private fun airPlay(w: Int, h: Int): Bitmap {
        val art = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(art)
        c.drawRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), BLEU_HAUT.toInt(), BLEU_BAS.toInt(), Shader.TileMode.CLAMP)
                isDither = true
            },
        )
        val blanc = android.graphics.Color.WHITE
        val banniere = w > h * 1.2f
        // Carré : le glyphe tient dans le cercle central (l'icône est aussi découpée en rond)
        val taille = if (banniere) h * 0.44f else min(w, h) * 0.5f
        val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blanc
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = h * 0.2f
        }
        val ecart = taille * 0.22f
        val mot = "AirPlay"
        val largeurGroupe = if (banniere) taille + ecart + texte.measureText(mot) else taille
        val x0 = (w - largeurGroupe) / 2f
        // Centre du dessin utile (y 3 à 22 → 12,5) au milieu de l'image
        val y0 = h / 2f - taille * 12.5f / 24f
        val chemin = PathParser.createPathFromPathData(AIRPLAY)
        chemin.transform(Matrix().apply {
            setScale(taille / 24f, taille / 24f)
            postTranslate(x0, y0)
        })
        c.drawPath(chemin, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blanc })
        if (banniere) {
            val m = texte.fontMetrics
            c.drawText(mot, x0 + taille + ecart, h / 2f - (m.ascent + m.descent) / 2f, texte)
        }
        return art
    }
}
