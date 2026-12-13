package com.titi.tv

import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** TITI doit apparaître dans le lanceur d'Android TV, avec son nom et sa bannière, sur les anciennes comme les récentes versions
 * (la plus ancienne que Robolectric sait simuler, et Android 15). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Config.OLDEST_SDK, 35])
class LauncherTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun `le lanceur TV ouvre MainActivity`() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(context.packageName)
        val found = context.packageManager.queryIntentActivities(intent, 0)
        assertEquals(listOf(MainActivity::class.java.name), found.map { it.activityInfo.name })
    }

    @Test
    fun `le nom affiché est TITI et une bannière est fournie`() {
        val info = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        assertEquals("TITI", context.packageManager.getApplicationLabel(info).toString())
        assertNotEquals(0, info.banner)
    }

    @Test
    fun `la sauvegarde Android est désactivée`() {
        val info = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertTrue(info.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP == 0)
    }
}

class VersionCodeTest {
    @Test
    fun `le code de version de l'APK suit la formule de AppVersion`() {
        assertEquals(com.titi.core.model.AppVersion.codeOf(BuildConfig.VERSION_NAME), BuildConfig.VERSION_CODE)
    }
}
