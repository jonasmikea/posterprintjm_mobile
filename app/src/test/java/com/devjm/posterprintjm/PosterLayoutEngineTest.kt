package com.devjm.posterprintjm

import com.devjm.posterprintjm.engine.PosterLayoutEngine
import com.devjm.posterprintjm.model.FitMode
import com.devjm.posterprintjm.model.PageOrientation
import com.devjm.posterprintjm.model.PaperFormat
import com.devjm.posterprintjm.model.PosterConfig
import com.devjm.posterprintjm.model.QualityLevel
import com.devjm.posterprintjm.model.SizingMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PosterLayoutEngineTest {

    @Test
    fun dimensions1mBy180cmA4PortraitWithOverlap() {
        val cfg = PosterConfig(
            paper = PaperFormat.A4,
            orientation = PageOrientation.PORTRAIT,
            sizingMode = SizingMode.DIMENSIONS,
            targetWidthMm = 1000.0,
            targetHeightMm = 1800.0,
            fitMode = FitMode.CROP_FILL,
            marginMm = 10.0,
            overlapMm = 10.0
        )
        val plan = PosterLayoutEngine.computeLayout(3000, 4000, cfg)
        assertEquals(1000.0, plan.posterWidthMm, 0.01)
        assertEquals(1800.0, plan.posterHeightMm, 0.01)
        assertEquals(6, plan.cols)
        assertEquals(7, plan.rows)
        assertEquals(42, plan.totalTiles)
        assertEquals(10.0, plan.tiles[0].posterX1Mm - plan.tiles[1].posterX0Mm, 0.01)
    }

    @Test
    fun sheets4x5PortraitAndLandscape() {
        val portrait = PosterLayoutEngine.computeLayout(
            2000,
            2000,
            PosterConfig(
                paper = PaperFormat.A4,
                orientation = PageOrientation.PORTRAIT,
                sizingMode = SizingMode.SHEETS,
                targetCols = 4,
                targetRows = 5,
                fitMode = FitMode.STRETCH,
                marginMm = 10.0,
                overlapMm = 10.0
            )
        )
        assertEquals(4, portrait.cols)
        assertEquals(5, portrait.rows)
        assertEquals(730.0, portrait.posterWidthMm, 0.01)
        assertEquals(1345.0, portrait.posterHeightMm, 0.01)

        val landscape = PosterLayoutEngine.computeLayout(
            2000,
            2000,
            PosterConfig(
                paper = PaperFormat.A4,
                orientation = PageOrientation.LANDSCAPE,
                sizingMode = SizingMode.SHEETS,
                targetCols = 4,
                targetRows = 5,
                fitMode = FitMode.STRETCH,
                marginMm = 10.0,
                overlapMm = 10.0
            )
        )
        assertEquals(297.0, landscape.pageWidthMm, 0.01)
        assertEquals(210.0, landscape.pageHeightMm, 0.01)
        assertEquals(1078.0, landscape.posterWidthMm, 0.01)
    }

    @Test
    fun keepAspectRatioPreservesProportions() {
        val plan = PosterLayoutEngine.computeLayout(
            2000,
            1000,
            PosterConfig(
                sizingMode = SizingMode.DIMENSIONS,
                targetWidthMm = 1000.0,
                targetHeightMm = 1000.0,
                fitMode = FitMode.KEEP_ASPECT
            )
        )
        assertEquals(1000.0, plan.posterWidthMm, 0.01)
        assertEquals(500.0, plan.posterHeightMm, 0.01)
    }

    @Test
    fun dpiClassificationThresholds() {
        assertEquals(QualityLevel.GOOD, PosterLayoutEngine.classifyDpi(180.0))
        assertEquals(QualityLevel.MEDIUM, PosterLayoutEngine.classifyDpi(110.0))
        assertEquals(QualityLevel.LOW, PosterLayoutEngine.classifyDpi(60.0))
    }

    @Test
    fun skipBlankPagesMarksEmptyTiles() {
        val plan = PosterLayoutEngine.computeLayout(
            1000,
            1000,
            PosterConfig(
                sizingMode = SizingMode.SHEETS,
                targetCols = 2,
                targetRows = 2,
                fitMode = FitMode.STRETCH,
                skipBlankPages = true
            ),
            blankChecker = { _, tile -> tile.row == 1 }
        )
        assertEquals(4, plan.totalTiles)
        assertEquals(2, plan.blankTiles)
        assertEquals(2, plan.printableTiles.size)
    }
}
