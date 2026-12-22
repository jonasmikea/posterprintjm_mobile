package com.devjm.posterprintjm.model

enum class PaperFormat(val label: String, val widthMm: Double, val heightMm: Double) {
    A4("A4", 210.0, 297.0),
    A3("A3", 297.0, 420.0),
    LETTER("Carta", 215.9, 279.4),
    LEGAL("Ofício", 215.9, 355.6)
}

enum class PageOrientation(val label: String) {
    PORTRAIT("Vertical"),
    LANDSCAPE("Horizontal")
}

enum class SizingMode(val label: String) {
    DIMENSIONS("Por Medidas"),
    SHEETS("Por Folhas")
}

enum class DimensionUnit(val label: String) {
    CM("cm"),
    M("m")
}

enum class FitMode(val label: String) {
    KEEP_ASPECT("Manter proporção"),
    CROP_FILL("Recortar / Preencher"),
    STRETCH("Esticar")
}

enum class QualityLevel(val label: String) {
    GOOD("Excelente"),
    MEDIUM("Aceitável"),
    LOW("Baixa")
}

data class CropBoxPx(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double
) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top
}

data class PosterConfig(
    val paper: PaperFormat = PaperFormat.A4,
    val orientation: PageOrientation = PageOrientation.PORTRAIT,
    val sizingMode: SizingMode = SizingMode.DIMENSIONS,
    val unit: DimensionUnit = DimensionUnit.CM,
    val targetWidthMm: Double = 1000.0,
    val targetHeightMm: Double = 1800.0,
    val targetCols: Int = 4,
    val targetRows: Int = 5,
    val fitMode: FitMode = FitMode.KEEP_ASPECT,
    val marginMm: Double = 10.0,
    val overlapMm: Double = 10.0,
    val drawCutMarks: Boolean = true,
    val drawLabels: Boolean = true,
    val includeAssemblyMap: Boolean = true,
    val skipBlankPages: Boolean = false
)

data class TileRect(
    val row: Int,
    val col: Int,
    val gridXMm: Double,
    val gridYMm: Double,
    val posterX0Mm: Double,
    val posterY0Mm: Double,
    val posterX1Mm: Double,
    val posterY1Mm: Double,
    val offsetInPrintableXMm: Double,
    val offsetInPrintableYMm: Double,
    val hasLeftNeighbor: Boolean,
    val hasRightNeighbor: Boolean,
    val hasTopNeighbor: Boolean,
    val hasBottomNeighbor: Boolean,
    val isBlank: Boolean = false
) {
    val label: String get() = "L${row + 1} · C${col + 1}"
    val contentWidthMm: Double get() = maxOf(0.0, posterX1Mm - posterX0Mm)
    val contentHeightMm: Double get() = maxOf(0.0, posterY1Mm - posterY0Mm)
}

data class LayoutPlan(
    val imageWidthPx: Int,
    val imageHeightPx: Int,
    val cropBoxPx: CropBoxPx,
    val pageWidthMm: Double,
    val pageHeightMm: Double,
    val printableWidthMm: Double,
    val printableHeightMm: Double,
    val marginMm: Double,
    val overlapMm: Double,
    val stepWidthMm: Double,
    val stepHeightMm: Double,
    val posterWidthMm: Double,
    val posterHeightMm: Double,
    val cols: Int,
    val rows: Int,
    val gridWidthMm: Double,
    val gridHeightMm: Double,
    val effectiveDpi: Double,
    val qualityLevel: QualityLevel,
    val tiles: List<TileRect>
) {
    val totalTiles: Int get() = tiles.size
    val blankTiles: Int get() = tiles.count { it.isBlank }
    val printableTiles: List<TileRect> get() = tiles.filter { !it.isBlank }
}
