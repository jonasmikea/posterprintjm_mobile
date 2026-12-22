package com.devjm.posterprintjm.engine

import com.devjm.posterprintjm.model.CropBoxPx
import com.devjm.posterprintjm.model.FitMode
import com.devjm.posterprintjm.model.LayoutPlan
import com.devjm.posterprintjm.model.PageOrientation
import com.devjm.posterprintjm.model.PosterConfig
import com.devjm.posterprintjm.model.QualityLevel
import com.devjm.posterprintjm.model.SizingMode
import com.devjm.posterprintjm.model.TileRect
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

object PosterLayoutEngine {
    const val MM_PER_INCH = 25.4
    const val EPS = 1e-6

    fun getPageSizeMm(config: PosterConfig): Pair<Double, Double> {
        val w = config.paper.widthMm
        val h = config.paper.heightMm
        return if (config.orientation == PageOrientation.LANDSCAPE) {
            max(w, h) to min(w, h)
        } else {
            min(w, h) to max(w, h)
        }
    }

    fun validateConfig(config: PosterConfig) {
        val (pageW, pageH) = getPageSizeMm(config)
        require(config.marginMm >= 0.0) { "A margem não pode ser negativa." }
        val printableW = pageW - 2.0 * config.marginMm
        val printableH = pageH - 2.0 * config.marginMm
        require(printableW >= 20.0 && printableH >= 20.0) {
            "Margem muito grande para o papel selecionado."
        }
        require(config.overlapMm >= 0.0) { "A sobreposição não pode ser negativa." }
        val maxOverlap = min(printableW, printableH) * 0.45
        require(config.overlapMm <= maxOverlap) {
            "Sobreposição muito grande (máximo: ${maxOverlap.toInt()} mm)."
        }
        if (config.sizingMode == SizingMode.DIMENSIONS) {
            require(config.targetWidthMm > 0.0 && config.targetHeightMm > 0.0) {
                "Largura e altura devem ser maiores que zero."
            }
        } else {
            require(config.targetCols in 1..50 && config.targetRows in 1..50) {
                "A quantidade de folhas deve ficar entre 1 e 50."
            }
        }
    }

    fun classifyDpi(dpi: Double): QualityLevel = when {
        dpi >= 150.0 -> QualityLevel.GOOD
        dpi >= 90.0 -> QualityLevel.MEDIUM
        else -> QualityLevel.LOW
    }

    private fun sheetsNeeded(totalMm: Double, printableMm: Double, stepMm: Double): Int {
        if (totalMm <= printableMm + EPS) return 1
        return 1 + ceil((totalMm - printableMm - EPS) / stepMm).toInt()
    }

    private fun gridSpan(count: Int, printableMm: Double, stepMm: Double): Double {
        if (count <= 1) return printableMm
        return printableMm + (count - 1) * stepMm
    }

    private fun computeCropAndPosterSize(
        imgW: Int,
        imgH: Int,
        boxWMm: Double,
        boxHMm: Double,
        fitMode: FitMode
    ): Triple<Double, Double, CropBoxPx> {
        val imgAspect = imgW.toDouble() / imgH.toDouble()
        val boxAspect = boxWMm / boxHMm

        return when (fitMode) {
            FitMode.KEEP_ASPECT -> {
                val (posterW, posterH) = if (boxAspect > imgAspect) {
                    (boxHMm * imgAspect) to boxHMm
                } else {
                    boxWMm to (boxWMm / imgAspect)
                }
                Triple(posterW, posterH, CropBoxPx(0.0, 0.0, imgW.toDouble(), imgH.toDouble()))
            }

            FitMode.CROP_FILL -> {
                val crop = if (imgAspect > boxAspect) {
                    val newW = imgH * boxAspect
                    val dx = (imgW - newW) / 2.0
                    CropBoxPx(dx, 0.0, imgW - dx, imgH.toDouble())
                } else {
                    val newH = imgW / boxAspect
                    val dy = (imgH - newH) / 2.0
                    CropBoxPx(0.0, dy, imgW.toDouble(), imgH - dy)
                }
                Triple(boxWMm, boxHMm, crop)
            }

            FitMode.STRETCH -> {
                Triple(boxWMm, boxHMm, CropBoxPx(0.0, 0.0, imgW.toDouble(), imgH.toDouble()))
            }
        }
    }

