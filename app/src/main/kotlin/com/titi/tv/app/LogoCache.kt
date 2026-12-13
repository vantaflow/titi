package com.titi.tv.app

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap

/**
 * Logos des chaînes pour le guide dessiné sur mesure : chargés en petit (Coil), gardés en mémoire (au plus 300),
 * et `onLoaded` redemande un dessin quand un logo arrive. Tant qu'il n'est pas là, `logoOf` rend null.
 */
class LogoCache(private val context: Context, private val onLoaded: () -> Unit) {
    private val cache = LruCache<String, Bitmap>(300)
    private val asked = HashSet<String>()

    fun logoOf(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        cache.get(url)?.let { return it }
        if (asked.add(url)) {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(160, 96)
                .allowHardware(false) // le dessin sur Canvas logiciel exige une image classique
                .target(onSuccess = { image -> cache.put(url, image.toBitmap()); onLoaded() })
                .build()
            SingletonImageLoader.get(context).enqueue(request)
        }
        return null
    }
}
