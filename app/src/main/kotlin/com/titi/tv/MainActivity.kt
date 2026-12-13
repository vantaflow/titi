package com.titi.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.tv.material3.Text
import com.titi.core.cloud.PairingState
import com.titi.core.model.Redact
import com.titi.tv.ui.pairing.PairingScreen
import com.titi.tv.ui.theme.TitiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Point d'entrée de TITI, ouvert depuis le lanceur Android TV.
 * Sans liste : écran du code télé. Liste reçue : import puis bilan (le lecteur arrive avec la story S-10).
 */
class MainActivity : ComponentActivity() {
    private var loaded by mutableStateOf<List<String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as TitiApp).graph
        val pairing = graph.pairingFlow()
        lifecycleScope.launch(Dispatchers.IO) { pairing.run() }
        lifecycleScope.launch {
            pairing.state.collect { state ->
                if (state is PairingState.ListsReady) loaded = loadLists(graph)
            }
        }
        setContent {
            val state by pairing.state.collectAsState()
            val summary = loaded
            if (summary == null) PairingScreen(state, graph.siteUrl, onRetry = pairing::retry) else Summary(summary)
        }
    }

    /** Importe les listes reçues et rend une ligne de bilan par liste. */
    private suspend fun loadLists(graph: com.titi.tv.app.AppGraph): List<String> = withContext(Dispatchers.IO) {
        val device = graph.deviceStore.load() ?: return@withContext listOf("Télé inconnue du site")
        runCatching { graph.listsLoader().loadAll(device) }.fold(
            onSuccess = { results -> results.map { (name, r) -> if (r.error == null) "$name : ${r.channels} chaînes" else "$name : ${Redact.urls(r.error!!)}" } },
            onFailure = { listOf("Échec du chargement : ${Redact.urls(it.message ?: "erreur")}") },
        )
    }
}

@Composable
private fun Summary(lines: List<String>) = Column(
    Modifier.fillMaxSize().background(TitiColors.Background).padding(96.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text("Listes reçues", color = TitiColors.Text, fontSize = 40.sp)
    lines.forEach { Text(it, color = TitiColors.TextSoft, fontSize = 24.sp) }
}
