package com.titi.tv.ui.common

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester

/**
 * Donne le focus à `requester` dès que l'élément est à l'écran.
 * Dans une liste (LazyColumn), les lignes ne sont placées qu'à l'image suivante : on attend donc jusqu'à
 * quelques images avant de demander le focus, sinon la demande se perd et aucune ligne n'est mise en évidence.
 */
suspend fun requestFocusSoon(requester: FocusRequester) {
    repeat(FOCUS_TRIES) {
        withFrameNanos { }
        if (runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return
    }
}

private const val FOCUS_TRIES = 5
