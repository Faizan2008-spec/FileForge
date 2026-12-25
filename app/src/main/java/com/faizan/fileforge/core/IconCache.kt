package com.faizan.fileforge.core

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Thread-safe in-memory icon & thumbnail cache decoded off the main thread.
 * Keeps UI scrolling at full refresh rate with zero frame drops.
 */
object IconCache {
    private const val MAX_ENTRIES = 220
    private val cache = LruCache<String, ImageBitmap>(MAX_ENTRIES)

    private fun keyApp(pkg: String): String = "app:$pkg"
    private fun keyFile(path: String, mtime: Long): String = "file:$path:$mtime"

    fun peekAppIcon(pkg: String): ImageBitmap? = cache.get(keyApp(pkg))
    fun peekFileThumb(path: String, mtime: Long): ImageBitmap? = cache.get(keyFile(path, mtime))

    suspend fun loadAppIcon(context: Context, pkg: String, sizePx: Int = 96): ImageBitmap? {
        val k = keyApp(pkg)
        cache.get(k)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(k)?.let { return@withContext it }
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(pkg)
                drawableToImageBitmap(drawable, sizePx).also { cache.put(k, it) }
            }.getOrNull()
        }
    }

    suspend fun loadFileThumbnail(
        context: Context,
        path: String,
        mtime: Long,
        sizePx: Int = 84
    ): ImageBitmap? {
        val k = keyFile(path, mtime)
        cache.get(k)?.let { return it }
        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return withContext(Dispatchers.IO) {
            cache.get(k)?.let { return@withContext it }
            when (ext) {
                "apk" -> loadApkIcon(context, path, sizePx)
                "jpg", "jpeg", "png", "webp", "bmp" -> decodeImageThumb(path, sizePx)
                else -> null
            }?.also { cache.put(k, it) }
        }
    }

    private fun loadApkIcon(context: Context, apkPath: String, sizePx: Int): ImageBitmap? {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, 0)
            } ?: return null
            val ai = info.applicationInfo ?: return null
            ai.sourceDir = apkPath
            ai.publicSourceDir = apkPath
            val drawable = ai.loadIcon(pm) ?: return null
            drawableToImageBitmap(drawable, sizePx)
        }.getOrNull()
    }

    private fun decodeImageThumb(path: String, targetPx: Int): ImageBitmap? {
        return runCatching {
            val f = File(path)
            if (!f.exists() || f.length() == 0L || f.length() > 30_000_000L) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while ((w / (sample * 2)) >= targetPx && (h / (sample * 2)) >= targetPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
            val scaled = if (bmp.width > targetPx * 2 || bmp.height > targetPx * 2) {
                val ratio = minOf(targetPx.toFloat() / bmp.width, targetPx.toFloat() / bmp.height)
                val nw = (bmp.width * ratio).toInt().coerceAtLeast(1)
                val nh = (bmp.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bmp, nw, nh, true).also {
                    if (it !== bmp) bmp.recycle()
                }
            } else bmp
            scaled.asImageBitmap()
        }.getOrNull()
    }

    private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= sizePx && src.height <= sizePx) {
                return src.asImageBitmap()
            }
            val scaled = Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
            return scaled.asImageBitmap()
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp.asImageBitmap()
    }
}
