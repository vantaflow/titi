package com.titi.tv.app

import android.content.Context
import com.titi.core.cloud.PairingFlow
import com.titi.core.cloud.SyncClient
import com.titi.core.data.TitiDatabase
import com.titi.tv.cloud.EncryptedDeviceStore
import com.titi.tv.cloud.KeystoreSecretBox
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Les objets partagés de l'appli, créés une seule fois (pas de bibliothèque d'injection : démarrage plus rapide).
 */
class AppGraph(context: Context) {
    val siteUrl = "https://titi.ipitivi.com"
    val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    val secretBox = KeystoreSecretBox()
    val deviceStore = EncryptedDeviceStore(context.getSharedPreferences("titi-device", Context.MODE_PRIVATE), secretBox)
    val sync = SyncClient(siteUrl, http)
    val db: TitiDatabase by lazy { TitiDatabase.open(context) }
    /** Enregistrements et rappels (base à part, jamais effacée par une mise à jour de TITI). */
    val planner: com.titi.tv.planner.Planner by lazy { com.titi.tv.planner.Planner(context.applicationContext, com.titi.core.data.PlannerDatabase.open(context)) }

    fun pairingFlow() = PairingFlow(sync, deviceStore)

    fun listsLoader() = ListsLoader(sync, db, secretBox, http)

    fun epgLoader() = EpgLoader(db, secretBox, http)
}
