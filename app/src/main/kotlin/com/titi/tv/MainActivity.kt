package com.titi.tv

import com.titi.tv.ui.common.byRowId

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.titi.core.cloud.PairingState
import com.titi.core.data.ChannelEntity
import com.titi.core.data.PlaylistEntity
import com.titi.core.model.Redact
import com.titi.core.player.LivePlayer
import com.titi.core.player.ZapChannel
import com.titi.core.player.Zapper
import com.titi.tv.app.AppGraph
import com.titi.tv.app.StreamUrls
import com.titi.tv.ui.home.TvHome
import com.titi.tv.ui.pairing.PairingScreen
import com.titi.tv.ui.player.PlayerScreen
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Point d'entrée de TITI, ouvert depuis le lanceur Android TV.
 * - Des chaînes sont déjà en base : lecteur directement.
 * - Sinon : écran du code télé ; à l'arrivée d'une liste, import puis lecteur.
 */
class MainActivity : ComponentActivity() {
    companion object {
        /** Étiquette des messages de diagnostic (adb logcat -s TITI). Jamais d'adresse ni d'identifiant dedans. */
        private const val TAG = "TITI"
        /** Dates du dernier chargement des films et séries, par liste. */
        private const val VOD_PREFS = "titi-vod"
        /** Chaîne à regarder dès l'ouverture (« liste|nom »), envoyée par la fenêtre de rappel. */
        const val EXTRA_WATCH = "watch"
    }

    /** Proposition de mise à jour affichée par-dessus tout (une fois par lancement). */
    private var updatePrompt by mutableStateOf<com.titi.tv.ui.common.Choice?>(null)

    /** Demande de code PIN affichée par-dessus tout : titre, ce qu'on fait du code, et l'abandon. */
    private class PinPrompt(val title: String, val onPin: (String) -> Unit, val onCancel: () -> Unit = {})
    private var pinPrompt by mutableStateOf<PinPrompt?>(null)
    private val parental by lazy { com.titi.tv.app.ParentalControl(getSharedPreferences("titi-parental", MODE_PRIVATE)) }
    /** Les réglages protégés par PIN ont été ouverts dans cette session. */
    private var settingsUnlocked by mutableStateOf(false)
    /** Augmente après un PIN accepté : la chaîne bloquée est alors lancée. */
    private var unlockTick by mutableStateOf(0)

