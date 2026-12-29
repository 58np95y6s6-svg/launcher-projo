package fr.projo.launcher.system

import android.content.Context
import android.graphics.Point
import android.os.Build
import android.view.Display
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Résolution de l'écran, pour la tuile « Écran » des Réglages.
 *
 * Un boîtier Android TV dessine son interface (iBiTV et les menus de toutes les applis) à une
 * taille fixe, souvent 1920 × 1080, parfois 1280 × 720 sur les petits boîtiers, même quand la
 * sortie HDMI est en 3840 × 2160 : seules les vidéos sont décodées à la taille de la sortie. Aucune
 * appli ne peut dessiner plus fin que l'interface ; la tuile le dit, et ouvre la page du boîtier
 * où se règle la sortie.
 */
object InfosEcran {

    class Taille(largeur: Int, hauteur: Int) {
        /** Toujours en paysage (le plus grand côté d'abord). */
        val largeur = max(largeur, hauteur)
        val hauteur = min(largeur, hauteur)
        override fun equals(other: Any?) = other is Taille && other.largeur == largeur && other.hauteur == hauteur
        override fun hashCode() = largeur * 31 + hauteur
        override fun toString() = "$largeur × $hauteur"
    }

    /**
     * [interfaceTv] : taille à laquelle les applis dessinent ; [sortie] : mode HDMI (null si
     * Android ne le dit pas, avant Android 6) ; [hz] : fréquence de la sortie.
     */
    class Ecran(val interfaceTv: Taille, val sortie: Taille?, val hz: Float?)

    /** « 4K », « 1080p », « 720p »… */
    fun court(t: Taille): String = when {
        t.hauteur >= 2160 -> "4K"
        t.hauteur >= 1440 -> "1440p"
        else -> "${t.hauteur}p"
    }

    /** Texte de la tuile : « Interface 1280 × 720 · sortie 3840 × 2160 à 60 Hz ». */
    fun resume(e: Ecran): String {
        val frequence = e.hz?.takeIf { it > 0f }?.let { " à ${it.roundToInt()} Hz" } ?: ""
        return when (val s = e.sortie) {
            null -> "Interface ${e.interfaceTv}"
            e.interfaceTv -> "Interface et sortie ${e.interfaceTv}$frequence"
            else -> "Interface ${e.interfaceTv} · sortie $s$frequence"
        }
    }

    /** Remarque sous la tuile quand la sortie est plus fine que l'interface, sinon null. */
    fun remarque(e: Ecran): String? {
        val s = e.sortie ?: return null
        if (s.hauteur <= e.interfaceTv.hauteur) return null
        return "Le boîtier dessine les menus en ${court(e.interfaceTv)} (aucune appli ne peut faire plus net) · vidéos en ${court(s)}"
    }

    /** Lecture sur l'appareil ; null si Android refuse. */
    fun lire(context: Context): Ecran? = runCatching {
        @Suppress("DEPRECATION")
        val d = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        val p = Point()
        @Suppress("DEPRECATION")
        d.getRealSize(p)
        val interfaceTv = Taille(p.x, p.y)
        val mode = if (Build.VERSION.SDK_INT >= 23) modeSortie(d) else null
        // Certains téléviseurs Android déclarent la vraie sortie seulement dans une propriété système
        // (même lecture qu'ExoPlayer) : elle prime quand elle est lisible
        val propriete = tailleDeclaree()
        Ecran(interfaceTv, propriete ?: mode?.first, mode?.second)
    }.getOrNull()

    @android.annotation.TargetApi(23)
    private fun modeSortie(d: Display): Pair<Taille, Float>? {
        val m = d.mode ?: return null
        if (m.physicalWidth <= 0 || m.physicalHeight <= 0) return null
        return Taille(m.physicalWidth, m.physicalHeight) to m.refreshRate
    }

    private fun tailleDeclaree(): Taille? {
        val nom = if (Build.VERSION.SDK_INT < 28) "sys.display-size" else "vendor.display-size"
        val valeur = runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, nom) as? String
        }.getOrNull() ?: return null
        return lireTaille(valeur)
    }

    /** « 3840x2160 » → taille ; null si illisible. */
    internal fun lireTaille(texte: String): Taille? {
        val parts = texte.trim().split('x', 'X', '×')
        if (parts.size != 2) return null
        val l = parts[0].trim().toIntOrNull() ?: return null
        val h = parts[1].trim().toIntOrNull() ?: return null
        return if (l > 0 && h > 0) Taille(l, h) else null
    }
}
