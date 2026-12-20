package com.boxsmall.onething.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.BrandGreen
import com.boxsmall.onething.ui.theme.Forest
import com.boxsmall.onething.ui.theme.Ink
import com.boxsmall.onething.ui.theme.Paper
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/** The same bitmap drives preview, save, and the system share sheet. No hidden record metadata. */
internal fun renderSummaryCard(context: Context, goal: GoalSnapshot): Bitmap {
    val end = requireNotNull(goal.endDate)
    val stats = goal.summary(end)
    val span = stats.duration.coerceAtLeast(1)
    val width = 1080
    val height = 1536
    val image = createBitmap(width, height)
    val canvas = Canvas(image)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val forest = Forest.toArgb()
    val muted = 0xff655f57.toInt()
    fun label(text: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false) {
        paint.color = color
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        canvas.drawText(text, x, y, paint)
    }
    canvas.drawColor(Paper.toArgb())
    val icon = BitmapFactory.decodeResource(context.resources, goalIconResource(GoalIcon.fromKey(goal.iconKey)))
    canvas.drawBitmap(icon, null, Rect(446, 92, 634, 280), paint)

    paint.textSize = 72f
    paint.typeface = Typeface.DEFAULT_BOLD
    paint.color = Ink.toArgb()
    val title = StaticLayout.Builder.obtain(goal.name, 0, goal.name.length, paint, 924)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setIncludePad(false)
        .build()
    canvas.withTranslation(78f, 409f - title.height / 2f) {
        title.draw(this)
    }
    val date = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.ROOT)
    label("${goal.startDate.format(date)}   —   ${end.format(date)}", 540f, 570f, 42f, muted)

    paint.color = forest
    canvas.drawRoundRect(60f, 636f, 1020f, 940f, 52f, 52f, paint)
    listOf(300f to stats.completed, 780f to stats.longest).forEach { (x, value) ->
        val fontSize = (440f / (value.toString().length * .62f + 1.4f)).coerceAtMost(80f)
        label("$value 天", x, 787f, fontSize, Paper.toArgb(), true)
    }
    label("累计完成", 300f, 864f, 42f, Paper.toArgb())
    label("最长连续", 780f, 864f, 42f, Paper.toArgb())
    label("目标历时 $span 天", 540f, 1040f, 44f, forest, true)

    // Keep one square per calendar day, including the last (possibly partial) row.
    // Bound pathological system-clock jumps to the image's available pixel resolution.
    val cells = min(span, 900L * 272L).toInt()
    val columns = if (cells <= 12) cells else ceil(sqrt(cells * 900.0 / 272) / 7).toInt().coerceIn(1, 128) * 7
    val rows = (cells + columns - 1) / columns
    val stride = min(74f, min(900f / columns, 276f / rows))
    val side = if (stride < 4f) stride else stride * .78f
    val left = (width - stride * min(cells, columns)) / 2f + (stride - side) / 2f
    val top = 1206f - stride * rows / 2f + (stride - side) / 2f
    val done = goal.completionDates.mapTo(hashSetOf()) {
        (ChronoUnit.DAYS.between(goal.startDate, it) * cells / span).toInt()
    }
    for (day in 0 until cells) {
        val x = left + (day % columns) * stride
        val y = top + (day / columns) * stride
        paint.color = if (day in done) BrandGreen.toArgb() else 0xffe5e3db.toInt()
        canvas.drawRoundRect(x, y, x + side, y + side, side / 4f, side / 4f, paint)
    }
    label("一件 · 一次只坚持一件事", 540f, 1440f, 38f, muted)
    return image
}
