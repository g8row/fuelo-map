package net.fuelo.testapp.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache

object MarkerIconFactory {

    private val cache = LruCache<String, Bitmap>(250)

    fun brandColor(logo: String): Int {
        val key = logo.lowercase()
        return when {
            "shell" in key -> Color.parseColor("#DD1D21")
            "omv" in key -> Color.parseColor("#005CA9")
            "lukoil" in key -> Color.parseColor("#D52B1E")
            "eko" in key -> Color.parseColor("#003A70")
            "petrol" in key -> Color.parseColor("#0072CE")
            "rompetrol" in key -> Color.parseColor("#F58220")
            "gazprom" in key -> Color.parseColor("#0079C1")
            "nis" in key -> Color.parseColor("#0079C1")
            "insa" in key -> Color.parseColor("#008751")
            "vm" in key -> Color.parseColor("#E65100")
            "cruise" in key -> Color.parseColor("#2E7D32")
            "circle" in key -> Color.parseColor("#D81B60")
            "bp" in key -> Color.parseColor("#009900")
            "mol" in key -> Color.parseColor("#009639")
            else -> Color.parseColor("#37474F")
        }
    }

    fun brandShortCode(logo: String): String {
        val clean = logo.lowercase().substringBefore("-").trim()
        return when {
            clean.startsWith("shell") -> "SHL"
            clean.startsWith("omv") -> "OMV"
            clean.startsWith("lukoil") -> "LUK"
            clean.startsWith("eko") -> "EKO"
            clean.startsWith("petrol") -> "PET"
            clean.startsWith("rompetrol") -> "ROM"
            clean.startsWith("gazprom") -> "GAZ"
            clean.startsWith("insa") -> "INS"
            clean.startsWith("vm") -> "VM"
            clean.isNotEmpty() -> clean.take(3).uppercase()
            else -> "GAS"
        }
    }

    fun stationIconKey(
        logo: String,
        priceText: String?,
        isCheapest: Boolean,
        isSelected: Boolean,
        isDarkMap: Boolean,
        accentColor: Int = Color.parseColor("#2563EB"),
        hasLogoBitmap: Boolean = false
    ): String = "st:$logo:${priceText ?: ""}:$isCheapest:$isSelected:$isDarkMap:$accentColor:$hasLogoBitmap"

    fun createStationBitmap(
        context: Context,
        logo: String,
        priceText: String?,
        isCheapest: Boolean,
        isSelected: Boolean,
        isDarkMap: Boolean = true,
        accentColor: Int = Color.parseColor("#2563EB"),
        onAccentColor: Int = Color.WHITE,
        logoBitmap: Bitmap? = null
    ): Bitmap {
        val cacheKey = stationIconKey(
            logo = logo,
            priceText = priceText,
            isCheapest = isCheapest,
            isSelected = isSelected,
            isDarkMap = isDarkMap,
            accentColor = accentColor,
            hasLogoBitmap = logoBitmap != null
        )
        cache.get(cacheKey)?.let { return it }

        val density = context.resources.displayMetrics.density
        val label = priceText ?: brandShortCode(logo)

        val bgColor = when {
            isSelected -> accentColor
            isCheapest -> Color.parseColor("#059669")
            priceText != null && isDarkMap -> Color.parseColor("#1E2430")
            priceText != null -> Color.WHITE
            else -> brandColor(logo)
        }
        val textColor = when {
            isSelected -> onAccentColor
            isCheapest || priceText == null || isDarkMap -> Color.WHITE
            else -> Color.parseColor("#202124")
        }
        val dotColor = brandColor(logo)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = (if (isSelected) 13.5f else 12f) * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val showLogoBadge = logoBitmap != null
        val showDot = !showLogoBadge && priceText != null
        val badgeSize = if (showLogoBadge) (if (isSelected) 20f else 18f) * density else 0f
        val dotRadius = if (showDot) 4.5f * density else 0f
        val leadingWidth = when {
            showLogoBadge -> badgeSize + 5f * density
            showDot -> dotRadius * 2 + 5f * density
            else -> 0f
        }
        val padLeft = (if (showLogoBadge) 5.5f else if (isSelected) 11f else 9f) * density
        val padRight = (if (isSelected) 11f else 9f) * density
        val padV = (if (isSelected) 7f else 5.5f) * density
        val pointerH = 6f * density
        val shadowPad = 3f * density

        val textWidth = textPaint.measureText(label)
        val fm = textPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent

        val pillW = padLeft + padRight + textWidth + leadingWidth
        val pillH = maxOf(padV * 2 + textHeight, if (showLogoBadge) badgeSize + 7f * density else 0f)
        val totalW = (pillW + shadowPad * 2).toInt().coerceAtLeast(1)
        val totalH = (pillH + pointerH + shadowPad * 2).toInt().coerceAtLeast(1)

        val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val rect = RectF(shadowPad, shadowPad, shadowPad + pillW, shadowPad + pillH)
        val corner = pillH / 2f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(80, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + 1.5f * density, rect.right, rect.bottom + 1.5f * density),
            corner,
            corner,
            shadowPaint
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, corner, corner, fillPaint)

