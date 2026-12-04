package net.fuelo.testapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object BrandLogoLoader {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val memoryCache = LruCache<String, Bitmap>(120)
    private val failedSlugs = ConcurrentHashMap.newKeySet<String>()

    fun getCached(logo: String): Bitmap? {
        val key = sanitize(logo)
        if (key.isEmpty()) return null
        return memoryCache.get(key)
    }

    suspend fun loadLogo(context: Context, logo: String): Bitmap? {
        val key = sanitize(logo)
        if (key.isEmpty() || key == "default" || key in failedSlugs) return null

        memoryCache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            memoryCache.get(key)?.let { return@withContext it }

            val cacheDir = File(context.cacheDir, "brand_logos").apply { mkdirs() }
            val diskFile = File(cacheDir, "$key.png")

            // 1. Try disk cache
            if (diskFile.exists() && diskFile.length() > 0) {
                val bmp = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (bmp != null) {
                    memoryCache.put(key, bmp)
                    return@withContext bmp
                }
            }

            // 2. Fetch from Fuelo
            val url = "https://m.fuelo.net/img/logos/$key.png"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "FueloMapTest/1.0")
                .get()
                .build()

            val bmp = runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (decoded != null) {
                        runCatching { diskFile.writeBytes(bytes) }
                    }
                    decoded
                }
            }.getOrNull()

            if (bmp != null) {
                memoryCache.put(key, bmp)
            } else {
                failedSlugs.add(key)
            }
            bmp
        }
    }

    private fun sanitize(logo: String): String {
        return logo.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
    }
}
