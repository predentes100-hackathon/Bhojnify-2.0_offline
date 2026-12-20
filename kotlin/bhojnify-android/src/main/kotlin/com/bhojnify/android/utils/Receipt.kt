package com.bhojnify.android.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.bhojnify.core.model.Customer
import com.bhojnify.core.model.OwnerProfile
import com.bhojnify.core.model.Payment
import java.io.File

/** Renders a payment receipt as a PNG (shares cleanly into WhatsApp) — no PDF library, no network. */
object Receipt {
    data class Labels(
        val title: String, val receiptNo: String, val date: String, val customer: String,
        val plan: String, val validTill: String, val method: String, val note: String,
        val amount: String, val thanks: String
    )

    fun render(context: Context, payment: Payment, customer: Customer?, profile: OwnerProfile, labels: Labels): File {
        val width = 720
        val rows = buildList {
            add(labels.receiptNo to payment.id.take(8).uppercase())
            add(labels.date to payment.date)
            customer?.let {
                add(labels.customer to it.name)
                add(labels.plan to it.plan)
                add(labels.validTill to it.expiryDate)
            }
            add(labels.method to payment.method)
            if (payment.note.isNotBlank()) add(labels.note to payment.note)
        }
        val height = 420 + rows.size * 64 + 160
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val green = Color.rgb(31, 92, 63)
        val ink = Color.rgb(28, 28, 28)
        val muted = Color.rgb(110, 110, 110)
        fun paint(size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; textAlign = align
            typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

        canvas.drawRect(0f, 0f, width.toFloat(), 170f, Paint().apply { color = green })
        canvas.drawText(profile.messName.ifBlank { "Bhojnify" }.take(32), 48f, 82f, paint(40f, Color.WHITE, bold = true))
        val contact = listOf(profile.phone, profile.location).filter { it.isNotBlank() }.joinToString(" · ")
        if (contact.isNotBlank()) canvas.drawText(contact.take(48), 48f, 128f, paint(24f, Color.argb(220, 255, 255, 255)))

        canvas.drawText(labels.title.uppercase(), 48f, 236f, paint(24f, muted, bold = true))
        canvas.drawText(formatRupees(payment.amount), 48f, 316f, paint(64f, ink, bold = true))

        var y = 400f
        val divider = Paint().apply { color = Color.rgb(230, 230, 230); strokeWidth = 2f }
        rows.forEach { (label, value) ->
            canvas.drawLine(48f, y - 40f, width - 48f, y - 40f, divider)
            canvas.drawText(label, 48f, y, paint(24f, muted))
            canvas.drawText(value.take(34), width - 48f, y, paint(26f, ink, bold = true, align = Paint.Align.RIGHT))
            y += 64f
        }
        canvas.drawText(labels.thanks, width / 2f, height - 60f, paint(24f, green, bold = true, align = Paint.Align.CENTER))

        val file = File(ShareFiles.dir(context), "receipt-${payment.id.take(8)}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }
}
