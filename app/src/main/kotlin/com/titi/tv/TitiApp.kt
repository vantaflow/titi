package com.titi.tv

import android.app.Application
import com.titi.tv.app.AppGraph

/** L'application : tient l'AppGraph, partagé par tous les écrans. */
class TitiApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
