package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-bounded LRU cache for app launcher icons.
 * Decodes icons lazily off the main thread at an exact display-sized resolution (96px)
 * so scrolling hundreds of installed apps uses < 8 MB RAM and runs at full 60/120 FPS.
 */
object AppIconCache {

    private const val ICON_PX = 96
    // Max 8 MB of cached ImageBitmaps (each 96x96 ARGB_8888 is ~36 KB -> ~220 icons max)
    private const val MAX_CACHE_KB = 8 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    fun getCached(packageName: String): ImageBitmap? = cache.get(packageName)

    suspend fun loadIcon(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }

        return withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }

            val drawable = runCatching {
                context.packageManager.getApplicationIcon(packageName)
            }.getOrNull() ?: return@withContext null

            val imageBitmap = renderCompactBitmap(drawable)?.asImageBitmap()
            if (imageBitmap != null) {
                cache.put(packageName, imageBitmap)
            }
            imageBitmap
        }
    }

    fun clear() {
        cache.evictAll()
    }

    private fun renderCompactBitmap(drawable: Drawable): Bitmap? {
        return runCatching {
            val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, ICON_PX, ICON_PX)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
    }
}