        val cx = shadowPad + pillW / 2f
        val pointerPath = Path().apply {
            moveTo(cx - 5.5f * density, rect.bottom - 1f * density)
            lineTo(cx + 5.5f * density, rect.bottom - 1f * density)
            lineTo(cx, rect.bottom + pointerH)
            close()
        }
        canvas.drawPath(pointerPath, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when {
                isSelected -> Color.WHITE
                isCheapest -> Color.parseColor("#6EE7B7")
                isDarkMap -> Color.parseColor("#475569")
                else -> Color.argb(45, 0, 0, 0)
            }
            style = Paint.Style.STROKE
            strokeWidth = (if (isSelected) 2f else 1.25f) * density
        }
        canvas.drawRoundRect(rect, corner, corner, strokePaint)

        var textX = rect.left + padLeft
        if (showLogoBadge && logoBitmap != null) {
            val circleCx = textX + badgeSize / 2f
            val circleCy = rect.centerY()
            val circleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            }
            canvas.drawCircle(circleCx, circleCy, badgeSize / 2f, circleBgPaint)

            val inset = 2.5f * density
            val dst = RectF(
                circleCx - badgeSize / 2f + inset,
                circleCy - badgeSize / 2f + inset,
                circleCx + badgeSize / 2f - inset,
                circleCy + badgeSize / 2f - inset
            )
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(logoBitmap, null, dst, bmpPaint)
            textX += leadingWidth
        } else if (showDot) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSelected || isCheapest) Color.WHITE else dotColor
            }
            canvas.drawCircle(textX + dotRadius, rect.centerY(), dotRadius, dotPaint)
            textX += leadingWidth
        }

        val textY = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, textX, textY, textPaint)

        cache.put(cacheKey, bmp)
        return bmp
    }

    fun clusterIconKey(count: Int, accentColor: Int = Color.parseColor("#2563EB")): String =
        "cl:$count:$accentColor"

    fun createClusterBitmap(
        context: Context,
        count: Int,
        accentColor: Int = Color.parseColor("#2563EB"),
        onAccentColor: Int = Color.WHITE
    ): Bitmap {
        val cacheKey = clusterIconKey(count, accentColor)
        cache.get(cacheKey)?.let { return it }

        val density = context.resources.displayMetrics.density
        val sizePx = ((if (count >= 100) 44f else 38f) * density).toInt()
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(75, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        canvas.drawCircle(cx, cy, cx - 1f * density, outerPaint)

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
        }
        canvas.drawCircle(cx, cy, cx - 4.5f * density, innerPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        canvas.drawCircle(cx, cy, cx - 4.5f * density, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onAccentColor
            textSize = 12f * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val label = if (count > 999) "999+" else count.toString()
        val fm = textPaint.fontMetrics
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)

        cache.put(cacheKey, bmp)
        return bmp
    }

    fun createUserLocationBitmap(context: Context): Bitmap {
        val cacheKey = "user_dot"
        cache.get(cacheKey)?.let { return it }

        val density = context.resources.displayMetrics.density
        val sizePx = (34f * density).toInt()
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 59, 130, 246)
        }
        canvas.drawCircle(cx, cy, cx - 1f * density, haloPaint)

        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        canvas.drawCircle(cx, cy, 8.5f * density, whitePaint)

        val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2563EB")
        }
        canvas.drawCircle(cx, cy, 6.2f * density, bluePaint)

        cache.put(cacheKey, bmp)
        return bmp
    }
}
