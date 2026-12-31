package com.mengding.app.logic

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** 把 [PeriodReport] 排成 A4 的 PDF，用安卓自带的 PdfDocument。长备注会换行，一页放不下接着排到下一页 */
object PeriodPdf {
    private const val W = 595; private const val H = 842      // A4，单位 1/72 英寸
    private const val SIDE = 50f; private const val TOP = 52f; private const val BOTTOM = 776f

    fun name(today: LocalDate) = "MewDing_" + today.toString().replace("-", "") + ".pdf"

    fun write(lines: List<PeriodReport.Line>, out: OutputStream) {
        val doc = PdfDocument()
        try {
            val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF777777.toInt() }
            var no = 0
            lateinit var page: PdfDocument.Page
            var y = TOP
            fun open() { no++; page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, no).create()); y = TOP }
            fun close() {
                page.canvas.drawText(tr("由使用者自己记录，不是诊断"), SIDE, 806f, foot)
                val n = "$no"; page.canvas.drawText(n, W - SIDE - foot.measureText(n), 806f, foot)
                doc.finishPage(page)
            }
            open()
            lines.forEach { l ->
                val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (l.kind == PeriodReport.Kind.NOTE) 0xFF777777.toInt() else Color.BLACK
                    textSize = when (l.kind) { PeriodReport.Kind.TITLE -> 20f; PeriodReport.Kind.HEAD -> 13f; else -> 10.5f }
                    if (l.kind == PeriodReport.Kind.TITLE || l.kind == PeriodReport.Kind.HEAD) typeface = Typeface.DEFAULT_BOLD
                }
                if (l.kind == PeriodReport.Kind.HEAD) { y += 14f; if (BOTTOM - y < 60f) { close(); open() } }   // 小标题不单独留在页尾
                val box = StaticLayout.Builder.obtain(l.text, 0, l.text.length, p, (W - SIDE * 2).toInt()).setLineSpacing(2f, 1f).build()
                for (i in 0 until box.lineCount) {
                    val top = box.getLineTop(i); val h = box.getLineBottom(i) - top
                    if (y + h > BOTTOM) { close(); open() }
                    val c = page.canvas
                    c.save()
                    c.clipRect(SIDE, y, W - SIDE, y + h)
                    c.translate(SIDE, y - top)
                    box.draw(c)
                    c.restore()
                    y += h
                }
                y += 5f
            }
            close()
            doc.writeTo(out)
        } finally { doc.close() }
    }

    /** 分享用的临时文件单独放一个文件夹：离开那一页、下次打开 App 时都会删 */
    private fun dir(ctx: Context) = File(ctx.cacheDir, "share/doc")
    fun clean(ctx: Context) { dir(ctx).deleteRecursively() }

    fun shareIntent(ctx: Context, lines: List<PeriodReport.Line>, today: LocalDate): Intent {
        clean(ctx)
        val f = File(dir(ctx).apply { mkdirs() }, name(today))
        f.outputStream().use { write(lines, it) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, tr("分享记录"))
    }
}