    /** Chaîne demandée par un rappel (« liste|nom »), traitée par l'écran du lecteur puis effacée. */
    private var pendingWatch by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_WATCH)?.let { pendingWatch = it }
    }

    /** Ce qu'affiche l'appli : rien encore (null), le lecteur, ou un message d'erreur. */
    private var screen by mutableStateOf<Screen?>(null)
    private var player: LivePlayer? = null
    /** Augmente quand le lecteur doit être recréé (réglages de lecture changés) : l'écran se recompose avec le nouveau. */
    private var playerGen by mutableStateOf(0)
    /** Réglages de lecture (Réglages › Lecture), gardés dans les préférences « titi-player ». */
    private var playerSettings by mutableStateOf(com.titi.core.player.PlayerSettings())
    /** Minuterie de sommeil : heure d'arrêt prévue (ms), ou null. */
    private var sleepAt by mutableStateOf<Long?>(null)
    private var sleepJob: kotlinx.coroutines.Job? = null

    private sealed interface Screen {
        data object Pairing : Screen
        data class Player(val channels: List<ChannelEntity>, val playlists: Map<String, PlaylistEntity>) : Screen
        data class Error(val lines: List<String>) : Screen
        /** Premier import en cours : nom de la liste et chaînes déjà chargées. */
        data class Loading(val listName: String, val channels: Int) : Screen
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'écran reste allumé tant que TITI est au premier plan : sans cela, l'économiseur d'écran de la box passe
        // devant pendant un chargement ou une pause (aucune vidéo ne joue alors).
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val graph = (application as TitiApp).graph
        intent?.getStringExtra(EXTRA_WATCH)?.let { pendingWatch = it }
        // Couleur d'accent choisie dans les réglages (bleu par défaut).
        TitiColors.load(getSharedPreferences("titi-look", MODE_PRIVATE))
        playerSettings = com.titi.core.player.PlayerSettings.decode(getSharedPreferences("titi-player", MODE_PRIVATE).getString("settings", null))
        // Écran d'ouverture choisi dans Réglages › Général.
        if (startScreen() == com.titi.tv.ui.settings.StartScreen.FULLSCREEN) mode = Mode.FULLSCREEN
        val pairing = graph.pairingFlow()

        lifecycleScope.launch {
            val existing = withContext(Dispatchers.IO) { playerScreen(graph) }
            if (existing != null) {
                screen = existing
                launch(Dispatchers.IO) { backgroundLoads(graph, refresh = true) }
                return@launch
            }
            // Pas encore de chaînes : on affiche le code tout de suite, puis on attend l'arrivée d'une liste.
            screen = Screen.Pairing
            launch(Dispatchers.IO) { pairing.run() }
            pairing.state.collect { state ->
                if (state is PairingState.ListsReady) {
                    screen = loadLists(graph)
                    launch(Dispatchers.IO) { backgroundLoads(graph, refresh = false) }
                }
            }
        }

        setContent {
            // Taille du texte choisie dans Réglages › Apparence : appliquée à toute l'interface.
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, base.fontScale * TitiColors.textScale),
            ) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            when (val s = screen) {
                null -> Unit
                Screen.Pairing -> {
                    val state by pairing.state.collectAsState()
                    PairingScreen(state, graph.siteUrl, onRetry = pairing::retry)
                }
                is Screen.Player -> PlayerHost(s, graph)
                is Screen.Error -> Message(s.lines, onRetry = { lifecycleScope.launch { screen = loadLists(graph) } })
                is Screen.Loading -> Loading(s.listName, s.channels)
            }
            // Horloge (Réglages › Apparence) en plein écran et sur l'écran principal.
            if (TitiColors.clockPosition != "Non" && screen is Screen.Player && (mode == Mode.FULLSCREEN || mode == Mode.HOME) && !inPip) com.titi.tv.ui.common.Clock()
            updatePrompt?.let { u ->
                BackHandler { updatePrompt = null }
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { com.titi.tv.ui.common.ChoicePanel(u, Modifier.align(androidx.compose.ui.Alignment.CenterEnd)) }
            }
            // Code PIN demandé (chaîne bloquée, réglages protégés) : par-dessus tout ; Retour l'abandonne.
            pinPrompt?.let { prompt ->
                BackHandler { pinPrompt = null; prompt.onCancel() }
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xAA000000))) {
                    com.titi.tv.ui.common.TextInputPanel(
                        prompt.title, "", { pin -> prompt.onPin(pin) },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.CenterEnd), password = true, numeric = true,
                        hint = "Contrôle parental",
                    )
                }
            }
            }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        player?.stop() // pas de son ni de données consommées quand TITI n'est plus à l'écran
    }

    /** Augmente à chaque retour dans TITI : la chaîne en cours repart (le lecteur a été arrêté par onStop). */
    private var resumeTick by mutableStateOf(0)
    private var stoppedOnce = false

    override fun onStart() {
        super.onStart()
        if (stoppedOnce) resumeTick++
        stoppedOnce = true
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
    }

    /** Écrans du lecteur : plein écran, écran principal (aperçu + guide), recherche, réglages. */
    private enum class Mode { FULLSCREEN, HOME, SEARCH, SETTINGS, VOD, VOD_PLAYER, RECORDINGS, MULTIVIEW }

    /** Vrai pendant l'image dans l'image : seule la vidéo est affichée. */
    private var inPip by mutableStateOf(false)

    /** Passe en image dans l'image si la box le permet (Android 8 et plus). */
    private fun enterPip() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching { enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build()) }
                .onFailure { toast("Image dans l'image indisponible sur cette box") }
        } else {
            toast("Image dans l'image indisponible sur cette box")
        }
    }

    /** Bouton Accueil pendant le plein écran : image dans l'image si l'option est active (Réglages › Général). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (mode == Mode.FULLSCREEN && getSharedPreferences("titi-look", MODE_PRIVATE).getBoolean("pipOnHome", false) && player?.exo?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    /** Film ou épisode en cours de lecture (mode VOD_PLAYER). */
    private var playing by mutableStateOf<com.titi.tv.ui.vod.VodPlayable?>(null)
    /** Épisodes qui suivent celui en cours (lecture enchaînée). */
    private var episodeQueue: List<com.titi.tv.ui.vod.VodPlayable> = emptyList()
    /** Programmes TV de « Ma liste », tels qu'affichés (pour retrouver celui choisi). */
    private var savedPrograms: List<com.titi.core.data.MyListEntity> = emptyList()

    /** Vrai après un film : en revenant à la TV, la chaîne en cours doit être relancée. */
    private var relaunchLive = false

    /** TITI s'ouvre sur l'écran principal (guide + aperçu), comme les lecteurs IPTV habituels. */
    private var mode by mutableStateOf(Mode.HOME)

    @Composable
    private fun PlayerHost(s: Screen.Player, graph: AppGraph) {
        val urls = remember(s) { StreamUrls(graph.secretBox) }
        @Suppress("UNUSED_VARIABLE") val gen = playerGen // relu pour recréer le lecteur quand les réglages changent
        val lp = player ?: LivePlayer(this, graph.http, lifecycleScope, playerSettings).also { player = it; watchFrameRate(it) }
        val prefs = remember { getSharedPreferences("titi-lists", MODE_PRIVATE) }
        // Au démarrage : la dernière chaîne regardée (retrouvée par liste + nom, ce qui survit aux mises à jour).
        val startId = remember(s) {
            val last = prefs.getString("last_channel", null)
            s.channels.firstOrNull { "${it.playlistId}|${it.name}" == last }?.rowId?.toString()
        }
        val zapper = remember(s) { Zapper(s.channels.map { ZapChannel(it.rowId.toString(), it.number ?: (it.position + 1)) }, startId = startId, scope = lifecycleScope) }
        val currentId by zapper.current.collectAsState()
        // Replay demandé : (chaîne, instant de départ). Il ne vaut que pour cette chaîne : zapper revient au direct.
        var replayRequest by remember { mutableStateOf<Pair<String, Long>?>(null) }
        // La chaîne en cours joue dans tous les modes TV (plein écran comme aperçu de l'écran principal),
        // en direct ou en replay selon la demande.
        LaunchedEffect(currentId, replayRequest, lp, unlockTick, resumeTick) {
            val c = s.channels.byRowId(currentId) ?: return@LaunchedEffect
            // Chaîne bloquée (contrôle parental) : rien ne joue tant que le PIN n'est pas donné.
            if (parental.needsPin(c)) {
                lp.stop()
                pinPrompt = PinPrompt("Chaîne bloquée : code PIN", onPin = { pin ->
                    val error = parental.tryPin(pin)
                    if (error == null) { pinPrompt = null; unlockTick++ } else toast(error)
                })
                return@LaunchedEffect
            }
            // Un replay demandé pour une autre chaîne est oublié ; l'effet repart alors une seule fois, en direct.
            val request = replayRequest?.takeIf { it.first == currentId }
            if (replayRequest != null && request == null) { replayRequest = null; return@LaunchedEffect }
            val playlist = s.playlists.getValue(c.playlistId)
            val live = try {
                urls.playable(c, playlist, graph.http)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // chaîne changée entre-temps : surtout ne rien lire
            } catch (e: Exception) {
                lp.stop(); toast("Le portail n'a pas donné de lien pour cette chaîne"); return@LaunchedEffect
            }
            if (mode != Mode.VOD_PLAYER) {
                val url = request?.let { (_, start) ->
                    val now = System.currentTimeMillis()
                    com.titi.core.player.CatchupUrls.build(
                        com.titi.core.player.CatchupRequest(c.catchupMode, live, c.catchupSource?.let { urls.urlOf(it, playlist) }, start, now, now),
                    )
                }
                lp.play(url ?: live)
            }
            prefs.edit().putString("last_channel", "${c.playlistId}|${c.name}").apply()
        }
        // Chaîne demandée par un rappel : on y va en plein écran.
        LaunchedEffect(pendingWatch) {
            val wanted = pendingWatch ?: return@LaunchedEffect
            s.channels.firstOrNull { "${it.playlistId}|${it.name}" == wanted }?.let { zapper.select(it.rowId.toString()); replayRequest = null; mode = Mode.FULLSCREEN }
            pendingWatch = null
        }
        val aspectPrefs = remember { getSharedPreferences("titi-aspect", MODE_PRIVATE) }
        var aspectVersion by remember { mutableStateOf(0) }
        var favoriteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        LaunchedEffect(s) { favoriteIds = withContext(Dispatchers.IO) { com.titi.core.data.Library(graph.db).favorites().map { it.rowId }.toSet() } }
        val currentChannel = s.channels.byRowId(currentId)
        // Télécommande (Réglages › Télécommande) : affectation des touches, ordre et boutons cachés du panneau.
        val remotePrefs = remember { getSharedPreferences("titi-remote", MODE_PRIVATE) }
        var remoteMap by remember { mutableStateOf(com.titi.core.player.RemoteMap.decode(remotePrefs.getString("keys", null))) }
        var panelOrder by remember { mutableStateOf(remotePrefs.getString("panelOrder", null)?.split(',')?.filter { it.isNotBlank() } ?: com.titi.tv.ui.player.PANEL_BUTTONS.map { it.first }) }
        var panelHidden by remember { mutableStateOf(remotePrefs.getStringSet("panelHidden", emptySet()).orEmpty()) }
        // Chaîne regardée juste avant la chaîne en cours (touche « dernière chaîne »).
        var previousId by remember { mutableStateOf<String?>(null) }
        var lastSeenId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(currentId) { if (lastSeenId != null && lastSeenId != currentId) previousId = lastSeenId; lastSeenId = currentId }
        // Catalogue des chaînes organisé par la personne ; rechargé après chaque action (catalogVersion).
        val sortPrefs = remember { getSharedPreferences("titi-sorts", MODE_PRIVATE) }
        var catalogVersion by remember { mutableStateOf(0) }
        var catalog by remember { mutableStateOf<com.titi.core.data.ChannelCatalog?>(null) }
        LaunchedEffect(s, catalogVersion) { catalog = withContext(Dispatchers.IO) { com.titi.tv.app.CatalogLoader.load(graph.db, s.channels, sortPrefs) } }
        val organizer = remember { com.titi.core.data.ChannelOrganizer(graph.db) }
        // Listes désactivées (pour pouvoir les réactiver depuis les réglages).
        var disabledPlaylists by remember { mutableStateOf<List<com.titi.core.data.PlaylistEntity>>(emptyList()) }
        LaunchedEffect(s) { disabledPlaylists = withContext(Dispatchers.IO) { graph.db.playlists().all().filter { !it.enabled } } }
        // Mise à jour automatique des listes toutes les N heures (Réglages › Listes), en arrière-plan.
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(30 * 60_000L)
                val hours = getSharedPreferences("titi-lists", MODE_PRIVATE).getInt("interval", 0)
                val last = getSharedPreferences("titi-lists", MODE_PRIVATE).getLong("lastAuto", 0)
                if (hours > 0 && System.currentTimeMillis() - last >= hours * 3_600_000L) {
                    getSharedPreferences("titi-lists", MODE_PRIVATE).edit().putLong("lastAuto", System.currentTimeMillis()).apply()
                    Log.i(TAG, "listes : mise à jour automatique — ${refreshNow(graph)}")
                }
            }
        }
        val backups = remember { com.titi.tv.app.BackupManager(this, graph.db) }
        val updater = remember { com.titi.tv.app.AppUpdater(this, graph.siteUrl, graph.http) }
        // Une fois par lancement : si une version plus récente existe, TITI la propose.
        LaunchedEffect(Unit) {
            updater.newer(BuildConfig.VERSION_CODE)?.let { release ->
                updatePrompt = com.titi.tv.ui.common.Choice("Nouvelle version ${release.versionName}", listOf("Installer maintenant", "Plus tard"), null) { l ->
                    updatePrompt = null
                    if (l.startsWith("Installer")) lifecycleScope.launch { toast(updater.install(release)) }
                }
            }
        }
        val library = remember { com.titi.core.data.Library(graph.db) }
        // Chaque action d'organisation passe par la base puis recharge le catalogue.
        fun organizeAction(block: suspend () -> Unit) {
            lifecycleScope.launch { withContext(Dispatchers.IO) { block() }; catalogVersion++ }
        }
        val organize = com.titi.tv.ui.home.OrganizeActions(
            toggleFavorite = { c -> organizeAction { library.toggleFavorite(c) } },
            setHidden = { c, h -> organizeAction { organizer.setChannelHidden(c, h) } },
            rename = { c, name -> organizeAction { organizer.renameChannel(c, name) } },
            copyTo = { id, c -> organizeAction { library.copyToGroup(id, listOf(c)) } },
            createGroup = { name, first -> organizeAction { val id = library.createGroup(name.ifBlank { "Mon groupe" }); first?.let { library.copyToGroup(id, listOf(it)) } } },
            removeFrom = { id, c -> organizeAction { library.removeFromGroup(id, c) } },
            renameGroup = { g, name ->
                organizeAction {
                    if (g.kind == com.titi.core.data.CatalogKind.CUSTOM) name?.takeIf { it.isNotBlank() }?.let { library.renameGroup(g.name, it) }
                    else g.playlistId?.let { organizer.renameGroup(it, g.name, name) }
                }
            },
            setGroupHidden = { g, h -> organizeAction { g.playlistId?.let { organizer.setGroupHidden(it, g.name, h) } } },
            deleteGroup = { g -> organizeAction { library.deleteGroup(g.name) } },
            sortGroup = { g, sort -> sortPrefs.edit().apply { if (sort == null) remove(g.key) else putString(g.key, sort.name) }.apply(); catalogVersion++ },
            sortOf = { g -> com.titi.tv.app.CatalogLoader.sortOf(sortPrefs.getString(g.key, null)) },
            saveOrder = { g, list ->
                sortPrefs.edit().putString(g.key, com.titi.core.data.ChannelSort.MANUAL.name).apply()
                organizeAction { organizer.setManualOrder(list) }
            },
            resetPositions = { g -> organizeAction { g.playlistId?.let { organizer.resetPositions(it, g.name) } } },
            canBlock = { parental.hasPin },
            isBlocked = parental::isBlocked,
            isGroupBlocked = parental::isGroupBlocked,
            toggleBlock = { target ->
                // Bloquer est libre ; débloquer demande le code PIN.
                val blocked = when (target) { is ChannelEntity -> parental.isBlocked(target); is com.titi.core.data.CatalogGroup -> parental.isGroupBlocked(target); else -> false }
                fun apply() { when (target) { is ChannelEntity -> parental.toggle(target); is com.titi.core.data.CatalogGroup -> parental.toggle(target) }; catalogVersion++ }
                if (!blocked) { apply(); toast("Bloqué : le code PIN sera demandé") }
                else pinPrompt = PinPrompt("Débloquer : code PIN", onPin = { pin -> parental.tryPin(pin).let { err -> if (err == null) { pinPrompt = null; apply(); toast("Débloqué") } else toast(err) } })
            },
        )
        // Enregistrements en cours (« liste|nom »), relus après chaque action et toutes les 15 s.
        val planner = graph.planner
        var recordingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
        var plannerVersion by remember { mutableStateOf(0) }
        LaunchedEffect(plannerVersion) {
            while (true) {
                recordingKeys = withContext(Dispatchers.IO) {
                    planner.recordings().filter { it.state == com.titi.core.data.RecordingState.RECORDING }.map { "${it.playlistId}|${it.channelName}" }.toSet()
                }
                kotlinx.coroutines.delay(15_000)
            }
        }
        fun plannerAction(message: String, block: suspend () -> Unit) {
            lifecycleScope.launch { withContext(Dispatchers.IO) { block() }; toast(message); plannerVersion++ }
        }
        val guidePlanner = com.titi.tv.ui.home.GuidePlanner(
            recordNow = { c, cell -> plannerAction(if (cell != null) "Enregistrement jusqu'à la fin du programme" else "Enregistrement lancé pour 1 heure") { planner.recordNow(c, cell?.title ?: c.name, cell?.end, untilEnd = cell != null) } },
            schedule = { c, cell -> plannerAction("Enregistrement programmé") { planner.schedule(c, cell.title, cell.start, cell.end) } },
            remind = { c, cell -> plannerAction("Rappel ajouté") { planner.remind(c, cell.title, cell.start) } },
            watchLater = { c, cell ->
                plannerAction("Ajouté à Ma liste (Films et séries › Programmes)") {
                    com.titi.core.data.Vod(graph.db).toggleMyList("PROGRAM", c.playlistId, "${c.name}|${cell.start}", cell.title)
                }
            },
        )
        val actions = com.titi.tv.ui.player.PlayerActions(
            replayStart = replayRequest?.takeIf { it.first == currentId }?.second,
            watchedAt = { replayRequest?.takeIf { it.first == currentId }?.let { it.second + lp.exo.currentPosition } ?: System.currentTimeMillis() },
            canReplay = { c, start -> com.titi.core.player.Replay.canReplay(c.catchupMode, c.catchupDays, start, System.currentTimeMillis()) },
            replay = { c, start -> zapper.select(c.rowId.toString()); replayRequest = c.rowId.toString() to start; mode = Mode.FULLSCREEN },
            seekBy = { delta ->
                currentChannel?.let { c ->
                    val now = System.currentTimeMillis()
                    val watched = replayRequest?.takeIf { it.first == currentId }?.let { it.second + lp.exo.currentPosition } ?: now
                    replayRequest = com.titi.core.player.Replay.seek(watched, delta, now, c.catchupDays)?.let { currentId!! to it }
                }
            },
            goLive = { replayRequest = null },
            settings = playerSettings,
            aspectOf = { c ->
                aspectVersion.let { } // relu : un format changé redessine la vidéo
                val name = aspectPrefs.getString("${c.playlistId}|${c.name}", null) ?: aspectPrefs.getString("*", null)
                com.titi.core.player.AspectMode.entries.firstOrNull { it.name == name } ?: com.titi.core.player.AspectMode.NORMAL
            },
            setAspect = { c, m ->
                aspectPrefs.edit().apply {
                    // « Toutes les chaînes » efface les choix par chaîne.
                    if (c == null) { clear(); putString("*", m.name) } else putString("${c.playlistId}|${c.name}", m.name)
                }.apply()
                aspectVersion++
            },
            sleepIn = { minutes -> startSleepTimer(minutes, lp) },
            sleepLeft = { sleepAt?.let { ((it - System.currentTimeMillis()) / 60_000 + 1).toInt() } },
            openExternal = { openExternal(lp.url) },
            openMultiview = {
                if (currentChannel != null && parental.needsPin(currentChannel)) toast("Chaîne bloquée : code PIN demandé")
                else { lp.stop(); relaunchLive = true; mode = Mode.MULTIVIEW }
            },
            remote = remoteMap,
            lastChannel = { previousId?.let { zapper.select(it) } },
            openSearch = { mode = Mode.SEARCH },
            panelOrder = panelOrder,
            panelHidden = panelHidden,
            pictureInPicture = { enterPip() },
            isFavorite = { it.rowId in favoriteIds },
            toggleFavorite = { c ->
                lifecycleScope.launch {
                    val on = withContext(Dispatchers.IO) { com.titi.core.data.Library(graph.db).toggleFavorite(c) }
                    favoriteIds = if (on) favoriteIds + c.rowId else favoriteIds - c.rowId
                    catalogVersion++
                    toast(if (on) "Ajoutée aux favoris" else "Retirée des favoris")
                }
            },
            recordNow = { c, end, title -> plannerAction(if (end != null) "Enregistrement jusqu'à la fin du programme" else "Enregistrement lancé pour 1 heure") { planner.recordNow(c, title, end, untilEnd = end != null) } },
            isRecording = { "${it.playlistId}|${it.name}" in recordingKeys },
            stopRecording = { c ->
                plannerAction("Enregistrement arrêté") {
                    planner.recordings().filter { it.state == com.titi.core.data.RecordingState.RECORDING && it.playlistId == c.playlistId && it.channelName == c.name }.forEach(planner::stop)
                }
            },
        )
        var nowOnAir by remember { mutableStateOf<com.titi.feature.epg.EpgCell?>(null) }
        val programNow: suspend (ChannelEntity) -> com.titi.feature.epg.EpgCell? = { channel ->
            withContext(Dispatchers.IO) {
                val epgId = graph.db.epg().overrideFor(channel.playlistId, channel.name) ?: channel.tvgId
                val now = System.currentTimeMillis()
                epgId?.let { graph.db.epg().programs(channel.playlistId, it, now, now + 1).firstOrNull() }
                    ?.let { com.titi.feature.epg.EpgCell(it.start, it.stop, it.title, it.description.orEmpty()) }
            }
        }
        LaunchedEffect(currentId) { nowOnAir = s.channels.byRowId(currentId)?.let { programNow(it) } }

        // Suivi du visionnage : à chaque changement de chaîne, le temps passé sur la précédente est noté
        // (chaînes récentes, historique, tri par temps de visionnage).
        // Réglages des récents et de l'historique (Réglages › Chaînes), relus à chaque chaîne quittée.
        val tracker = remember {
            com.titi.core.data.WatchTracker(graph.db) {
                val p = getSharedPreferences("titi-sorts", MODE_PRIVATE)
                com.titi.core.data.WatchSettings(
                    recentDelayMs = p.getInt("watch.recentDelay", 10) * 1_000L, recentCount = p.getInt("watch.recentCount", 10),
                    historyDelayMs = p.getInt("watch.historyDelay", 30) * 1_000L, historyDays = p.getInt("watch.historyDays", 7),
                )
            }
        }
        var recents by remember { mutableStateOf<List<ChannelEntity>>(emptyList()) }
        // Chaînes par (liste, nom), construit une fois par liste chargée et non à chaque zapping.
        val byKey = remember(s.channels) { s.channels.associateBy { it.playlistId to it.name } }
        val watching = remember { mutableStateOf<Pair<ChannelEntity, Long>?>(null) }
        LaunchedEffect(currentId) {
            val now = System.currentTimeMillis()
            watching.value?.let { (previous, since) -> withContext(Dispatchers.IO) { tracker.onWatched(previous, now - since, now) } }
            watching.value = s.channels.byRowId(currentId)?.let { it to now }
            recents = withContext(Dispatchers.IO) {
                graph.db.history().recents().mapNotNull { byKey[it.playlistId to it.channelName] }
            }
        }
        val programsFor: (List<ChannelEntity>, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>) = { list, redraw ->
            com.titi.tv.app.ProgramsCache(graph.db, lifecycleScope, list, redraw)::programsOf
        }
        // Retour au niveau des écrans entiers, quel que soit le focus. Les panneaux (liste, guide, fiche…) ont leur propre
        // BackHandler, composé après celui-ci : ils passent donc avant. TITI ne se ferme jamais par Retour (touche Accueil).
        BackHandler(enabled = mode == Mode.HOME || mode == Mode.SEARCH || mode == Mode.SETTINGS || mode == Mode.VOD || mode == Mode.RECORDINGS) {
            mode = if (mode == Mode.HOME) Mode.FULLSCREEN else Mode.HOME
        }
        LaunchedEffect(mode) {
            // En revenant d'un film vers la TV, la chaîne en cours est relancée.
            if (relaunchLive && (mode == Mode.HOME || mode == Mode.FULLSCREEN)) {
                relaunchLive = false
                s.channels.byRowId(currentId)?.let { c ->
                    val p = s.playlists.getValue(c.playlistId)
                    try { lp.play(urls.playable(c, p, graph.http)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { toast("Le portail n'a pas donné de lien pour cette chaîne") }
                }
            }
        }
        if (inPip) {
            // Image dans l'image : la vidéo seule, sans panneau.
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx -> androidx.media3.ui.PlayerView(ctx).apply { useController = false } },
                update = { it.player = lp.exo },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (mode == Mode.MULTIVIEW) {
            val first = currentChannel
            if (first == null) mode = Mode.FULLSCREEN else {
                val decoders = remember { com.titi.core.player.PlayerFactory.hardwareDecoders() }
                // Chaînes proposées : les favoris, puis le groupe de la chaîne en cours.
                val candidates = remember(catalog, first) {
                    (catalog?.groups()?.firstOrNull { it.kind == com.titi.core.data.CatalogKind.FAVORITES }?.let { catalog?.channelsIn(it) }.orEmpty() +
                        s.channels.filter { it.playlistId == first.playlistId && it.groupName == first.groupName }).distinct()
                        .filterNot { parental.hasPin && parental.isBlocked(it) }.take(500)
                }
                com.titi.tv.ui.player.MultiviewScreen(
                    first = first,
                    candidates = candidates,
                    nameOf = { catalog?.nameOf(it) ?: it.name },
                    maxTiles = com.titi.core.player.Multiview.maxTiles(decoders, connections = null),
                    newPlayer = { com.titi.core.player.PlayerFactory.simplePlayer(this, graph.http) },
                    urlOf = { c -> urls.playable(c, s.playlists.getValue(c.playlistId), graph.http) },
                    onFullscreen = { c -> zapper.select(c.rowId.toString()); mode = Mode.FULLSCREEN },
                    onExit = { mode = Mode.FULLSCREEN },
                )
            }
        } else if (mode == Mode.FULLSCREEN) {
            val guide: (Int, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>) = { _, redraw -> programsFor(s.channels, redraw) }
            // La lecture est lancée par l'hôte (LaunchedEffect ci-dessus) : le lecteur n'a rien à démarrer lui-même.
            PlayerScreen(s.channels, zapper, lp, programsOf = guide, programNow = programNow, onExitFullscreen = { mode = Mode.HOME }, recents = recents, actions = actions) { }
        } else if (mode == Mode.SEARCH) {
            var history by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(Unit) { history = withContext(Dispatchers.IO) { com.titi.core.data.Search(graph.db).history() } }
            com.titi.tv.ui.search.SearchScreen(
                search = { text -> searchHits(graph, s, text) },
                history = history,
                onWatch = { channel -> zapper.select(channel.rowId.toString()); mode = Mode.FULLSCREEN },
                onBack = { mode = Mode.HOME },
            )
        } else if (mode == Mode.VOD) {
            com.titi.tv.ui.vod.VodScreen(
                categories = { kind -> withContext(Dispatchers.IO) { s.playlists.keys.flatMap { id -> graph.db.vod().categories(id, kind) }.distinct() } },
                page = { kind, category, offset -> withContext(Dispatchers.IO) { s.playlists.keys.flatMap { id -> graph.db.vod().page(id, kind, category, 400, offset) } } },
                details = { v -> vodDetails(graph, s, urls, v) },
                resumeAt = { pid, key -> withContext(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).resumeChoice(pid, key).second } },
                onPlay = { item, start, next ->
                    playing = item
                    episodeQueue = next
                    lp.playAt(urls.urlOf(item.urlTemplate, s.playlists.getValue(item.playlistId)), start)
                    mode = Mode.VOD_PLAYER
                },
                myList = { kind -> withContext(Dispatchers.IO) { graph.db.vod().myListItems(kind) } },
                inMyList = { v -> withContext(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).inMyList(v.kind, v.playlistId, v.itemId) } },
                toggleMyList = { v -> withContext(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).toggleMyList(v.kind, v.playlistId, v.itemId, v.name) } },
                programs = {
                    savedPrograms = withContext(Dispatchers.IO) { graph.db.vod().myList("PROGRAM") }
                    savedPrograms.map { p -> p.title to (p.itemKey.substringBefore('|') + "  ·  " + java.text.SimpleDateFormat("EEE d MMM, HH:mm", java.util.Locale.FRANCE).format(java.util.Date(p.itemKey.substringAfterLast('|').toLongOrNull() ?: 0))) }
                },
                onProgram = { i ->
                    // Programme mis de côté : revu depuis son début s'il est passé et revoyable, sinon la chaîne en direct.
                    savedPrograms.getOrNull(i)?.let { p ->
                        val c = s.channels.firstOrNull { it.playlistId == p.playlistId && it.name == p.itemKey.substringBefore('|') }
                        val start = p.itemKey.substringAfterLast('|').toLongOrNull() ?: 0
                        if (c != null) {
                            if (start < System.currentTimeMillis() && com.titi.core.player.Replay.canReplay(c.catchupMode, c.catchupDays, start, System.currentTimeMillis())) actions.replay(c, start)
                            else { zapper.select(c.rowId.toString()); mode = Mode.FULLSCREEN }
                        }
                    }
                },
                onBack = { mode = Mode.HOME },
            )
        } else if (mode == Mode.RECORDINGS) {
            com.titi.tv.ui.planner.RecordingsScreen(
                com.titi.tv.ui.planner.RecordingsActions(
                    load = { withContext(Dispatchers.IO) { planner.recordings() to planner.reminders() } },
                    play = { r ->
                        playing = null
                        lp.playAt(android.net.Uri.fromFile(java.io.File(r.file!!)).toString(), 0)
                        relaunchLive = true
                        mode = Mode.VOD_PLAYER
                    },
                    stop = { r -> withContext(Dispatchers.IO) { planner.stopOrCancel(r) }; plannerVersion++ },
                    delete = { r -> withContext(Dispatchers.IO) { planner.delete(r) }; plannerVersion++ },
                    deleteReminder = { r -> withContext(Dispatchers.IO) { planner.deleteReminder(r) } },
                    custom = { start, minutes, repeat ->
                        currentChannel?.let { c -> withContext(Dispatchers.IO) { planner.schedule(c, c.name, start, start + minutes * 60_000L, repeat, withMargins = false) } }
                    },
                    currentChannel = currentChannel?.let { catalog?.nameOf(it) ?: it.name },
                ),
                onBack = { mode = Mode.HOME },
            )
        } else if (mode == Mode.VOD_PLAYER) {
            com.titi.tv.ui.vod.VodPlayerScreen(lp.exo, onEnded = {
                // Épisode fini : le suivant démarre si l'option est active (Réglages › Lecture).
                val next = episodeQueue.firstOrNull()
                playing?.let { item -> lifecycleScope.launch(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).savePosition(item.playlistId, item.itemKey, lp.exo.duration, lp.exo.duration) } }
                if (next != null && playerSettings.autoNextEpisode) {
                    playing = next
                    episodeQueue = episodeQueue.drop(1)
                    lp.playAt(urls.urlOf(next.urlTemplate, s.playlists.getValue(next.playlistId)), 0)
                    toast(next.title)
                }
            }) { position, duration ->
                playing?.let { item -> lifecycleScope.launch(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).savePosition(item.playlistId, item.itemKey, position, duration) } }
                lp.stop()
                relaunchLive = true
                // Un enregistrement (pas de fiche VOD) ramène à la liste des enregistrements.
                mode = if (playing == null) Mode.RECORDINGS else Mode.VOD
            }
        } else if (mode == Mode.SETTINGS && parental.pinForSettings && parental.hasPin && !settingsUnlocked) {
            LaunchedEffect(Unit) {
                pinPrompt = PinPrompt("Réglages protégés : code PIN", onPin = { pin ->
                    parental.tryPin(pin).let { err -> if (err == null) { settingsUnlocked = true; pinPrompt = null } else toast(err) }
                }, onCancel = { mode = Mode.HOME })
            }
        } else if (mode == Mode.SETTINGS) {
            com.titi.tv.ui.settings.SettingsScreen(
                siteUrl = graph.siteUrl,
                version = BuildConfig.VERSION_NAME,
                listSummary = "${s.playlists.size} liste(s)  ·  ${s.channels.size} chaînes",
                channels = com.titi.tv.ui.settings.ChannelsSettings(
                    globalSort = com.titi.tv.app.CatalogLoader.sortOf(sortPrefs.getString("*", null)) ?: com.titi.core.data.ChannelSort.PLAYLIST,
                    onGlobalSort = { sortPrefs.edit().putString("*", it.name).apply(); catalogVersion++ },
                    hiddenGroups = catalog?.groups(includeHidden = true)?.filter { it.hidden }.orEmpty(),
                    onUnhide = { g -> organizeAction { g.playlistId?.let { organizer.setGroupHidden(it, g.name, false) } } },
                    onResetWatchTime = { organizeAction { organizer.resetWatchTime() } },
                    watch = { key, default -> sortPrefs.getInt("watch.$key", default) },
                    onWatch = { key, v -> sortPrefs.edit().putInt("watch.$key", v).apply() },
                ),
                remote = com.titi.tv.ui.settings.RemoteSettings(
                    map = remoteMap,
                    onMap = { remoteMap = it; remotePrefs.edit().putString("keys", it.encode()).apply() },
                    panelOrder = panelOrder,
                    panelHidden = panelHidden,
                    onPanel = { order, hidden ->
                        panelOrder = order; panelHidden = hidden
                        remotePrefs.edit().putString("panelOrder", order.joinToString(",")).putStringSet("panelHidden", hidden).apply()
                    },
                ),
                parental = com.titi.tv.ui.settings.ParentalSettings(
                    hasPin = parental.hasPin,
                    checkPin = { parental.tryPin(it) == null },
                    setPin = { parental.setPin(it); catalogVersion++ },
                    duration = parental.duration,
                    onDuration = { parental.duration = it },
                    pinForSettings = parental.pinForSettings,
                    onPinForSettings = { parental.pinForSettings = it },
                    blockedCount = parental.blockedCount,
                ),
                general = com.titi.tv.ui.settings.GeneralSettings(
                    backup = { withContext(Dispatchers.IO) { runCatching { "Sauvegarde enregistrée : " + backups.backup().name }.getOrElse { "Sauvegarde impossible : ${it.message}" } } },
                    backups = { backups.list() },
                    restore = { name ->
                        val result = withContext(Dispatchers.IO) { runCatching { backups.restore(name) } }
                        result.fold({ n ->
                            // Les réglages restaurés sont relus en redémarrant l'écran.
                            TitiColors.load(getSharedPreferences("titi-look", MODE_PRIVATE)); catalogVersion++
                            lifecycleScope.launch { kotlinx.coroutines.delay(1_500); recreate() }
                            "Sauvegarde restaurée ($n favoris) : TITI redémarre"
                        }, { "Restauration impossible : ${it.message}" })
                    },
                    checkUpdate = {
                        val release = updater.newer(BuildConfig.VERSION_CODE)
                        if (release == null) "TITI est à jour (version ${BuildConfig.VERSION_NAME})" else updater.install(release)
                    },
                ),
                lists = com.titi.tv.ui.settings.ListsSettings(
                    playlists = s.playlists.values.map { p ->
                        com.titi.tv.ui.settings.PlaylistRow(p.id, p.name, p.kind, p.enabled, s.channels.count { it.playlistId == p.id },
                            sortPrefs.getString("names.${p.id}.prefixes", "").orEmpty(), sortPrefs.getString("names.${p.id}.suffixes", "").orEmpty())
                    } + disabledPlaylists.map { p -> com.titi.tv.ui.settings.PlaylistRow(p.id, p.name, p.kind, false, 0, "", "") },
                    onEnabled = { id, on ->
                        lifecycleScope.launch {
                            withContext(Dispatchers.IO) { graph.db.playlists().setEnabled(id, on) }
                            toast(if (on) "Liste activée" else "Liste désactivée")
                            withContext(Dispatchers.IO) { playerScreen(graph) }?.let { screen = it }
                        }
                    },
                    onNames = { id, pre, suf -> sortPrefs.edit().putString("names.$id.prefixes", pre).putString("names.$id.suffixes", suf).apply(); catalogVersion++ },
                    intervalHours = getSharedPreferences("titi-lists", MODE_PRIVATE).getInt("interval", 0),
                    onInterval = { getSharedPreferences("titi-lists", MODE_PRIVATE).edit().putInt("interval", it).apply() },
                ),
                planner = planner.settings,
                onPlanner = { planner.settings = it },
                player = playerSettings,
                onPlayer = { p ->
                    playerSettings = p
                    getSharedPreferences("titi-player", MODE_PRIVATE).edit().putString("settings", p.encode()).apply()
                    // Le lecteur est recréé avec les nouveaux réglages ; la chaîne repart d'elle-même.
                    player?.release(); player = null; playerGen++
                },
                startScreen = startScreen(),
                newCode = { withContext(Dispatchers.IO) { graph.deviceStore.load()?.let { d -> runCatching { graph.sync.newCode(d).code }.getOrNull() } } },
                refresh = { refreshNow(graph) },
                onAccent = { name ->
                    TitiColors.accentName = name
                    getSharedPreferences("titi-look", MODE_PRIVATE).edit().putString("accent", name).apply()
                },
                onStartScreen = { getSharedPreferences("titi-look", MODE_PRIVATE).edit().putString("start", it.name).apply() },
                onBack = { mode = Mode.HOME },
            )
        } else {
            // L'écran principal attend le catalogue (quelques dixièmes de seconde au démarrage).
            catalog?.let { cat ->
            TvHome(
                playlistName = s.playlists.values.firstOrNull()?.name ?: "TITI",
                channels = s.channels,
                currentId = currentId,
                player = lp.exo,
                nowOnAir = nowOnAir,
                programsOf = programsFor,
                onWatch = { channel -> zapper.select(channel.rowId.toString()); mode = Mode.FULLSCREEN },
                onPickProgram = { channel, cell ->
                    com.titi.tv.ui.player.pickFromGuide(channel, cell, actions) { zapper.select(channel.rowId.toString()); mode = Mode.FULLSCREEN }
                },
                onBack = { mode = Mode.FULLSCREEN },
                onSearch = { mode = Mode.SEARCH },
                onSettings = { mode = Mode.SETTINGS },
                onVod = { mode = Mode.VOD },
                catalog = cat,
                organize = organize,
                planner = guidePlanner,
                onRecordings = { mode = Mode.RECORDINGS },
            )
            }
        }
    }

    /** Fiche d'un film ou d'une série, demandée au fournisseur (Xtream) ; vide si la liste n'est pas Xtream. */
    private suspend fun vodDetails(graph: AppGraph, s: Screen.Player, urls: StreamUrls, v: com.titi.core.data.VodEntity): com.titi.tv.ui.vod.VodDetails =
        withContext(Dispatchers.IO) {
            val playlist = s.playlists[v.playlistId] ?: return@withContext com.titi.tv.ui.vod.VodDetails(null, null, null, emptyList())
            val secret = org.json.JSONObject(String(graph.secretBox.open(playlist.sealedSecret)))
            val base = if (playlist.kind == "XTREAM") secret.optString("url").trimEnd('/') else com.titi.tv.app.ListsLoader.xtreamOf(secret.optString("url"))?.first
            if (base == null) return@withContext com.titi.tv.ui.vod.VodDetails(null, null, null, emptyList())
            val client = com.titi.core.parse.XtreamClient(base, urls.credentials(playlist), graph.http)
            runCatching {
                if (v.kind == "MOVIE") {
                    val d = client.movieDetails(v.itemId)
                    com.titi.tv.ui.vod.VodDetails(d.plot, d.cast, d.director, emptyList())
                } else {
                    val (d, episodes) = client.seriesDetails(v.itemId)
                    com.titi.tv.ui.vod.VodDetails(d.plot, d.cast, d.director, episodes.map { e ->
                        com.titi.tv.ui.vod.VodEpisode(e.id, e.season, e.number, e.title, client.episodeUrlTemplate(e.id, e.extension))
                    })
                }
            }.getOrElse { com.titi.tv.ui.vod.VodDetails("Fiche indisponible pour le moment.", null, null, emptyList()) }
        }

    /** Recherche dans les chaînes et le guide ; chaque programme trouvé est relié à sa chaîne (par son tvg-id). */
    private suspend fun searchHits(graph: AppGraph, s: Screen.Player, text: String): com.titi.tv.ui.search.SearchHits =
        withContext(Dispatchers.IO) {
            val r = com.titi.core.data.Search(graph.db).search(text, com.titi.core.data.SearchOptions(), System.currentTimeMillis(), limit = 60)
            Log.i(TAG, "recherche : ${r.channels.size} chaînes, ${r.programs.size} programmes")
            val byEpgId = s.channels.filter { it.tvgId != null }.associateBy { it.tvgId }
            com.titi.tv.ui.search.SearchHits(r.channels, r.programs.map { it to byEpgId[it.epgChannelId] })
        }

    /** « Mettre à jour mes listes maintenant » (réglages) : réimport immédiat, puis lecteur rouvert ; rend un bilan. */
    private suspend fun refreshNow(graph: AppGraph): String = withContext(Dispatchers.IO) {
        val device = graph.deviceStore.load() ?: return@withContext "Télé inconnue du site."
        runCatching { graph.listsLoader().loadAll(device) }.fold(
            onSuccess = { results ->
                forgetVodDates()
                playerScreen(graph)?.let { fresh -> withContext(Dispatchers.Main) { screen = fresh } }
                results.joinToString("  ·  ") { (name, r) -> if (r.error == null) "$name : ${r.channels} chaînes" else "$name : échec" }
            },
            onFailure = { "Échec de la mise à jour : ${Redact.urls(it.message ?: "erreur")}" },
        )
    }

    /**
     * Ce qui se charge en arrière-plan une fois le lecteur ouvert, dans cet ordre : listes changées sur le site,
     * guide des programmes, puis films et séries (le plus long). Chaque bilan est écrit au journal (sans adresse).
     */
    private suspend fun backgroundLoads(graph: AppGraph, refresh: Boolean) {
        if (refresh) refreshIfChanged(graph)
        runCatching { graph.epgLoader().loadAll() }.onSuccess { it.forEach { line -> Log.i(TAG, "guide — $line") } }
        // Date du dernier chargement des films par liste (oubliée quand les listes changent : voir forgetVodDates).
        val vodPrefs = getSharedPreferences(VOD_PREFS, MODE_PRIVATE)
        runCatching {
            graph.listsLoader().loadVod(
                lastLoaded = { id -> vodPrefs.getLong(id, 0) },
                markLoaded = { id, at -> vodPrefs.edit().putLong(id, at).apply() },
            )
        }.onSuccess { it.forEach { line -> Log.i(TAG, "VOD — $line") } }
    }

    /** Les listes ont changé : leurs films seront relus au prochain chargement en arrière-plan. */
    private fun forgetVodDates() = getSharedPreferences(VOD_PREFS, MODE_PRIVATE).edit().clear().apply()

    /**
     * Au démarrage, si les listes ont changé sur le site depuis le dernier chargement (numéro de version différent),
     * elles sont réimportées puis le lecteur est rouvert avec les nouvelles chaînes. Sans réseau, rien ne change.
     */
    private suspend fun refreshIfChanged(graph: AppGraph) {
        val prefs = getSharedPreferences("titi-lists", MODE_PRIVATE)
        val device = graph.deviceStore.load() ?: return
        val remote = runCatching { graph.sync.lists(device).version }.getOrNull() ?: return
        val known = prefs.getInt("version", -1)
        Log.i(TAG, "listes : version du site $remote, version chargée $known")
        if (remote == known) return
        runCatching { graph.listsLoader().loadAll(device) }
            .onSuccess { results ->
                results.forEach { (name, r) -> Log.i(TAG, "réimport « $name » : ${r.channels} chaînes${r.error?.let { e -> ", erreur : ${Redact.urls(e)}" } ?: ""}") }
                prefs.edit().putInt("version", remote).apply()
                forgetVodDates()
                playerScreen(graph)?.let { fresh -> withContext(Dispatchers.Main) { screen = fresh } }
            }
            .onFailure { Log.w(TAG, "réimport impossible : ${Redact.urls(it.message ?: it.javaClass.simpleName)}") }
    }

    /** Lecteur sur les chaînes déjà en base, ou null s'il n'y en a pas. */
    private suspend fun playerScreen(graph: AppGraph): Screen.Player? {
        val playlists = graph.db.playlists().all().filter { it.enabled }
        val channels = playlists.flatMap { graph.db.channels().visible(it.id) }
        return if (channels.isEmpty()) null else Screen.Player(channels, playlists.associateBy { it.id })
    }

    /** Importe les listes reçues du site, puis ouvre le lecteur (ou dit ce qui a échoué). */
    private suspend fun loadLists(graph: AppGraph): Screen = withContext(Dispatchers.IO) {
        val device = graph.deviceStore.load() ?: return@withContext Screen.Error(listOf("Télé inconnue du site"))
        val started = System.currentTimeMillis()
        val results = runCatching {
            graph.listsLoader().loadAll(device) { name, count -> screen = Screen.Loading(name, count) }
        }.onSuccess { list ->
            list.forEach { (name, r) -> Log.i(TAG, "premier chargement « $name » : ${r.channels} chaînes en ${(System.currentTimeMillis() - started) / 1000} s${r.error?.let { e -> ", erreur : ${Redact.urls(e)}" } ?: ""}") }
        }.getOrElse { e ->
            return@withContext Screen.Error(listOf("Échec du chargement : ${Redact.urls(e.message ?: "erreur")}"))
        }
        runCatching { graph.sync.lists(device).version }.getOrNull()?.let { v ->
            getSharedPreferences("titi-lists", MODE_PRIVATE).edit().putInt("version", v).apply()
        }
        playerScreen(graph) ?: Screen.Error(results.map { (name, r) -> "$name : ${Redact.urls(r.error ?: "aucune chaîne")}" })
    }

    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()

    /** Minuterie de sommeil : arrête la lecture dans `minutes` minutes (0 = annule). */
    private fun startSleepTimer(minutes: Int, lp: LivePlayer) {
        sleepJob?.cancel()
        if (minutes <= 0) { sleepAt = null; toast("Minuterie arrêtée"); return }
        sleepAt = System.currentTimeMillis() + minutes * 60_000L
        toast("La lecture s'arrêtera dans $minutes min")
        sleepJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(minutes * 60_000L)
            // Le lecteur a pu être recréé depuis (réglages) : on arrête celui qui joue maintenant.
            player?.stop()
            sleepAt = null
            toast("Minuterie : lecture arrêtée")
        }
    }

    /** Passe le flux en cours à un autre lecteur installé ; sans lecteur, un message le dit. */
    private fun openExternal(url: String?) {
        if (url == null) return
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(url), "video/*")
        try {
            startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            toast("Aucun lecteur externe installé pour ce flux")
        }
    }

    /**
     * Fréquence d'images automatique : quand la vidéo change, l'écran passe dans le mode dont la fréquence colle à la
     * sienne (et la résolution si demandé). Direct ou films selon les réglages ; rien si l'écran ne le permet pas.
     */
    private fun watchFrameRate(lp: LivePlayer) {
        lp.exo.addListener(object : androidx.media3.common.Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val s = lp.settings
                val wanted = if (mode == Mode.VOD_PLAYER) s.afrVod else s.afrLive
                if (!wanted) return
                val format = tracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO && it.isSelected }
                    ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let(g::getTrackFormat) } ?: return
                val display = window.decorView.display ?: return
                val modes = display.supportedModes.map { com.titi.core.player.ScreenMode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
                val current = display.mode.let { com.titi.core.player.ScreenMode(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
                val best = com.titi.core.player.DisplayModes.best(modes, current, format.frameRate, format.height, s.switchResolution, s.afr5060Only) ?: return
                window.attributes = window.attributes.apply { preferredDisplayModeId = best.id }
            }
        })
    }

    /** Écran d'ouverture choisi dans les réglages (écran principal par défaut). */
    private fun startScreen(): com.titi.tv.ui.settings.StartScreen =
        runCatching { com.titi.tv.ui.settings.StartScreen.valueOf(getSharedPreferences("titi-look", MODE_PRIVATE).getString("start", "HOME")!!) }
            .getOrDefault(com.titi.tv.ui.settings.StartScreen.HOME)
}

