package com.example.trafficjam.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.example.trafficjam.R
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

/** Everything that changes how a driver marker looks; used as cache key. */
internal data class DriverMarkerStyle(
    val initials: String,
    val color: Color,
    val online: Boolean,
    val hasChat: Boolean,
    val unread: Int,
    val accent: Color,
    val onlineColor: Color,
    val offlineColor: Color,
    val dangerColor: Color
)

/** Draws the markers with android.graphics because Google Maps needs bitmaps. */
internal class MapMarkerFactory(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val boldFont: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.overpass) }
        .getOrNull()
        ?.let { Typeface.create(it, Typeface.BOLD) }
        ?: Typeface.DEFAULT_BOLD
    private val driverCache = HashMap<DriverMarkerStyle, BitmapDescriptor>()
    private val reportCache = HashMap<String, BitmapDescriptor>()

    init {
        MapsInitializer.initialize(context.applicationContext)
    }

    private fun dp(value: Float) = value * density

    fun driver(style: DriverMarkerStyle): BitmapDescriptor = driverCache.getOrPut(style) {
        val size = dp(60f)
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = size / 2
        val radius = dp(17f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val alpha = if (style.online) 255 else 150

        // Soft shadow
        paint.color = android.graphics.Color.argb(50, 0, 0, 0)
        canvas.drawCircle(center, center + dp(1.5f), radius + dp(3.5f), paint)

        if (style.hasChat) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2.5f)
            paint.color = style.accent.toArgb()
            canvas.drawCircle(center, center, radius + dp(6f), paint)
            paint.style = Paint.Style.FILL
        }
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(center, center, radius + dp(3f), paint)
        paint.color = style.color.toArgb()
        paint.alpha = alpha
        canvas.drawCircle(center, center, radius, paint)
        paint.alpha = 255

        paint.color = android.graphics.Color.WHITE
        paint.typeface = boldFont
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(13f)
        val textY = center - (paint.descent() + paint.ascent()) / 2
        canvas.drawText(style.initials, center, textY, paint)

        // Online dot top right
        val dotX = center + radius * 0.72f
        val dotY = center - radius * 0.72f
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(dotX, dotY, dp(6f), paint)
        paint.color = (if (style.online) style.onlineColor else style.offlineColor).toArgb()
        canvas.drawCircle(dotX, dotY, dp(4.2f), paint)

        if (style.unread > 0) {
            val label = if (style.unread > 9) "9+" else style.unread.toString()
            paint.textSize = dp(10f)
            val badgeX = center - radius * 0.8f
            val badgeY = center - radius * 0.8f
            paint.color = android.graphics.Color.WHITE
            canvas.drawCircle(badgeX, badgeY, dp(9f), paint)
            paint.color = style.dangerColor.toArgb()
            canvas.drawCircle(badgeX, badgeY, dp(7.5f), paint)
            paint.color = android.graphics.Color.WHITE
            canvas.drawText(label, badgeX, badgeY - (paint.descent() + paint.ascent()) / 2, paint)
        }
        BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    fun ownPosition(accent: Color): BitmapDescriptor {
        val size = dp(24f)
        val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.argb(60, 0, 0, 0)
        canvas.drawCircle(size / 2, size / 2 + dp(1f), dp(10f), paint)
        paint.color = android.graphics.Color.WHITE
        canvas.drawCircle(size / 2, size / 2, dp(10f), paint)
        paint.color = accent.toArgb()
        canvas.drawCircle(size / 2, size / 2, dp(7f), paint)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    /**
     * Round traffic report icon with a small tip; reports in the other direction are faded.
     * A transparent margin enlarges the touch area, since the map hit-tests the whole bitmap.
     */
    fun report(emoji: String, color: Color, faded: Boolean): BitmapDescriptor = reportCache.getOrPut("$emoji$color$faded") {
        val margin = dp(8f)
        val width = dp(40f) + 2 * margin
        val height = dp(48f) + margin
        val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val centerX = width / 2
        val centerY = margin + dp(20f)
        val radius = dp(15f)
        val alpha = if (faded) 140 else 255
        paint.color = android.graphics.Color.argb(50, 0, 0, 0)
        canvas.drawCircle(centerX, centerY + dp(1.5f), radius + dp(3f), paint)
        val tip = android.graphics.Path().apply {
            moveTo(centerX - dp(7f), centerY + radius - dp(2f))
            lineTo(centerX + dp(7f), centerY + radius - dp(2f))
            lineTo(centerX, height - dp(2f))
            close()
        }
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(tip, paint)
        canvas.drawCircle(centerX, centerY, radius + dp(2.5f), paint)
        paint.color = color.toArgb()
        paint.alpha = alpha
        canvas.drawCircle(centerX, centerY, radius, paint)
        paint.alpha = alpha
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(16f)
        canvas.drawText(emoji, centerX, centerY - (paint.descent() + paint.ascent()) / 2, paint)
        BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    /** Small pill such as "10 km" at the edge of the radius circle. */
    fun label(text: String, textColor: Color, background: Color): BitmapDescriptor {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldFont
            textSize = dp(12f)
            textAlign = Paint.Align.CENTER
        }
        val width = paint.measureText(text) + dp(16f)
        val height = dp(22f)
        val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        paint.color = background.toArgb()
        canvas.drawRoundRect(RectF(0f, 0f, width, height), height / 2, height / 2, paint)
        paint.color = textColor.toArgb()
        canvas.drawText(text, width / 2, height / 2 - (paint.descent() + paint.ascent()) / 2, paint)
        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}
