package com.devjm.posterprintjm.pdf

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.devjm.posterprintjm.engine.PosterLayoutEngine
import com.devjm.posterprintjm.model.LayoutPlan
import com.devjm.posterprintjm.model.PosterConfig
import com.devjm.posterprintjm.model.TileRect
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ExportResult(
    val shareFile: File,
    val displayName: String,
    val pagesWritten: Int,
    val savedToDownloads: Boolean
)

object PosterPdfExporter {
    private const val PT_PER_MM = 72.0 / 25.4

    private fun mmToPt(mm: Double): Float = (mm * PT_PER_MM).toFloat()

    private fun fmtBr(value: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f", value).replace('.', ',')

    /** Carrega a imagem com orientação EXIF correta e limite seguro de memória para dispositivos móveis. */
    fun loadBitmapFromUri(context: Context, uri: Uri, maxSidePx: Int = 3600): Bitmap {
        val tempFile = File.createTempFile("poster_src_", ".img", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Não foi possível abrir a imagem selecionada.")
            input.use { src ->
                FileOutputStream(tempFile).use { dst -> src.copyTo(dst) }
            }
            require(tempFile.length() > 0L) { "A imagem selecionada está vazia." }

            val oriented: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val source = ImageDecoder.createSource(tempFile)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                        val rawW = info.size.width
                        val rawH = info.size.height
                        val longest = max(rawW, rawH)
                        if (longest > maxSidePx) {
                            val scale = maxSidePx.toFloat() / longest.toFloat()
                            decoder.setTargetSize(
                                max(1, (rawW * scale).roundToInt()),
                                max(1, (rawH * scale).roundToInt())
                            )
                        }
                    }
                }.getOrElse {
                    decodeWithBitmapFactory(tempFile, maxSidePx)
                }
            } else {
                decodeWithBitmapFactory(tempFile, maxSidePx)
            }

