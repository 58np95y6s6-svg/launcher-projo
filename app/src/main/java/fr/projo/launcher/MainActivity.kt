package fr.projo.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import fr.projo.launcher.ambiance.ModeAmbiance
import fr.projo.launcher.liens.ChoixQuestion
import fr.projo.launcher.liens.EnvoiTv
import fr.projo.launcher.liens.OuvertureLiens
import fr.projo.launcher.puces.PucesNfc
import fr.projo.launcher.ui.BandeauLienTv
import fr.projo.launcher.ui.EnvoyerTvDialog
import fr.projo.launcher.ui.EtatVpnTv
import fr.projo.launcher.ui.GardeFouVpnDialog
import fr.projo.launcher.ui.LocalVpnTv
import fr.projo.launcher.ui.AidePucesDialog
import fr.projo.launcher.ui.LienPuceDialog
import fr.projo.launcher.ui.PucesNfcDialog
import fr.projo.launcher.remote.ClavierTelecommande
import fr.projo.launcher.remote.HoteNavigation
import fr.projo.launcher.remote.Telecommande
import fr.projo.launcher.ui.ActionsMenuApp
import fr.projo.launcher.ui.AideAmbianceDialog
import fr.projo.launcher.ui.AideTelecommandeDialog
import fr.projo.launcher.ui.AmbianceDialog
import fr.projo.launcher.ui.EtatAmbiance
import fr.projo.launcher.ui.ExplicationMicroDialog
import fr.projo.launcher.ui.actionsMenuApp
import fr.projo.launcher.ui.AppairageDialog
import fr.projo.launcher.ui.ConfirmationAppairageDialog
import fr.projo.launcher.ui.ResumeTelecommande
import fr.projo.launcher.ui.TelephonesDialog
import fr.projo.launcher.ui.commandesAdb
import fr.projo.launcher.data.AppInfo
import fr.projo.launcher.modules.HoteModules
import fr.projo.launcher.modules.LocalHoteModules
import fr.projo.launcher.system.FireTv
import fr.projo.launcher.system.NetworkInfo
import fr.projo.launcher.ui.DiagnosticDialog
import fr.projo.launcher.ui.Design
import fr.projo.launcher.ui.DesignDialog
import fr.projo.launcher.ui.LocalDesign
import fr.projo.launcher.ui.HiddenAppsDialog
import fr.projo.launcher.ui.IconChoiceDialog
import fr.projo.launcher.ui.HomeActions
import fr.projo.launcher.ui.HomeScreen
import fr.projo.launcher.ui.LibraryScreen
import fr.projo.launcher.ui.LocalFireTv
import fr.projo.launcher.ui.LocalScale
import fr.projo.launcher.ui.MenuAction
import fr.projo.launcher.ui.MenuDialog
import fr.projo.launcher.ui.ModulesDialog
import fr.projo.launcher.ui.SettingsActions
import fr.projo.launcher.ui.SettingsPanel
import fr.projo.launcher.ui.SourcesDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import fr.projo.launcher.system.AdbLocal

