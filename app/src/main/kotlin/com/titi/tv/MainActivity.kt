package com.titi.tv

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
    private companion object {
        /** Étiquette des messages de diagnostic (adb logcat -s TITI). Jamais d'adresse ni d'identifiant dedans. */
        const val TAG = "TITI"
    }

    /** Ce qu'affiche l'appli : rien encore (null), le lecteur, ou un message d'erreur. */
    private var screen by mutableStateOf<Screen?>(null)
    private var player: LivePlayer? = null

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
        // Couleur d'accent choisie dans les réglages (bleu par défaut).
        TitiColors.accentName = getSharedPreferences("titi-look", MODE_PRIVATE).getString("accent", "Bleu") ?: "Bleu"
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
        }
    }

    override fun onStop() {
        super.onStop()
        player?.stop() // pas de son ni de données consommées quand TITI n'est plus à l'écran
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
    }

    /** Écrans du lecteur : plein écran, écran principal (aperçu + guide), recherche, réglages. */
    private enum class Mode { FULLSCREEN, HOME, SEARCH, SETTINGS, VOD, VOD_PLAYER }

    /** Film ou épisode en cours de lecture (mode VOD_PLAYER). */
    private var playing by mutableStateOf<com.titi.tv.ui.vod.VodPlayable?>(null)

    /** Vrai après un film : en revenant à la TV, la chaîne en cours doit être relancée. */
    private var relaunchLive = false

    /** TITI s'ouvre sur l'écran principal (guide + aperçu), comme les lecteurs IPTV habituels. */
    private var mode by mutableStateOf(Mode.HOME)

    @Composable
    private fun PlayerHost(s: Screen.Player, graph: AppGraph) {
        val urls = remember(s) { StreamUrls(graph.secretBox) }
        val lp = player ?: LivePlayer(this, graph.http, lifecycleScope).also { player = it }
        val prefs = remember { getSharedPreferences("titi-lists", MODE_PRIVATE) }
        // Au démarrage : la dernière chaîne regardée (retrouvée par liste + nom, ce qui survit aux mises à jour).
        val startId = remember(s) {
            val last = prefs.getString("last_channel", null)
            s.channels.firstOrNull { "${it.playlistId}|${it.name}" == last }?.rowId?.toString()
        }
        val zapper = remember(s) { Zapper(s.channels.map { ZapChannel(it.rowId.toString(), it.number ?: (it.position + 1)) }, startId = startId, scope = lifecycleScope) }
        val currentId by zapper.current.collectAsState()
        // La chaîne en cours joue dans tous les modes TV (plein écran comme aperçu de l'écran principal).
        LaunchedEffect(currentId) {
            val c = s.channels.firstOrNull { it.rowId.toString() == currentId } ?: return@LaunchedEffect
            if (mode != Mode.VOD_PLAYER) lp.play(urls.urlOf(c, s.playlists.getValue(c.playlistId)))
            prefs.edit().putString("last_channel", "${c.playlistId}|${c.name}").apply()
        }
        var nowOnAir by remember { mutableStateOf<com.titi.feature.epg.EpgCell?>(null) }
        val programNow: suspend (ChannelEntity) -> com.titi.feature.epg.EpgCell? = { channel ->
            withContext(Dispatchers.IO) {
                val epgId = graph.db.epg().overrideFor(channel.playlistId, channel.name) ?: channel.tvgId
                val now = System.currentTimeMillis()
                epgId?.let { graph.db.epg().programs(channel.playlistId, it, now, now + 1).firstOrNull() }
                    ?.let { com.titi.feature.epg.EpgCell(it.start, it.stop, it.title, it.description.orEmpty()) }
            }
        }
        LaunchedEffect(currentId) { nowOnAir = s.channels.firstOrNull { it.rowId.toString() == currentId }?.let { programNow(it) } }

        // Suivi du visionnage : à chaque changement de chaîne, le temps passé sur la précédente est noté
        // (chaînes récentes, historique, tri par temps de visionnage).
        val tracker = remember { com.titi.core.data.WatchTracker(graph.db) { com.titi.core.data.WatchSettings() } }
        var recents by remember { mutableStateOf<List<ChannelEntity>>(emptyList()) }
        val watching = remember { mutableStateOf<Pair<ChannelEntity, Long>?>(null) }
        LaunchedEffect(currentId) {
            val now = System.currentTimeMillis()
            watching.value?.let { (previous, since) -> withContext(Dispatchers.IO) { tracker.onWatched(previous, now - since, now) } }
            watching.value = s.channels.firstOrNull { it.rowId.toString() == currentId }?.let { it to now }
            recents = withContext(Dispatchers.IO) {
                val byKey = s.channels.associateBy { it.playlistId to it.name }
                graph.db.history().recents().mapNotNull { byKey[it.playlistId to it.channelName] }
            }
        }
        val programsFor: (List<ChannelEntity>, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>) = { list, redraw ->
            com.titi.tv.app.ProgramsCache(graph.db, lifecycleScope, list, redraw)::programsOf
        }
        // Retour au niveau des écrans entiers, quel que soit le focus. Les panneaux (liste, guide, fiche…) ont leur propre
        // BackHandler, composé après celui-ci : ils passent donc avant. TITI ne se ferme jamais par Retour (touche Accueil).
        BackHandler(enabled = mode == Mode.HOME || mode == Mode.SEARCH || mode == Mode.SETTINGS || mode == Mode.VOD) {
            mode = if (mode == Mode.HOME) Mode.FULLSCREEN else Mode.HOME
        }
        LaunchedEffect(mode) {
            // En revenant d'un film vers la TV, la chaîne en cours est relancée.
            if (relaunchLive && (mode == Mode.HOME || mode == Mode.FULLSCREEN)) {
                relaunchLive = false
                s.channels.firstOrNull { it.rowId.toString() == currentId }?.let { c -> lp.play(urls.urlOf(c, s.playlists.getValue(c.playlistId))) }
            }
        }
        if (mode == Mode.FULLSCREEN) {
            val guide: (Int, () -> Unit) -> ((Int) -> List<com.titi.feature.epg.EpgCell>) = { _, redraw -> programsFor(s.channels, redraw) }
            // La lecture est lancée par l'hôte (LaunchedEffect ci-dessus) : le lecteur n'a rien à démarrer lui-même.
            PlayerScreen(s.channels, zapper, lp, programsOf = guide, programNow = programNow, onExitFullscreen = { mode = Mode.HOME }, recents = recents) { }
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
                onPlay = { item, start ->
                    playing = item
                    lp.playAt(urls.urlOf(item.urlTemplate, s.playlists.getValue(item.playlistId)), start)
                    mode = Mode.VOD_PLAYER
                },
                onBack = { mode = Mode.HOME },
            )
        } else if (mode == Mode.VOD_PLAYER) {
            com.titi.tv.ui.vod.VodPlayerScreen(lp.exo) { position, duration ->
                playing?.let { item -> lifecycleScope.launch(Dispatchers.IO) { com.titi.core.data.Vod(graph.db).savePosition(item.playlistId, item.itemKey, position, duration) } }
                lp.stop()
                relaunchLive = true
                mode = Mode.VOD
            }
        } else if (mode == Mode.SETTINGS) {
            com.titi.tv.ui.settings.SettingsScreen(
                siteUrl = graph.siteUrl,
                version = BuildConfig.VERSION_NAME,
                listSummary = "${s.playlists.size} liste(s)  ·  ${s.channels.size} chaînes",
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
            TvHome(
                playlistName = s.playlists.values.firstOrNull()?.name ?: "TITI",
                channels = s.channels,
                currentId = currentId,
                player = lp.exo,
                nowOnAir = nowOnAir,
                programsOf = programsFor,
                onWatch = { channel -> zapper.select(channel.rowId.toString()); mode = Mode.FULLSCREEN },
                onBack = { mode = Mode.FULLSCREEN },
                onSearch = { mode = Mode.SEARCH },
                onSettings = { mode = Mode.SETTINGS },
                onVod = { mode = Mode.VOD },
            )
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
        runCatching { graph.listsLoader().loadVod() }.onSuccess { it.forEach { line -> Log.i(TAG, "VOD — $line") } }
    }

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