            // Achata transparência sobre fundo branco para impressão limpa
            val flat = Bitmap.createBitmap(oriented.width, oriented.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(flat)
            c.drawColor(Color.WHITE)
            c.drawBitmap(oriented, 0f, 0f, null)
            if (oriented != flat) oriented.recycle()
            return flat
        } finally {
            tempFile.delete()
        }
    }

    private fun decodeWithBitmapFactory(file: File, maxSidePx: Int): Bitmap {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)

        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        require(rawW > 0 && rawH > 0) { "Arquivo de imagem inválido ou formato não suportado." }

        var inSampleSize = 1
        while (max(rawW / inSampleSize, rawH / inSampleSize) > maxSidePx * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            ?: error("Falha ao decodificar a imagem.")

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        }

        return if (!matrix.isIdentity) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it != decoded) decoded.recycle()
            }
        } else {
            decoded
        }
    }

    fun isTileBlank(bitmap: Bitmap, plan: LayoutPlan, tile: TileRect): Boolean {
        if (tile.contentWidthMm <= PosterLayoutEngine.EPS || tile.contentHeightMm <= PosterLayoutEngine.EPS) {
            return true
        }
        val srcRect = computeSourceRect(bitmap, plan, tile)
        if (srcRect.width() <= 0 || srcRect.height() <= 0) return true

        val stepX = max(1, srcRect.width() / 24)
        val stepY = max(1, srcRect.height() / 24)
        var y = srcRect.top
        while (y < srcRect.bottom) {
            var x = srcRect.left
            while (x < srcRect.right) {
                val px = bitmap.getPixel(x, y)
                if (Color.red(px) < 250 || Color.green(px) < 250 || Color.blue(px) < 250) {
                    return false
                }
                x += stepX
            }
            y += stepY
        }
        return true
    }

    private fun computeSourceRect(bitmap: Bitmap, plan: LayoutPlan, tile: TileRect): Rect {
        val sx = bitmap.width.toDouble() / plan.imageWidthPx.toDouble()
        val sy = bitmap.height.toDouble() / plan.imageHeightPx.toDouble()

        val cropL = plan.cropBoxPx.left * sx
        val cropT = plan.cropBoxPx.top * sy
        val cropW = plan.cropBoxPx.width * sx
        val cropH = plan.cropBoxPx.height * sy

        val u0 = tile.posterX0Mm / plan.posterWidthMm
        val v0 = tile.posterY0Mm / plan.posterHeightMm
        val u1 = tile.posterX1Mm / plan.posterWidthMm
        val v1 = tile.posterY1Mm / plan.posterHeightMm

        val left = max(0, min(bitmap.width - 1, floor(cropL + u0 * cropW).toInt()))
        val top = max(0, min(bitmap.height - 1, floor(cropT + v0 * cropH).toInt()))
        val right = max(left + 1, min(bitmap.width, ceil(cropL + u1 * cropW).toInt()))
        val bottom = max(top + 1, min(bitmap.height, ceil(cropT + v1 * cropH).toInt()))
        return Rect(left, top, right, bottom)
    }

    fun exportPosterPdf(
        context: Context,
        bitmap: Bitmap,
        plan: LayoutPlan,
        config: PosterConfig,
        fileBaseName: String = "PosterPrintJM",
        onProgress: (done: Int, total: Int, status: String) -> Unit = { _, _, _ -> }
    ): ExportResult {
        val tilesToPrint = if (config.skipBlankPages) plan.printableTiles else plan.tiles
        require(tilesToPrint.isNotEmpty()) {
            "Todas as folhas ficaram em branco. Desmarque 'Ignorar páginas em branco'."
        }

        val pageW = mmToPt(plan.pageWidthMm).roundToInt()
        val pageH = mmToPt(plan.pageHeightMm).roundToInt()
        val totalSteps = tilesToPrint.size + if (config.includeAssemblyMap) 1 else 0
        var step = 0

        val document = PdfDocument()
        var pageNumber = 1

        try {
            if (config.includeAssemblyMap) {
                onProgress(step, totalSteps, "Desenhando mapa de montagem...")
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber++).create()
                val page = document.startPage(pageInfo)
                drawAssemblyMap(page.canvas, bitmap, plan, config, tilesToPrint, pageW.toFloat(), pageH.toFloat())
                document.finishPage(page)
                step++
            }

            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            tilesToPrint.forEachIndexed { idx, tile ->
                onProgress(step, totalSteps, "Gerando folha ${idx + 1} de ${tilesToPrint.size} (${tile.label})...")
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber++).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                if (tile.contentWidthMm > PosterLayoutEngine.EPS && tile.contentHeightMm > PosterLayoutEngine.EPS) {
                    val srcRect = computeSourceRect(bitmap, plan, tile)
                    val dstLeft = mmToPt(plan.marginMm + tile.offsetInPrintableXMm)
                    val dstTop = mmToPt(plan.marginMm + tile.offsetInPrintableYMm)
                    val dstRight = dstLeft + mmToPt(tile.contentWidthMm)
                    val dstBottom = dstTop + mmToPt(tile.contentHeightMm)
                    val dstRect = RectF(dstLeft, dstTop, dstRight, dstBottom)

                    canvas.drawBitmap(bitmap, srcRect, dstRect, imgPaint)

                    if (config.drawCutMarks) {
                        drawCutMarks(canvas, dstRect, plan, tile)
                    }
                }

                if (config.drawLabels) {
                    drawTileLabel(canvas, plan, tile, idx + 1, tilesToPrint.size)
                }

                document.finishPage(page)
                step++
            }

            onProgress(totalSteps, totalSteps, "Salvando arquivo PDF...")
            val wCm = (plan.posterWidthMm / 10.0).roundToInt()
            val hCm = (plan.posterHeightMm / 10.0).roundToInt()
            val safeBase = fileBaseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "PosterPrintJM" }
            val fileName = "${safeBase}_${wCm}x${hCm}cm.pdf"

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val shareFile = File(exportDir, fileName)
            FileOutputStream(shareFile).use { fos ->
                document.writeTo(fos)
            }

            val savedToDownloads = copyToDownloads(context, shareFile, fileName)
            return ExportResult(
                shareFile = shareFile,
                displayName = fileName,
                pagesWritten = pageNumber - 1,
                savedToDownloads = savedToDownloads
            )
        } finally {
            document.close()
        }
    }

    private fun copyToDownloads(context: Context, sourceFile: File, fileName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/PosterPrintJM"
                    )
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { it.copyTo(out) }
                    }
                    true
                } else {
                    false
                }
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun drawCutMarks(canvas: Canvas, dst: RectF, plan: LayoutPlan, tile: TileRect) {
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(38, 38, 38)
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }

        if (plan.marginMm >= 3.0) {
            val gap = mmToPt(1.2)
            val len = mmToPt(max(1.5, min(plan.marginMm - 1.5, 5.5)))

            val corners = listOf(
                Triple(dst.left, dst.top, -1f to -1f),
                Triple(dst.right, dst.top, 1f to -1f),
                Triple(dst.left, dst.bottom, -1f to 1f),
                Triple(dst.right, dst.bottom, 1f to 1f)
            )
            for ((cx, cy, dirs) in corners) {
                val (sx, sy) = dirs
                canvas.drawLine(cx + sx * gap, cy, cx + sx * (gap + len), cy, markPaint)
                canvas.drawLine(cx, cy + sy * gap, cx, cy + sy * (gap + len), markPaint)
            }

            if (plan.overlapMm > PosterLayoutEngine.EPS) {
                val overlapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(11, 115, 212)
                    strokeWidth = 0.7f
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(2.5f, 2.5f), 0f)
                }
                val tick = mmToPt(max(1.5, min(plan.marginMm - 1.5, 4.5)))

                if (tile.hasRightNeighbor && tile.contentWidthMm > plan.stepWidthMm + PosterLayoutEngine.EPS) {
                    val sx = mmToPt(plan.marginMm + plan.stepWidthMm)
                    canvas.drawLine(sx, dst.top - gap, sx, dst.top - gap - tick, overlapPaint)
                    canvas.drawLine(sx, dst.bottom + gap, sx, dst.bottom + gap + tick, overlapPaint)
                }
                if (tile.hasLeftNeighbor && tile.contentWidthMm > plan.overlapMm + PosterLayoutEngine.EPS) {
                    val sx = mmToPt(plan.marginMm + plan.overlapMm)
                    canvas.drawLine(sx, dst.top - gap, sx, dst.top - gap - tick, overlapPaint)
                    canvas.drawLine(sx, dst.bottom + gap, sx, dst.bottom + gap + tick, overlapPaint)
                }
                if (tile.hasBottomNeighbor && tile.contentHeightMm > plan.stepHeightMm + PosterLayoutEngine.EPS) {
                    val sy = mmToPt(plan.marginMm + plan.stepHeightMm)
                    canvas.drawLine(dst.left - gap, sy, dst.left - gap - tick, sy, overlapPaint)
                    canvas.drawLine(dst.right + gap, sy, dst.right + gap + tick, sy, overlapPaint)
                }
                if (tile.hasTopNeighbor && tile.contentHeightMm > plan.overlapMm + PosterLayoutEngine.EPS) {
                    val sy = mmToPt(plan.marginMm + plan.overlapMm)
                    canvas.drawLine(dst.left - gap, sy, dst.left - gap - tick, sy, overlapPaint)
                    canvas.drawLine(dst.right + gap, sy, dst.right + gap + tick, sy, overlapPaint)
                }
            }
        }
    }

    private fun drawTileLabel(
        canvas: Canvas,
        plan: LayoutPlan,
        tile: TileRect,
        sheetIdx: Int,
        totalSheets: Int
    ) {
        if (plan.marginMm < 4.0) return
        val fontSize = if (plan.marginMm >= 7.0) 7.5f else 6.0f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(65, 72, 84)
            textSize = fontSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val wCm = fmtBr(plan.posterWidthMm / 10.0, 1)
        val hCm = fmtBr(plan.posterHeightMm / 10.0, 1)
        val text = "${tile.label}   |   Folha $sheetIdx de $totalSheets   |   Pôster $wCm × $hCm cm   |   Imprimir em 100%"
        val cx = mmToPt(plan.pageWidthMm / 2.0)
        val yTop = mmToPt(plan.marginMm / 2.0) + fontSize * 0.35f
        canvas.drawText(text, cx, yTop, paint)

        if (plan.overlapMm > PosterLayoutEngine.EPS) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(80, 105, 130)
                textSize = max(5.5f, fontSize - 1f)
                textAlign = Paint.Align.CENTER
            }
            val footer = "Aba de colagem: ${fmtBr(plan.overlapMm, 1)} mm  •  Traços azuis nas margens indicam o alinhamento"
            val yBottom = mmToPt(plan.pageHeightMm - plan.marginMm / 2.0) + fontSize * 0.3f
            canvas.drawText(footer, cx, yBottom, footerPaint)
        }
    }

    private fun drawAssemblyMap(
        canvas: Canvas,
        bitmap: Bitmap,
        plan: LayoutPlan,
        config: PosterConfig,
        tilesToPrint: List<TileRect>,
        pw: Float,
        ph: Float
    ) {
        canvas.drawColor(Color.WHITE)
        val pad = mmToPt(16.0)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 32, 87)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("PosterPrintJM — Mapa de Montagem", pad, pad + mmToPt(5.0), titlePaint)

        val linePaint = Paint().apply {
            color = Color.rgb(216, 226, 240)
            strokeWidth = 1f
        }
        canvas.drawLine(pad, pad + mmToPt(8.5), pw - pad, pad + mmToPt(8.5), linePaint)

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 9.2f
        }
        val wCm = plan.posterWidthMm / 10.0
        val hCm = plan.posterHeightMm / 10.0
        val lines = listOf(
            "Tamanho final: ${fmtBr(wCm, 1)} × ${fmtBr(hCm, 1)} cm (${fmtBr(wCm / 100.0, 2)} × ${fmtBr(hCm / 100.0, 2)} m)",
            "Papel: ${config.paper.label} (${config.orientation.label}) • Grade: ${plan.cols} × ${plan.rows} • Folhas: ${tilesToPrint.size}",
            "Margem: ${fmtBr(plan.marginMm, 1)} mm • Sobreposição: ${fmtBr(plan.overlapMm, 1)} mm • Qualidade: ${plan.effectiveDpi.roundToInt()} DPI (${plan.qualityLevel.label})"
        )
        var y = pad + mmToPt(15.0)
        for (l in lines) {
            canvas.drawText(l, pad, y, bodyPaint)
            y += mmToPt(5.2)
        }

        // Aviso 100%
        val tipRect = RectF(pad, y + mmToPt(1.0), pw - pad, y + mmToPt(12.5))
        val tipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(234, 243, 255)
            style = Paint.Style.FILL
        }
        val tipStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(2, 115, 212)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(tipRect, mmToPt(2.5), mmToPt(2.5), tipBg)
        canvas.drawRoundRect(tipRect, mmToPt(2.5), mmToPt(2.5), tipStroke)

        val tipTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 32, 87)
            textSize = 8.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            "IMPORTANTE: imprima em 'Tamanho Real' / 'Escala 100%' (desative 'Ajustar à página').",
            tipRect.left + mmToPt(3.5),
            tipRect.top + mmToPt(7.2),
            tipTitle
        )

        // Diagrama
        val diagTop = tipRect.bottom + mmToPt(8.0)
        val diagBottom = ph - pad - mmToPt(8.0)
        val availW = pw - 2 * pad
        val availH = max(mmToPt(40.0), diagBottom - diagTop)
        val scale = min(availW / plan.gridWidthMm.toFloat(), availH / plan.gridHeightMm.toFloat())
        val diagW = plan.gridWidthMm.toFloat() * scale
        val diagH = plan.gridHeightMm.toFloat() * scale
        val ox = pad + (availW - diagW) / 2f
        val oy = diagTop + (availH - diagH) / 2f

        val bgRect = RectF(ox, oy, ox + diagW, oy + diagH)
        canvas.drawRect(bgRect, Paint().apply { color = Color.rgb(248, 250, 254) })

        val sx = bitmap.width.toDouble() / plan.imageWidthPx.toDouble()
        val sy = bitmap.height.toDouble() / plan.imageHeightPx.toDouble()
        val srcCrop = Rect(
            (plan.cropBoxPx.left * sx).roundToInt(),
            (plan.cropBoxPx.top * sy).roundToInt(),
            (plan.cropBoxPx.right * sx).roundToInt(),
            (plan.cropBoxPx.bottom * sy).roundToInt()
        )
        val posterDst = RectF(
            ox,
            oy,
            ox + plan.posterWidthMm.toFloat() * scale,
            oy + plan.posterHeightMm.toFloat() * scale
        )
        canvas.drawBitmap(bitmap, srcCrop, posterDst, Paint(Paint.FILTER_BITMAP_FLAG))

        val pageNumByRc = HashMap<Pair<Int, Int>, Int>()
        tilesToPrint.forEachIndexed { idx, t -> pageNumByRc[t.row to t.col] = idx + 2 }

        val gridStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(2, 115, 212)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 32, 87)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        for (tile in plan.tiles) {
            val cx0 = ox + tile.gridXMm.toFloat() * scale
            val cy0 = oy + tile.gridYMm.toFloat() * scale
            val cw = (if (tile.col == plan.cols - 1) plan.printableWidthMm else plan.stepWidthMm).toFloat() * scale
            val ch = (if (tile.row == plan.rows - 1) plan.printableHeightMm else plan.stepHeightMm).toFloat() * scale
            val cellRect = RectF(cx0, cy0, cx0 + cw, cy0 + ch)
            canvas.drawRect(cellRect, gridStroke)

            val fontSz = max(5.5f, min(9.5f, min(cw, ch) * 0.22f))
            tagPaint.textSize = fontSz
            val pNum = pageNumByRc[tile.row to tile.col]
            val tag = if (pNum != null) "${tile.label} (p.$pNum)" else "branco"
            val tw = tagPaint.measureText(tag)
            if (cw > tw + 6 && ch > fontSz + 6) {
                val midX = cellRect.centerX()
                val midY = cellRect.centerY()
                val pill = RectF(midX - tw / 2f - 3f, midY - fontSz * 0.7f, midX + tw / 2f + 3f, midY + fontSz * 0.55f)
                canvas.drawRoundRect(pill, 2f, 2f, pillBg)
                canvas.drawText(tag, midX, midY + fontSz * 0.32f, tagPaint)
            }
        }
    }
}