/** Activité unique du launcher : c'est elle que le bouton Maison ouvre. */
class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()

    /** Appuis sur Maison pendant que le launcher est affiché (remet le focus au début). */
    private var homePresses by mutableIntStateOf(0)

    /** Recharge la liste quand une app est installée, mise à jour ou supprimée. */
    private val surChangementApps = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = vm.reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Envoyer sur la TV : réglages et suivi du VPN (pastille, liens en attente du VPN)
        EnvoiTv.demarrer(this)
        // Puces NFC et raccourci iOS : la TV écoute sur le Wi-Fi si l'une des deux fonctions est activée
        PucesNfc.demarrerSiActif(this)
        // Design NBA : classement et équipes relus du cache disque (aucune requête)
        fr.projo.launcher.nba.DonneesNba.demarrer(this)

        // Le bouton Retour ne quitte jamais l'écran d'accueil.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { /* on reste sur l'accueil */ }
        })

        // Diffusions système : un récepteur « non exporté » les reçoit quand même
        ContextCompat.registerReceiver(this, surChangementApps, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)

        // Télécommande smartphone : connexion seulement si un téléphone est appairé (voir remote.Telecommande)
        Telecommande.demarrer(this)
        // Pilotage depuis le téléphone : mises à jour d'iBiTV et liste des applis de cet accueil
        Telecommande.attacherAccueil(vm)

        setContent {
            // Échelle : interface dessinée pour 960 dp de large
            val echelle = LocalConfiguration.current.screenWidthDp / 960f
            val etat by vm.ui.collectAsStateWithLifecycle()
            // Zone de modules (ex-bandeau NBA) : modules choisis et leurs réglages
            val modules = etat.prefs.modules
            val reglagesModules = etat.prefs.reglagesModules
            val hoteModules = remember(modules, reglagesModules) {
                HoteModules(modules, reglagesModules, vm.donneesModules, vm::setReglageModule)
            }
            // VPN de la TV (pastille de Galerie) : relu quand il s'allume ou se coupe
            val vpnActif = EnvoiTv.vpnActif
            val garde = EnvoiTv.seulementVpn
            val appliVpn = remember(vpnActif, garde) { EnvoiTv.appliVpn(this)?.second }
            val etatVpn = remember(vpnActif, garde, appliVpn) { EtatVpnTv(vpnActif, garde, appliVpn) { ouvrirAppliVpn() } }
            CompositionLocalProvider(
                LocalScale provides echelle,
                LocalFireTv provides FireTv.estFireTv(this),
                LocalDesign provides Design.from(etat.prefs.design),
                LocalHoteModules provides hoteModules,
                LocalVpnTv provides etatVpn,
            ) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Contenu()
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Contenu() {
        val ui by vm.ui.collectAsStateWithLifecycle()
        val sources by vm.sources.collectAsStateWithLifecycle()

        var menuApp by remember { mutableStateOf<AppInfo?>(null) }
        var montrerMasquees by remember { mutableStateOf(false) }
        var montrerSources by remember { mutableStateOf(false) }
        var montrerDiagnostic by remember { mutableStateOf(false) }
        var montrerAide by remember { mutableStateOf(false) }
        var montrerIphone by remember { mutableStateOf(false) }
        var logoApp by remember { mutableStateOf<AppInfo?>(null) }
        var montrerBibliotheque by remember { mutableStateOf(false) }
        var montrerReglages by remember { mutableStateOf(false) }
        var montrerDesign by remember { mutableStateOf(false) }
        var montrerModules by remember { mutableStateOf(false) }
        var montrerCleTmdb by remember { mutableStateOf(false) }
        // Télécommande smartphone (Réglages → Télécommande)
        var montrerAppairage by remember { mutableStateOf(false) }
        var montrerTelephones by remember { mutableStateOf(false) }
        var montrerAideTelecommande by remember { mutableStateOf(false) }
        val etatAppairage by Telecommande.etatAppairage.collectAsStateWithLifecycle()
        val demandeAppairage by Telecommande.confirmation.collectAsStateWithLifecycle()
        val telephones by Telecommande.telephones.collectAsStateWithLifecycle()
        val connectes by Telecommande.connectes.collectAsStateWithLifecycle()
        // Mode Ambiance : explication du micro (app à ouvrir ensuite), réglages, aide
        var explicationMicroPour by remember { mutableStateOf<String?>(null) }
        var paquetApresMicro by remember { mutableStateOf<String?>(null) }
        var montrerAmbiance by remember { mutableStateOf(false) }
        // Puces NFC : réglages, lien d'une app (QR code), aide
        var montrerPuces by remember { mutableStateOf(false) }
        var lienPuce by remember { mutableStateOf<Pair<String, String>?>(null) }
        var montrerAidePuces by remember { mutableStateOf(false) }
        var montrerAideAmbiance by remember { mutableStateOf(false) }
        // Envoyer sur la TV : réglages
        var montrerEnvoyer by remember { mutableStateOf(false) }
        var versionAutorisations by remember { mutableIntStateOf(0) }
        val demandeMicro = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accorde ->
            versionAutorisations++
            val p = paquetApresMicro
            paquetApresMicro = null
            if (p != null) {
                ouvrirEnAmbiance(p)
            } else if (!accorde && !ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.RECORD_AUDIO)) {
                // Refus définitif (ou fenêtre absente) : commande adb de secours
                montrerAideAmbiance = true
            }
        }
        // Premier lancement : explication avant la fenêtre d'Android, puis ouverture de l'app
        val demarrerAmbiance: (String) -> Unit = { p ->
            if (!ModeAmbiance.micAutorise(this) && !ModeAmbiance.micDemande(this)) explicationMicroPour = p
            else ouvrirEnAmbiance(p)
        }
        // État du clavier et de l'accessibilité : relu à l'ouverture des Réglages ou de l'aide
        val resumeTel = remember(montrerReglages, montrerAideTelecommande, telephones.size, connectes.size) {
            resumeTelecommande(telephones.size, connectes.size)
        }
        // Focus rendu à l'accueil quand un panneau se ferme (sinon plus rien n'est sélectionné)
        val focusReglages = remember { FocusRequester() }
        val focusBiblio = remember { FocusRequester() }
        var focusApres by remember { mutableStateOf<FocusRequester?>(null) }
        var retourFocus by remember { mutableIntStateOf(0) }
        var refocusApresMenu by remember { mutableStateOf(false) }
        LaunchedEffect(focusApres) {
            val cible = focusApres ?: return@LaunchedEffect
            // On attend que le panneau ait disparu avant de redonner le focus
            for (essai in 1..3) {
                withFrameNanos {}
                if (runCatching { cible.requestFocus() }.isSuccess) break
            }
            focusApres = null
        }
        val maj by vm.maj.collectAsStateWithLifecycle()
        val etatAppareil by vm.snapshot.collectAsStateWithLifecycle()

        // Mise à jour : vérifiée au retour sur l'accueil (au plus toutes les 6 h)
        val cycleMaj = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(cycleMaj) {
            cycleMaj.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.checkUpdate() }
        }
        // Panneau Réglages ouvert : état de l'appareil rafraîchi toutes les 3 s
        LaunchedEffect(montrerReglages) {
            while (montrerReglages) { vm.refreshDevice(); delay(3_000) }
        }
        // Bouton Maison : ferme la bibliothèque et revient à l'accueil
        LaunchedEffect(homePresses) { montrerBibliotheque = false; montrerReglages = false }

        // Ouvre une app, ou la source HDMI pour la tuile spéciale
        val lancer: (AppInfo) -> Unit = { app ->
            if (app.packageName == AppInfo.HDMI_ID) vm.openSources()
            else if (!vm.repo.launch(app.packageName)) toast("Impossible d'ouvrir ${app.label}")
        }

        // Nom du Wi-Fi : relu au retour sur l'accueil puis toutes les 30 s
        var wifi by remember { mutableStateOf("Wi-Fi") }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    wifi = NetworkInfo.wifiLabel(this@MainActivity)
                    delay(30_000)
                }
            }
        }

        // Matchs NBA, météo… : chargés par les modules eux-mêmes (voir modules.ZoneModules),
        // seulement pendant que l'accueil est affiché

        HomeScreen(
            ui = ui,
            icons = vm.icons,
            wifiLabel = wifi,
            homePressCount = homePresses,
            retourFocus = retourFocus,
            focusReglages = focusReglages,
            focusBiblio = focusBiblio,
            actions = HomeActions(
                launch = lancer,
                openMenu = { menuApp = it },
                openLibrary = { montrerBibliotheque = true },
                sources = { vm.openSources() },
                sourcesLong = { vm.loadSourceCandidates(); montrerSources = true },
                wifi = { vm.actions.openWifi() },
                bluetooth = { vm.actions.openBluetooth() },
                settings = { vm.refreshDevice(); montrerReglages = true },
                settingsLong = { vm.actions.openSettings() },
                update = { vm.installUpdate(); vm.refreshDevice(); montrerReglages = true },
            ),
            nbaData = null,
            nbaErreur = false,
            nbaRepo = vm.nba,
            majDisponible = maj.info?.available == true,
            design = Design.from(ui.prefs.design),
        )

        if (montrerReglages) {
            SettingsPanel(
                snapshot = etatAppareil,
                maj = maj,
                version = vm.updates.versionAffichee,
                hiddenCount = ui.hiddenApps.size,
                isDefaultHome = vm.repo.currentHomePackage() == packageName,
                telecommande = resumeTel,
                actions = SettingsActions(
                    volume = { vm.changeVolume(it) },
                    mute = { vm.toggleMute() },
                    wifi = { vm.actions.openWifi() },
                    bluetooth = { vm.actions.openBluetooth() },
                    storage = { vm.actions.openStorage() },
                    update = { vm.installUpdate() },
                    checkUpdate = { vm.checkUpdate(force = true) },
                    hiddenApps = { montrerMasquees = true },
                    sources = { vm.loadSourceCandidates(); montrerSources = true },
                    homeApp = { montrerDiagnostic = true },
                    language = { vm.actions.openLanguage() },
                    date = { vm.actions.openDate() },
                    sound = { vm.actions.openSound() },
                    allSettings = { vm.actions.openSettings() },
                    ecran = { vm.actions.openDisplay() },
                    ouvertureAuto = { montrerAide = true },
                    close = { montrerReglages = false; focusApres = focusReglages },
                    design = { montrerDesign = true },
                    modules = { montrerModules = true },
                    suggestions = { montrerCleTmdb = true },
                    appairer = { Telecommande.commencerAppairage(); montrerAppairage = true },
                    telephones = { montrerTelephones = true },
                    aideTelecommande = { montrerAideTelecommande = true },
                    ambiance = { montrerAmbiance = true },
                    pucesNfc = { montrerPuces = true },
                    envoyerTv = { montrerEnvoyer = true },
                ),
            )
        }

        if (montrerBibliotheque) {
            LibraryScreen(
                ui = ui,
                icons = vm.icons,
                onLaunch = lancer,
                onMenu = { menuApp = it },
                onOpenHidden = { montrerMasquees = true },
                onClose = { montrerBibliotheque = false; focusApres = focusBiblio },
            )
        }

        menuApp?.let { app ->
            val pkg = app.packageName
            val favori = vm.isFavorite(pkg)
            val accueil = vm.isOnHome(pkg)
            // Position dans sa rangée, pour proposer « déplacer » seulement si possible
            val rangee = if (favori) ui.favorites else ui.homeApps
            val index = rangee.indexOfFirst { it.packageName == pkg }
            val actions = actionsMenuApp(
                app, favori, accueil, index, rangee.size,
                ActionsMenuApp(
                    basculerFavori = { if (favori) refocusApresMenu = true; vm.toggleFavorite(pkg) },
                    basculerAccueil = { if (accueil) refocusApresMenu = true; vm.toggleHome(pkg) },
                    deplacer = { vm.move(pkg, it) },
                    changerLogo = { logoApp = app },
                    masquer = { refocusApresMenu = true; vm.hide(pkg); toast("${app.label} masquée") },
                    infos = { vm.actions.openAppInfo(pkg) },
                    choisirEntree = { vm.loadSourceCandidates(); montrerSources = true },
                    ambiance = { demarrerAmbiance(pkg) },
                ),
            )
            MenuDialog(
                title = app.label,
                subtitle = if (app.isSpecial) null else pkg,
                actions = actions,
                onDismiss = {
                    menuApp = null
                    // La carte a disparu de l'accueil : on remet le focus sur le premier favori
                    if (refocusApresMenu && !montrerBibliotheque) retourFocus++
                    refocusApresMenu = false
                },
            )
        }
        logoApp?.let { app ->
            IconChoiceDialog(
                app = app,
                allApps = ui.allApps,
                onChoose = { vm.setIconOverride(app.packageName, it) },
                onDismiss = { logoApp = null },
            )
        }
        if (montrerDesign) {
            DesignDialog(
                current = Design.from(ui.prefs.design),
                onChoose = { vm.setDesign(it.id) },
                onDismiss = { montrerDesign = false },
            )
        }
        if (montrerModules) {
            LocalHoteModules.current?.let { hote ->
                ModulesDialog(
                    hote = hote,
                    onChoisir = { vm.setModules(it) },
                    onDismiss = { montrerModules = false },
                )
            }
        }
        if (montrerCleTmdb) {
            fr.projo.launcher.ui.StudioCleDialog(onDismiss = { montrerCleTmdb = false })
        }
        if (montrerMasquees) {
            HiddenAppsDialog(
                apps = ui.hiddenApps,
                onUnhide = { vm.unhide(it.packageName) },
                onDismiss = { montrerMasquees = false },
            )
        }
        if (montrerSources) {
            SourcesDialog(
                candidates = sources,
                allApps = ui.allApps,
                current = ui.prefs.sourcesComponent,
                onChoose = { vm.setSourcesComponent(it) },
                onDismiss = { montrerSources = false },
            )
        }
        if (montrerAide) {
            // Ouverture automatique : activation en un clic par ADB local (sans ordinateur),
            // ou à la main dans la page Accessibilité si l'appareil la propose
            val appareil = FireTv.leAppareil(this)
            MenuDialog(
                title = "Ouverture automatique",
                subtitle = "iBiTV s'ouvrira au démarrage et à chaque appui sur Maison " +
                    "(appui long sur Maison : ${FireTv.accueilDuFabricant(this)}).\n" +
                    "1. Options pour les développeurs → « Débogage ADB » : Activé.\n" +
                    "2. Choisis « Activer en un clic » puis accepte la fenêtre « Autoriser le débogage » " +
                    "(coche « Toujours autoriser »).\n" +
                    "Ce service sert aussi à la télécommande smartphone : à la demande d'un téléphone appairé, " +
                    "il lit le contenu des fenêtres pour déplacer la sélection.\n" +
                    "Après une mise à jour d'iBiTV, redémarre $appareil (ou refais « Activer en un clic ») " +
                    "pour que Maison ouvre de nouveau iBiTV tout de suite et que le téléphone puisse naviguer.",
                actions = listOf(
                    MenuAction("Activer en un clic") {
                        toast("Activation… accepte la fenêtre « Autoriser le débogage » si elle apparaît")
                        lifecycleScope.launch {
                            val erreur = withContext(Dispatchers.IO) { AdbLocal.activerOuverture(this@MainActivity) }
                            toast(erreur ?: "Ouverture automatique activée ✓")
                        }
                    },
                    MenuAction("Activer depuis un iPhone") { montrerIphone = true },
                    MenuAction("Ouvrir les options pour les développeurs") {
                        if (!FireTv.ouvrirOptionsDeveloppeur(this)) {
                            toast(
                                if (FireTv.estFireTv(this)) "Ma Fire TV → À propos : clique 7 fois sur le nom de l'appareil"
                                else "Réglages → À propos : clique 7 fois sur « Numéro de build »",
                            )
                        }
                    },
                    MenuAction("Ouvrir la page Accessibilité") {
                        if (!FireTv.ouvrirAccessibilite(this)) toast("Cette page est introuvable : utilise « Activer en un clic »")
                    },
                    MenuAction("Fermer") {},
                ),
                onDismiss = { montrerAide = false },
            )
        }
        if (montrerIphone) {
            // Activation depuis une app ADB sur iPhone (les Fire OS récents bloquent l'ADB local)
            val ip = FireTv.adresseIp() ?: if (FireTv.estFireTv(this)) "(Ma Fire TV → À propos → Réseau)" else "(Réglages → Réseau)"
            val cmds = FireTv.commandesShell(this)
            MenuDialog(
                title = "Activer depuis un iPhone",
                subtitle = "1. Options pour les développeurs → « Débogage ADB » : Activé.\n" +
                    "2. Sur l'iPhone, installe une app ADB (ex. « Bugjaeger - Mobile ADB »), même Wi-Fi que ${FireTv.leAppareil(this)}.\n" +
                    "3. Connecte-toi à $ip, port 5555, et accepte « Autoriser le débogage » sur la télé.\n" +
                    "4. Dans le terminal (shell) de l'app, tape :\n\n" + cmds.joinToString("\n\n"),
                actions = listOf(MenuAction("Fermer") {}),
                onDismiss = { montrerIphone = false },
            )
        }
        if (montrerDiagnostic) {
            DiagnosticDialog(
                currentHome = vm.repo.currentHomePackage(),
                ourPackage = packageName,
                homeCandidates = vm.repo.homeCandidates(),
                version = BuildConfigVersion.nom(this),
                onChooseHome = { vm.actions.openHomeSettings() },
                onDismiss = { montrerDiagnostic = false },
            )
        }

        // ---------------- Mode Ambiance
        explicationMicroPour?.let { p ->
            ExplicationMicroDialog(
                onContinuer = {
                    ModeAmbiance.noterMicDemande(this)
                    explicationMicroPour = null
                    paquetApresMicro = p
                    demandeMicro.launch(Manifest.permission.RECORD_AUDIO)
                },
                onPlusTard = {
                    ModeAmbiance.noterMicDemande(this)
                    explicationMicroPour = null
                    ouvrirEnAmbiance(p)
                },
            )
        }
        if (montrerAmbiance) {
            // Autorisations relues au retour d'une page système
            val cycleAmbiance = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(cycleAmbiance) {
                cycleAmbiance.repeatOnLifecycle(Lifecycle.State.RESUMED) { versionAutorisations++ }
            }
            val etatAmbiance = remember(versionAutorisations) {
                EtatAmbiance(
                    micro = ModeAmbiance.micAutorise(this),
                    notifications = ModeAmbiance.notificationsAutorisees(this),
                    service = FireTv.redirectionActive(this),
                )
            }
            AmbianceDialog(
                etat = etatAmbiance,
                onMicro = {
                    if (ModeAmbiance.micAutorise(this)) {
                        toast("Son en direct déjà autorisé")
                    } else {
                        ModeAmbiance.noterMicDemande(this)
                        demandeMicro.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onNotifications = {
                    if (ModeAmbiance.notificationsAutorisees(this)) toast("Accès aux notifications déjà donné")
                    else if (!ouvrirPageNotifications()) montrerAideAmbiance = true
                },
                onService = { montrerAmbiance = false; montrerAide = true },
                onAide = { montrerAideAmbiance = true },
                onDismiss = { montrerAmbiance = false },
            )
        }
        if (montrerAideAmbiance) {
            val ip = FireTv.adresseIp()
            AideAmbianceDialog(
                commandes = listOfNotNull(ip?.let { "./adb connect $it:5555" }) + ModeAmbiance.commandesAdb(this),
                onDismiss = { montrerAideAmbiance = false; versionAutorisations++ },
            )
        }

        // ---------------- Puces NFC
        if (montrerPuces) {
            val ip = remember { FireTv.adresseIp() }
            PucesNfcDialog(
                apps = ui.allApps,
                ip = ip,
                onApp = { app, adresse ->
                    if (ip == null) toast("Fire TV sans réseau : connecte-le au Wi-Fi")
                    else lienPuce = app.label to PucesNfc.lien(ip, adresse)
                },
                onAide = { montrerAidePuces = true },
                onDismiss = { montrerPuces = false },
            )
        }
        lienPuce?.let { (app, lien) -> LienPuceDialog(app, lien, onDismiss = { lienPuce = null }) }
        if (montrerAidePuces) AidePucesDialog(FireTv.adresseIp(), onDismiss = { montrerAidePuces = false })

        // ---------------- Envoyer sur la TV
        if (montrerEnvoyer) {
            val ip = remember { FireTv.adresseIp() }
            val navigateurs = remember { OuvertureLiens.choixPages(this) }
            val appliVpn = remember { EnvoiTv.appliVpn(this)?.second }
            EnvoyerTvDialog(
                navigateurs = navigateurs,
                appliVpn = appliVpn,
                ip = ip,
                onOuvrirVpn = { ouvrirAppliVpn() },
                onDismiss = { montrerEnvoyer = false },
            )
        }
        // Bandeau « … envoyé par … — Ouverture dans … » (environ 1 s avant l'ouverture d'un lien)
        EnvoiTv.bandeau?.let { BandeauLienTv(it) }
        // Garde-fou du raccourci iOS (VPN coupé) : par-dessus tout, même au retour sur l'accueil
        EnvoiTv.question?.let { q ->
            GardeFouVpnDialog(
                q,
                onAllumer = if (q.appliVpn != null) ({ EnvoiTv.repondre(ChoixQuestion.ALLUMER_VPN) }) else null,
                onSansVpn = { EnvoiTv.repondre(ChoixQuestion.SANS_VPN) },
                onAnnuler = { EnvoiTv.repondre(ChoixQuestion.ANNULER) },
            )
        }

        // ---------------- Télécommande smartphone
        if (montrerAppairage) {
            val diagnostic by Telecommande.diagnostic.collectAsState()
            AppairageDialog(
                etat = etatAppairage,
                onNouveauCode = { Telecommande.commencerAppairage() },
                onFermer = { montrerAppairage = false; Telecommande.arreterAppairage() },
                diagnostic = diagnostic,
            )
        }
        if (montrerTelephones) {
            TelephonesDialog(
                telephones = telephones,
                connectes = connectes,
                onRenommer = { id, nom -> Telecommande.renommer(id, nom) },
                onRevoquer = { Telecommande.revoquer(it) },
                onAppairer = { montrerTelephones = false; Telecommande.commencerAppairage(); montrerAppairage = true },
                onDismiss = { montrerTelephones = false },
            )
        }
        if (montrerAideTelecommande) {
            AideTelecommandeDialog(
                resume = resumeTel,
                // Fire TV : la navigation est portée par le service d'ouverture automatique
                commandes = commandesAdb(
                    packageName,
                    Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                    navigation = "$packageName/.system.RedirectionAccueil",
                ),
                onReglagesClavier = { ouvrirPage(Settings.ACTION_INPUT_METHOD_SETTINGS) },
                onChoisirClavier = {
                    runCatching { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
                },
                onAccessibilite = { montrerAideTelecommande = false; montrerAide = true },
                onDismiss = { montrerAideTelecommande = false },
                note = "Fire TV : la navigation passe par le service « Ouverture automatique », qui lit maintenant " +
                    "aussi le contenu des fenêtres. Après la mise à jour, redémarre le Fire TV (ou refais " +
                    "« Activer en un clic »).",
            )
        }
        // Demande d'appairage : par-dessus tout le reste, même si l'utilisateur est revenu à l'accueil
        demandeAppairage?.let { d ->
            ConfirmationAppairageDialog(
                nom = d.nom,
                onAutoriser = { Telecommande.repondreConfirmation(true) },
                onRefuser = { Telecommande.repondreConfirmation(false) },
            )
        }
    }

    /** État du clavier et de la navigation, relu à chaque affichage. */
    private fun resumeTelecommande(telephones: Int, connectes: Int) = ResumeTelecommande(
        telephones = telephones,
        connectes = connectes,
        clavierActive = ClavierTelecommande.estActive(this),
        clavierChoisi = ClavierTelecommande.estSelectionne(this),
        navigationActive = HoteNavigation.estActive(this),
    )

    /**
     * Mode Ambiance : ouvre l'app (comme sa tuile, par AppRepository.launch) avec le néon,
     * tant qu'elle reste au premier plan.
     */
    private fun ouvrirEnAmbiance(paquet: String) {
        if (!ModeAmbiance.ouvrir(this, paquet) { vm.repo.launch(it) }) {
            toast("Impossible d'ouvrir l'app")
            return
        }
        if (!FireTv.redirectionActive(this)) toast("Néon : active d'abord « Ouverture automatique » (Réglages)")
    }

    /** OK sur la pastille VPN ou sur l'état du VPN (Réglages → Envoyer sur la TV) : l'appli VPN connue. */
    private fun ouvrirAppliVpn() {
        if (!EnvoiTv.ouvrirAppliVpn(this)) toast("Aucune appli VPN connue sur la TV (VYPN, Proton VPN, WireGuard…)")
    }

    /** Page « Accès aux notifications » (absente sur certains Fire TV : false). */
    private fun ouvrirPageNotifications(): Boolean = try {
        val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(packageManager) == null) false else { startActivity(i); true }
    } catch (e: Exception) {
        false
    }

    private fun ouvrirPage(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            toast("Page introuvable sur cet appareil : utilise les commandes adb")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Appui sur Maison alors qu'on est déjà sur l'accueil : retour au début
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
    }

    override fun onDestroy() {
        unregisterReceiver(surChangementApps)
        Telecommande.detacherAccueil(vm)
        super.onDestroy()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

/** Numéro de version lu depuis le système (évite d'activer BuildConfig). */
object BuildConfigVersion {
    fun nom(context: Context): String = try {
        @Suppress("DEPRECATION")
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        "${pi.versionName} (${pi.longVersionCodeCompat()})"
    } catch (e: Exception) { "?" }

    @Suppress("DEPRECATION")
    private fun android.content.pm.PackageInfo.longVersionCodeCompat(): Long =
        if (android.os.Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
}
