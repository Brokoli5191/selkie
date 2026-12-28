package app.brokoli5191.selkie.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import app.brokoli5191.selkie.ui.component.DownloadPicture
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers

/** Draws a picture for every address. Nobody has rights in these, and they never change. */
fun sampleImageLoader(context: Context): ImageLoader =
    ImageLoader.Builder(context)
        .coroutineContext(Dispatchers.Unconfined)
        .components {
            add(
                Interceptor { chain ->
                    val data = chain.request.data
                    val address = (data as? DownloadPicture)?.address ?: data.toString()
                    SuccessResult(
                        image = samplePicture(address).asImage(),
                        request = chain.request,
                        dataSource = DataSource.MEMORY,
                    )
                },
            )
        }
        .build()

private class Scene(val sky: Long, val sun: Long, val back: Long, val front: Long)

private val scenes =
    listOf(
        Scene(sky = 0xFFD98F5C, sun = 0xFFF7D9AE, back = 0xFFA96B45, front = 0xFF6F4632),
        Scene(sky = 0xFF4B7F9F, sun = 0xFFBFE1F0, back = 0xFF3A6480, front = 0xFF274659),
        Scene(sky = 0xFF6C5B93, sun = 0xFFD9CCF2, back = 0xFF544672, front = 0xFF392F50),
        Scene(sky = 0xFF7EA252, sun = 0xFFD9E9BC, back = 0xFF5F7E3D, front = 0xFF42592B),
        Scene(sky = 0xFFC46A6A, sun = 0xFFF6CFC6, back = 0xFF954C50, front = 0xFF653438),
        Scene(sky = 0xFF3C8C83, sun = 0xFFC1E8DF, back = 0xFF2C6B64, front = 0xFF1D4A46),
    )

/**
 * @param address decides what the picture looks like, "wide" is replaced by a square for "cover"
 */
private fun samplePicture(address: String): Bitmap {
    val number = address.sumOf { it.code }
    val scene = scenes[number % scenes.size]
    val width = if ("cover" in address) 540 else 960
    val height = if ("tall" in address) 1200 else 540
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(scene.sky.toInt())
    paint.color = scene.sun.toInt()
    val sunX = width * (0.25f + number % 5 * 0.12f)
    canvas.drawCircle(sunX, height * 0.42f, height * 0.24f, paint)
    canvas.drawHills(scene.back, height * 0.62f, height * 0.34f, width / 2.2f, number * 37f, paint)
    canvas.drawHills(scene.front, height * 0.84f, height * 0.2f, width / 1.6f, number * 53f, paint)
    return bitmap
}

private fun Canvas.drawHills(
    color: Long,
    base: Float,
    rise: Float,
    distance: Float,
    shift: Float,
    paint: Paint,
) {
    val hills =
        Path().apply {
            moveTo(-distance, height.toFloat())
            var x = -distance - shift % distance
            var isPeak = false
            while (x < width + distance) {
                lineTo(x, if (isPeak) base - rise else base)
                isPeak = !isPeak
                x += distance / 2
            }
            lineTo(width + distance, height.toFloat())
            close()
        }
    paint.color = color.toInt()
    drawPath(hills, paint)
}
