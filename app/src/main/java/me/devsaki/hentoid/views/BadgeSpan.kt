package me.devsaki.hentoid.views

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import androidx.annotation.ColorInt
import kotlin.math.roundToInt

/**
 * Tankobon : text drawn inside a rounded "pill", in the middle of a line of text
 * Replaces the cn.nekocode.badge library (JitPack only), which did the same with a drawable
 *
 * @param paddingH Horizontal padding, in pixels
 * @param paddingV Vertical padding, in pixels
 * @param textScale Size of the badge text relative to the surrounding text
 */
class BadgeSpan(
    @param:ColorInt private val backgroundColor: Int,
    @param:ColorInt private val textColor: Int,
    private val paddingH: Float,
    private val paddingV: Float,
    private val textScale: Float = 0.85f
) : ReplacementSpan() {

    private val rect = RectF()

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val textPaint = Paint(paint).apply { textSize = paint.textSize * textScale }
        if (fm != null) {
            // Make room for the padding without shrinking the line
            paint.getFontMetricsInt(fm)
            val extra = (paddingV - (fm.descent - fm.ascent) * (1 - textScale) / 2)
                .coerceAtLeast(0f).roundToInt()
            fm.ascent -= extra
            fm.top = minOf(fm.top, fm.ascent)
            fm.descent += extra
            fm.bottom = maxOf(fm.bottom, fm.descent)
        }
        return (textPaint.measureText(text, start, end) + 2 * paddingH).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val textPaint = Paint(paint).apply {
            textSize = paint.textSize * textScale
            color = textColor
            isAntiAlias = true
        }
        val metrics = textPaint.fontMetrics
        val textWidth = textPaint.measureText(text, start, end)
        // Center the badge on the text's own vertical center
        val centerY = y + (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        val halfHeight = (metrics.descent - metrics.ascent) / 2 + paddingV
        rect.set(x, centerY - halfHeight, x + textWidth + 2 * paddingH, centerY + halfHeight)

        val bgPaint = Paint(paint).apply {
            color = backgroundColor
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawRoundRect(rect, halfHeight, halfHeight, bgPaint)
        val baseline = centerY - (metrics.ascent + metrics.descent) / 2
        canvas.drawText(text, start, end, x + paddingH, baseline, textPaint)
    }

    companion object {
        fun of(
            text: String,
            @ColorInt backgroundColor: Int,
            @ColorInt textColor: Int,
            paddingH: Float,
            paddingV: Float
        ): SpannableString = SpannableString(text).apply {
            setSpan(
                BadgeSpan(backgroundColor, textColor, paddingH, paddingV),
                0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }
}