/** Premier import d'une liste : il peut prendre une minute pour des dizaines de milliers de chaînes. */
@Composable
private fun Loading(listName: String, channels: Int) = Column(
    Modifier.fillMaxSize().background(TitiColors.Background).padding(72.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text("Chargement de « $listName »", color = TitiColors.Text, fontSize = 30.sp)
    Text("$channels chaînes chargées…", color = TitiColors.TextSoft, fontSize = 20.sp)
    Text("Le premier chargement d'une grande liste peut prendre une minute.", color = TitiColors.TextMuted, fontSize = 16.sp)
}

/** Échec de chargement : ce qui s'est passé, et un bouton pour réessayer (la liste peut être corrigée sur le site). */
@Composable
private fun Message(lines: List<String>, onRetry: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(TitiColors.Background).padding(72.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Impossible d'afficher les chaînes", color = TitiColors.Text, fontSize = 30.sp)
        lines.forEach { Text(it, color = TitiColors.TextSoft, fontSize = 18.sp) }
        Text("Vous pouvez corriger la liste sur titi.ipitivi.com, puis réessayer.", color = TitiColors.TextMuted, fontSize = 16.sp)
        Button(onClick = onRetry, modifier = Modifier.focusRequester(focus)) { Text("Réessayer") }
    }

}