    fun computeLayout(
        imgWidthPx: Int,
        imgHeightPx: Int,
        config: PosterConfig,
        blankChecker: ((LayoutPlan, TileRect) -> Boolean)? = null
    ): LayoutPlan {
        require(imgWidthPx > 0 && imgHeightPx > 0) { "Dimensões da imagem inválidas." }
        validateConfig(config)

        val (pageW, pageH) = getPageSizeMm(config)
        val printableW = pageW - 2.0 * config.marginMm
        val printableH = pageH - 2.0 * config.marginMm
        val stepW = printableW - config.overlapMm
        val stepH = printableH - config.overlapMm

        val posterW: Double
        val posterH: Double
        val cropBox: CropBoxPx
        val cols: Int
        val rows: Int

        if (config.sizingMode == SizingMode.SHEETS) {
            val boxW = gridSpan(config.targetCols, printableW, stepW)
            val boxH = gridSpan(config.targetRows, printableH, stepH)
            val computed = computeCropAndPosterSize(imgWidthPx, imgHeightPx, boxW, boxH, config.fitMode)
            posterW = computed.first
            posterH = computed.second
            cropBox = computed.third
            if (config.fitMode == FitMode.KEEP_ASPECT) {
                cols = sheetsNeeded(posterW, printableW, stepW)
                rows = sheetsNeeded(posterH, printableH, stepH)
            } else {
                cols = config.targetCols
                rows = config.targetRows
            }
        } else {
            val computed = computeCropAndPosterSize(
                imgWidthPx,
                imgHeightPx,
                config.targetWidthMm,
                config.targetHeightMm,
                config.fitMode
            )
            posterW = computed.first
            posterH = computed.second
            cropBox = computed.third
            cols = sheetsNeeded(posterW, printableW, stepW)
            rows = sheetsNeeded(posterH, printableH, stepH)
        }

        val gridW = gridSpan(cols, printableW, stepW)
        val gridH = gridSpan(rows, printableH, stepH)

        val dpiX = cropBox.width / (posterW / MM_PER_INCH)
        val dpiY = cropBox.height / (posterH / MM_PER_INCH)
        val effectiveDpi = min(dpiX, dpiY)
        val quality = classifyDpi(effectiveDpi)

        val rawTiles = ArrayList<TileRect>(cols * rows)
        for (r in 0 until rows) {
            val gy0 = r * stepH
            val gy1 = gy0 + printableH
            for (c in 0 until cols) {
                val gx0 = c * stepW
                val gx1 = gx0 + printableW

                val px0 = max(0.0, gx0)
                val py0 = max(0.0, gy0)
                val px1 = max(px0, min(posterW, gx1))
                val py1 = max(py0, min(posterH, gy1))

                rawTiles.add(
                    TileRect(
                        row = r,
                        col = c,
                        gridXMm = gx0,
                        gridYMm = gy0,
                        posterX0Mm = px0,
                        posterY0Mm = py0,
                        posterX1Mm = px1,
                        posterY1Mm = py1,
                        offsetInPrintableXMm = px0 - gx0,
                        offsetInPrintableYMm = py0 - gy0,
                        hasLeftNeighbor = c > 0,
                        hasRightNeighbor = c < cols - 1,
                        hasTopNeighbor = r > 0,
                        hasBottomNeighbor = r < rows - 1,
                        isBlank = false
                    )
                )
            }
        }

        val preliminary = LayoutPlan(
            imageWidthPx = imgWidthPx,
            imageHeightPx = imgHeightPx,
            cropBoxPx = cropBox,
            pageWidthMm = pageW,
            pageHeightMm = pageH,
            printableWidthMm = printableW,
            printableHeightMm = printableH,
            marginMm = config.marginMm,
            overlapMm = config.overlapMm,
            stepWidthMm = stepW,
            stepHeightMm = stepH,
            posterWidthMm = posterW,
            posterHeightMm = posterH,
            cols = cols,
            rows = rows,
            gridWidthMm = gridW,
            gridHeightMm = gridH,
            effectiveDpi = effectiveDpi,
            qualityLevel = quality,
            tiles = rawTiles
        )

        if (config.skipBlankPages && blankChecker != null) {
            val checked = rawTiles.map { tile ->
                if (blankChecker(preliminary, tile)) tile.copy(isBlank = true) else tile
            }
            return preliminary.copy(tiles = checked)
        }
        return preliminary
    }
}
