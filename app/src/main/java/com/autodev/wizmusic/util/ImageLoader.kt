package com.autodev.wizmusic.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Utilitar pentru încărcarea și cache‑ul imaginilor thumbnail fără a folosi librării externe.
 */
object ImageLoader {

    // Cache în memorie cu dimensiune limitată la 1/8 din memoria maximă a aplicației
    private val memoryCache: LruCache<String, Bitmap> =
        object : LruCache<String, Bitmap>(maxMemoryCacheSize()) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                value.byteCount / 1024
        }

    /**
     * Încarcă o imagine thumbnail în [target] din sursa specificată.
     *
     * @param context Contextul aplicației (folosit pentru acces la resurse).
     * @param source Calea locală sau URL-ul imaginii. Dacă este null sau gol, nu se face nimic.
     * @param target ImageView în care se va afișa imaginea.
     */
    fun loadThumbnail(context: Context, source: String?, target: ImageView) {
        if (source.isNullOrBlank()) return

        // Verificăm cache‑ul înainte de a descărca
        memoryCache.get(source)?.let { cachedBitmap ->
            setImageOnMainThread(target, cachedBitmap)
            return
        }

        GlobalScope.launch(Dispatchers.IO) {
            try {
                val reqWidth = if (target.width > 0) target.width else 200
                val reqHeight = if (target.height > 0) target.height else 200

                val bitmap = if (isLocalFile(source)) {
                    decodeSampledBitmapFromFile(
                        source,
                        reqWidth,
                        reqHeight
                    )
                } else {
                    downloadAndDecodeBitmap(
                        source,
                        reqWidth,
                        reqHeight
                    )
                }

                bitmap?.let {
                    memoryCache.put(source, it)
                    setImageOnMainThread(target, it)
                }
            } catch (e: Exception) {
                // În caz de eroare nu facem nimic; poți adăuga un placeholder aici
            }
        }
    }

    /** Determină dacă sursa reprezintă un fișier local existent. */
    private fun isLocalFile(path: String): Boolean =
        File(path).exists()

    /** Descarcă imaginea de la URL și o decodează cu dimensiuni optimizate. */
    private fun downloadAndDecodeBitmap(
        urlString: String,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.instanceFollowRedirects = true
        connection.requestMethod = "GET"
        connection.doInput = true

        connection.connect()
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            return null
        }

        val inputStream = connection.inputStream
        val bytes = inputStream.readBytes()
        inputStream.close()
        connection.disconnect()

        return decodeSampledBitmapFromByteArray(bytes, reqWidth, reqHeight)
    }

    /** Decodează bitmap‑ul dintr-un fișier local cu dimensiuni optimizate. */
    private fun decodeSampledBitmapFromFile(
        filePath: String,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        // Pasul 1: obținem dimensiunile imaginii fără a încărca bitmap‑ul complet
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, options)

        // Pasul 2: calculăm inSampleSize
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)

        // Pasul 3: decodăm bitmap‑ul cu inSampleSize setat
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(filePath, options)
    }

    /** Decodează bitmap‑ul dintr-un array de bytes cu dimensiuni optimizate. */
    private fun decodeSampledBitmapFromByteArray(
        bytes: ByteArray,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        // Pasul 1: obținem dimensiunile imaginii fără a încărca bitmap‑ul complet
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)

        // Pasul 2: calculăm inSampleSize
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)

        // Pasul 3: decodăm bitmap‑ul cu inSampleSize setat
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /** Calculează inSampleSize pentru a evita OOM. */
    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        if (reqWidth <= 0 || reqHeight <= 0) return 1

        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2

            while ((halfHeight / inSampleSize) >= reqHeight &&
                (halfWidth / inSampleSize) >= reqWidth
            ) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    /** Setează bitmap‑ul pe ImageView pe thread‑ul principal. */
    private suspend fun setImageOnMainThread(target: ImageView, bitmap: Bitmap) =
        withContext(Dispatchers.Main) {
            target.setImageBitmap(bitmap)
        }

    /** Calculează dimensiunea cache‑ului în kilobytes (1/8 din memoria maximă). */
    private fun maxMemoryCacheSize(): Int {
        val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        return maxMemory / 8
    }
}
