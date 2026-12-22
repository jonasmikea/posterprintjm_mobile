package com.devjm.posterprintjm.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.devjm.posterprintjm.BuildConfig
import com.devjm.posterprintjm.engine.PosterLayoutEngine
import com.devjm.posterprintjm.model.DimensionUnit
import com.devjm.posterprintjm.model.FitMode
import com.devjm.posterprintjm.model.LayoutPlan
import com.devjm.posterprintjm.model.PageOrientation
import com.devjm.posterprintjm.model.PaperFormat
import com.devjm.posterprintjm.model.PosterConfig
import com.devjm.posterprintjm.model.QualityLevel
import com.devjm.posterprintjm.model.SizingMode
import com.devjm.posterprintjm.pdf.ExportResult
import com.devjm.posterprintjm.pdf.PosterPdfExporter
import com.devjm.posterprintjm.updater.AppUpdater
import com.devjm.posterprintjm.updater.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private val BgApp = Color(0xFFF3F7FD)
private val BgCard = Color(0xFFFFFFFF)
private val BgInput = Color(0xFFF7F9FD)
private val BorderSubtle = Color(0xFFDCE5F2)
private val TextNavy = Color(0xFF1A2057)
private val TextBody = Color(0xFF334155)
private val TextMuted = Color(0xFF475569)
private val BluePrimary = Color(0xFF0273D4)
private val BlueBright = Color(0xFF0B95F8)
private val PurpleEnd = Color(0xFF635BFF)
private val SoftBlue = Color(0xFFEAF3FF)
private val GreenOk = Color(0xFF166534)
private val AmberWarn = Color(0xFFB45309)
private val RedLow = Color(0xFFDC2626)

private fun parseDoublePt(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()

private fun fmtBr(value: Double, decimals: Int = 1): String =
    String.format(Locale.US, "%.${decimals}f", value).replace('.', ',')

@Composable
fun PosterPrintScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loadedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageName by remember { mutableStateOf("poster") }

    var sizingMode by remember { mutableStateOf(SizingMode.DIMENSIONS) }
    var unit by remember { mutableStateOf(DimensionUnit.CM) }
    var widthText by remember { mutableStateOf("100,0") }
    var heightText by remember { mutableStateOf("180,0") }
    var targetCols by remember { mutableIntStateOf(4) }
    var targetRows by remember { mutableIntStateOf(5) }

    var keepAspect by remember { mutableStateOf(true) }
    var unlockedFit by remember { mutableStateOf(FitMode.CROP_FILL) }
    var paper by remember { mutableStateOf(PaperFormat.A4) }
    var orientation by remember { mutableStateOf(PageOrientation.PORTRAIT) }

    var advancedOpen by remember { mutableStateOf(false) }
    var marginText by remember { mutableStateOf("10") }
    var overlapText by remember { mutableStateOf("10") }
    var drawCutMarks by remember { mutableStateOf(true) }
    var drawLabels by remember { mutableStateOf(true) }
    var includeAssemblyMap by remember { mutableStateOf(true) }
    var skipBlankPages by remember { mutableStateOf(false) }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf(0f) }
    var exportStatus by remember { mutableStateOf("") }
    var exportResult by remember { mutableStateOf<ExportResult?>(null) }

    var checkingUpdates by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf(0f) }

    val fitMode = if (keepAspect) FitMode.KEEP_ASPECT else unlockedFit

    // Checagem automática silenciosa ao abrir
    LaunchedEffect(Unit) {
        val found = withContext(Dispatchers.IO) { AppUpdater.checkForUpdates() }
        if (found != null) availableUpdate = found
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val bmp = withContext(Dispatchers.IO) {
                        PosterPdfExporter.loadBitmapFromUri(context, uri)
                    }
                    loadedBitmap = bmp
                    imageName = uri.lastPathSegment?.substringAfterLast('/') ?: "poster"
                    if (keepAspect) {
                        val w = parseDoublePt(widthText)
                        if (w != null && w > 0) {
                            val aspect = bmp.width.toDouble() / bmp.height.toDouble()
                            val dec = if (unit == DimensionUnit.M) 2 else 1
                            heightText = fmtBr(w / aspect, dec)
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Erro ao abrir imagem: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Calcula layout atual em tempo real
    val layoutResult: Pair<LayoutPlan?, String?> = remember(
        loadedBitmap,
        sizingMode,
        unit,
        widthText,
        heightText,
        targetCols,
        targetRows,
        fitMode,
        paper,
        orientation,
        marginText,
        overlapText,
        drawCutMarks,
        drawLabels,
        includeAssemblyMap,
        skipBlankPages
    ) {
        val bmp = loadedBitmap ?: return@remember (null to null)
        try {
            val factor = if (unit == DimensionUnit.M) 1000.0 else 10.0
            val wVal = parseDoublePt(widthText)
            val hVal = parseDoublePt(heightText)
            val margin = parseDoublePt(marginText) ?: return@remember (null to "Informe a margem em mm.")
            val overlap = parseDoublePt(overlapText) ?: return@remember (null to "Informe a sobreposição em mm.")

            val targetWMm = if (sizingMode == SizingMode.DIMENSIONS) {
                if (wVal == null || wVal <= 0) return@remember (null to "Informe uma largura válida.")
                wVal * factor
            } else {
                (wVal ?: 100.0) * factor
            }
            val targetHMm = if (sizingMode == SizingMode.DIMENSIONS) {
                if (hVal == null || hVal <= 0) return@remember (null to "Informe uma altura válida.")
                hVal * factor
            } else {
                (hVal ?: 180.0) * factor
            }

            val cfg = PosterConfig(
                paper = paper,
                orientation = orientation,
                sizingMode = sizingMode,
                unit = unit,
                targetWidthMm = targetWMm,
                targetHeightMm = targetHMm,
                targetCols = targetCols,
                targetRows = targetRows,
                fitMode = fitMode,
                marginMm = margin,
                overlapMm = overlap,
                drawCutMarks = drawCutMarks,
                drawLabels = drawLabels,
                includeAssemblyMap = includeAssemblyMap,
                skipBlankPages = skipBlankPages
            )
            val plan = PosterLayoutEngine.computeLayout(
                bmp.width,
                bmp.height,
                cfg,
                blankChecker = if (skipBlankPages) { p, t -> PosterPdfExporter.isTileBlank(bmp, p, t) } else null
            )
            if (plan.totalTiles > 300) {
                null to "O tamanho gera ${plan.totalTiles} folhas (limite mobile: 300)."
            } else {
                plan to null
            }
        } catch (e: Exception) {
            null to (e.message ?: "Configuração inválida.")
        }
    }

    val plan = layoutResult.first
    val validationError = layoutResult.second

    Scaffold(
        containerColor = BgApp,
        bottomBar = {
            Surface(
                color = BgCard,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    if (!validationError.isNullOrBlank()) {
                        Text(
                            text = validationError,
                            color = RedLow,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    if (isExporting || downloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { if (isExporting) exportProgress else updateProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = BluePrimary,
                            trackColor = SoftBlue
                        )
                        Text(
                            text = if (isExporting) exportStatus else "Baixando atualização...",
                            color = TextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                        )
                    }

                    val canExport = loadedBitmap != null && plan != null && !isExporting && !downloadingUpdate
                    GradientPillActionButton(
                        text = if (isExporting) "Gerando PDF..." else "Gerar PDF do Pôster",
                        enabled = canExport,
                        onClick = {
                            val bmp = loadedBitmap ?: return@GradientPillActionButton
                            val curPlan = plan ?: return@GradientPillActionButton
                            val factor = if (unit == DimensionUnit.M) 1000.0 else 10.0
                            val cfg = PosterConfig(
                                paper = paper,
                                orientation = orientation,
                                sizingMode = sizingMode,
                                unit = unit,
                                targetWidthMm = (parseDoublePt(widthText) ?: 100.0) * factor,
                                targetHeightMm = (parseDoublePt(heightText) ?: 180.0) * factor,
                                targetCols = targetCols,
                                targetRows = targetRows,
                                fitMode = fitMode,
                                marginMm = parseDoublePt(marginText) ?: 10.0,
                                overlapMm = parseDoublePt(overlapText) ?: 10.0,
                                drawCutMarks = drawCutMarks,
                                drawLabels = drawLabels,
                                includeAssemblyMap = includeAssemblyMap,
                                skipBlankPages = skipBlankPages
                            )
                            isExporting = true
                            exportProgress = 0f
                            exportStatus = "Preparando páginas..."
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        PosterPdfExporter.exportPosterPdf(
                                            context = context,
                                            bitmap = bmp,
                                            plan = curPlan,
                                            config = cfg,
                                            fileBaseName = imageName
                                        ) { done, total, msg ->
                                            exportProgress = done.toFloat() / total.coerceAtLeast(1)
                                            exportStatus = msg
                                        }
                                    }
                                    exportResult = result
                                } catch (e: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Erro ao gerar PDF: ${e.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } finally {
                                    isExporting = false
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cabeçalho
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "PosterPrintJM",
                        color = TextNavy,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SoftBlue)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = BluePrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (checkingUpdates) return@OutlinedButton
                        checkingUpdates = true
                        scope.launch {
                            val found = withContext(Dispatchers.IO) { AppUpdater.checkForUpdates() }
                            checkingUpdates = false
                            if (found != null) {
                                availableUpdate = found
                            } else {
                                Toast.makeText(
                                    context,
                                    "Você já está na versão mais recente (v${BuildConfig.VERSION_NAME}).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, BorderSubtle),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = BgCard,
                        contentColor = TextNavy
                    )
                ) {
                    Text(
                        text = if (checkingUpdates) "Checando..." else "Atualizar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Card principal branco (igual ao estilo da foto!)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = BgCard,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Preview da imagem com grade de corte (toque para escolher imagem)
                    PosterPreviewBox(
                        bitmap = loadedBitmap,
                        plan = plan,
                        skipBlankPages = skipBlankPages,
                        onPickImage = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    // Resumo rápido (Tamanho · Folhas · DPI)
                    if (plan != null) {
                        val toPrint = if (skipBlankPages) plan.printableTiles.size else plan.totalTiles
                        val dpiColor = when (plan.qualityLevel) {
                            QualityLevel.GOOD -> GreenOk
                            QualityLevel.MEDIUM -> AmberWarn
                            QualityLevel.LOW -> RedLow
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgInput)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("TAMANHO FINAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                Text(
                                    "${fmtBr(plan.posterWidthMm / 10.0)} × ${fmtBr(plan.posterHeightMm / 10.0)} cm",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextNavy
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("FOLHAS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                Text(
                                    "$toPrint (${plan.cols}×${plan.rows})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TextNavy
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("QUALIDADE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                Text(
                                    "${plan.effectiveDpi.roundToInt()} DPI",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = dpiColor
                                )
                            }
                        }
                    }

                    // Abas em pílula: Por Medidas | Por Folhas
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgInput)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PillTabButton(
                            text = "Por Medidas",
                            selected = sizingMode == SizingMode.DIMENSIONS,
                            modifier = Modifier.weight(1f),
                            onClick = { sizingMode = SizingMode.DIMENSIONS }
                        )
                        PillTabButton(
                            text = "Por Folhas",
                            selected = sizingMode == SizingMode.SHEETS,
                            modifier = Modifier.weight(1f),
                            onClick = { sizingMode = SizingMode.SHEETS }
                        )
                    }

                    // Campos de tamanho
                    if (sizingMode == SizingMode.DIMENSIONS) {
                        DimensionInputRow(
                            label = "Largura",
                            value = widthText,
                            unit = unit,
                            onValueChange = { newText ->
                                widthText = newText
                                val bmp = loadedBitmap
                                val w = parseDoublePt(newText)
                                if (keepAspect && bmp != null && w != null && w > 0) {
                                    val aspect = bmp.width.toDouble() / bmp.height.toDouble()
                                    heightText = fmtBr(w / aspect, if (unit == DimensionUnit.M) 2 else 1)
                                }
                            },
                            onUnitChange = { newUnit ->
                                if (newUnit != unit) {
                                    val w = parseDoublePt(widthText)
                                    val h = parseDoublePt(heightText)
                                    if (newUnit == DimensionUnit.M) {
                                        if (w != null) widthText = fmtBr(w / 100.0, 2)
                                        if (h != null) heightText = fmtBr(h / 100.0, 2)
                                    } else {
                                        if (w != null) widthText = fmtBr(w * 100.0, 1)
                                        if (h != null) heightText = fmtBr(h * 100.0, 1)
                                    }
                                    unit = newUnit
                                }
                            }
                        )

                        DimensionInputRow(
                            label = "Altura",
                            value = heightText,
                            unit = unit,
                            onValueChange = { newText ->
                                heightText = newText
                                val bmp = loadedBitmap
                                val h = parseDoublePt(newText)
                                if (keepAspect && bmp != null && h != null && h > 0) {
                                    val aspect = bmp.width.toDouble() / bmp.height.toDouble()
                                    widthText = fmtBr(h * aspect, if (unit == DimensionUnit.M) 2 else 1)
                                }
                            },
                            onUnitChange = { newUnit ->
                                if (newUnit != unit) {
                                    val w = parseDoublePt(widthText)
                                    val h = parseDoublePt(heightText)
                                    if (newUnit == DimensionUnit.M) {
                                        if (w != null) widthText = fmtBr(w / 100.0, 2)
                                        if (h != null) heightText = fmtBr(h / 100.0, 2)
                                    } else {
                                        if (w != null) widthText = fmtBr(w * 100.0, 1)
                                        if (h != null) heightText = fmtBr(h * 100.0, 1)
                                    }
                                    unit = newUnit
                                }
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SheetStepper(
                                label = "Colunas (largura)",
                                value = targetCols,
                                onChange = { targetCols = it.coerceIn(1, 50) },
                                modifier = Modifier.weight(1f)
                            )
                            SheetStepper(
                                label = "Linhas (altura)",
                                value = targetRows,
                                onChange = { targetRows = it.coerceIn(1, 50) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Switch Manter proporção
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Manter proporção",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextNavy
                        )
                        Switch(
                            checked = keepAspect,
                            onCheckedChange = { checked ->
                                keepAspect = checked
                                val bmp = loadedBitmap
                                val w = parseDoublePt(widthText)
                                if (checked && bmp != null && w != null && w > 0) {
                                    val aspect = bmp.width.toDouble() / bmp.height.toDouble()
                                    heightText = fmtBr(w / aspect, if (unit == DimensionUnit.M) 2 else 1)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = BlueBright,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFFCBD5E1)
                            )
                        )
                    }

                    AnimatedVisibility(visible = !keepAspect) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgInput)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PillTabButton(
                                text = "Recortar / Preencher",
                                selected = unlockedFit == FitMode.CROP_FILL,
                                modifier = Modifier.weight(1f),
                                onClick = { unlockedFit = FitMode.CROP_FILL }
                            )
                            PillTabButton(
                                text = "Esticar",
                                selected = unlockedFit == FitMode.STRETCH,
                                modifier = Modifier.weight(1f),
                                onClick = { unlockedFit = FitMode.STRETCH }
                            )
                        }
                    }

                    // Papel e Orientação
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(0.9f)) {
                            Text(
                                "Papel",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextNavy,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                            PaperSelector(selected = paper, onSelect = { paper = it })
                        }
                        Column(modifier = Modifier.weight(1.1f)) {
                            Text(
                                "Orientação",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextNavy,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BgInput)
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PillTabButton(
                                    text = "Vertical",
                                    selected = orientation == PageOrientation.PORTRAIT,
                                    modifier = Modifier.weight(1f),
                                    onClick = { orientation = PageOrientation.PORTRAIT }
                                )
                                PillTabButton(
                                    text = "Horizontal",
                                    selected = orientation == PageOrientation.LANDSCAPE,
                                    modifier = Modifier.weight(1f),
                                    onClick = { orientation = PageOrientation.LANDSCAPE }
                                )
                            }
                        }
                    }

                    // Gaveta expansível: Opções avançadas
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgInput)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { advancedOpen = !advancedOpen }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Opções avançadas (corte e colagem)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextBody
                        )
                        Text(
                            text = if (advancedOpen) "▴" else "▾",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextNavy
                        )
                    }

                    AnimatedVisibility(visible = advancedOpen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgInput)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = marginText,
                                    onValueChange = { marginText = it },
                                    label = { Text("Margem (mm)", fontSize = 12.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = BgCard,
                                        unfocusedContainerColor = BgCard,
                                        focusedBorderColor = BluePrimary,
                                        unfocusedBorderColor = BorderSubtle
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = overlapText,
                                    onValueChange = { overlapText = it },
                                    label = { Text("Sobreposição (mm)", fontSize = 12.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = BgCard,
                                        unfocusedContainerColor = BgCard,
                                        focusedBorderColor = BluePrimary,
                                        unfocusedBorderColor = BorderSubtle
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            CheckRow("Marcas de corte e guias de sobreposição", drawCutMarks) { drawCutMarks = it }
                            CheckRow("Numeração das folhas (L1 · C2)", drawLabels) { drawLabels = it }
                            CheckRow("Incluir mapa de montagem (1ª página)", includeAssemblyMap) { includeAssemblyMap = it }
                            CheckRow("Ignorar páginas totalmente em branco", skipBlankPages) { skipBlankPages = it }
                        }
                    }
                }
            }

            // Dica de impressão
            Text(
                text = "Dica: ao imprimir o PDF, escolha 'Tamanho Real' / 'Escala 100%' para manter as medidas exatas.",
                fontSize = 12.sp,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }

    // Diálogo de PDF gerado com sucesso
    exportResult?.let { result ->
        AlertDialog(
            onDismissRequest = { exportResult = null },
            containerColor = BgCard,
            title = { Text("PDF gerado com sucesso!", color = TextNavy, fontWeight = FontWeight.Bold) },
            text = {
                val loc = if (result.savedToDownloads) {
                    "Salvo em Downloads/PosterPrintJM/${result.displayName}"
                } else {
                    "Arquivo pronto: ${result.displayName}"
                }
                Text(
                    "${result.pagesWritten} página(s) prontas para imprimir.\n\n$loc\n\n" +
                        "Lembrete: imprima em 'Tamanho Real' / 'Escala 100%'.",
                    color = TextBody
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            result.shareFile
                        )
                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/pdf")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(Intent.createChooser(openIntent, "Abrir PDF")) }
                        exportResult = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) { Text("Abrir PDF") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                result.shareFile
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Compartilhar PDF"))
                            }
                            exportResult = null
                        }
                    ) { Text("Compartilhar", color = BluePrimary) }
                    TextButton(onClick = { exportResult = null }) {
                        Text("Fechar", color = TextMuted)
                    }
                }
            }
        )
    }

    // Diálogo de nova atualização disponível
    availableUpdate?.let { info ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            containerColor = BgCard,
            title = {
                Text(
                    "Nova versão disponível — v${info.versionName}",
                    color = TextNavy,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val notesBlock = if (info.notes.isNotBlank()) "\n\nNovidades:\n${info.notes}" else ""
                Text(
                    "Versão atual: v${BuildConfig.VERSION_NAME} → Nova: v${info.versionName}$notesBlock\n\n" +
                        "Deseja baixar e instalar agora?",
                    color = TextBody
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetInfo = info
                        availableUpdate = null
                        downloadingUpdate = true
                        updateProgress = 0f
                        scope.launch {
                            try {
                                val apkFile = withContext(Dispatchers.IO) {
                                    AppUpdater.downloadApk(context, targetInfo) { p -> updateProgress = p }
                                }
                                context.startActivity(AppUpdater.buildInstallIntent(context, apkFile))
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Falha na atualização: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            } finally {
                                downloadingUpdate = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary)
                ) { Text("Atualizar agora") }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Depois", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun PosterPreviewBox(
    bitmap: Bitmap?,
    plan: LayoutPlan?,
    skipBlankPages: Boolean,
    onPickImage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(BgInput)
            .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
            .clickable { onPickImage() },
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null || plan == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SoftBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🖼", fontSize = 22.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Toque para escolher uma imagem",
                    color = TextNavy,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "PNG, JPG, WEBP • Veja a grade de corte em tempo real",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                val scale = min(
                    size.width / plan.gridWidthMm.toFloat(),
                    size.height / plan.gridHeightMm.toFloat()
                )
                val gridW = plan.gridWidthMm.toFloat() * scale
                val gridH = plan.gridHeightMm.toFloat() * scale
                val ox = (size.width - gridW) / 2f
                val oy = (size.height - gridH) / 2f

                // Fundo branco da grade
                drawRect(
                    color = Color.White,
                    topLeft = Offset(ox, oy),
                    size = Size(gridW, gridH)
                )

                val posterW = (plan.posterWidthMm.toFloat() * scale).roundToInt().coerceAtLeast(1)
                val posterH = (plan.posterHeightMm.toFloat() * scale).roundToInt().coerceAtLeast(1)

                drawImage(
                    image = imageBitmap,
                    srcOffset = IntOffset(
                        plan.cropBoxPx.left.roundToInt(),
                        plan.cropBoxPx.top.roundToInt()
                    ),
                    srcSize = IntSize(
                        plan.cropBoxPx.width.roundToInt().coerceAtLeast(1),
                        plan.cropBoxPx.height.roundToInt().coerceAtLeast(1)
                    ),
                    dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                    dstSize = IntSize(posterW, posterH)
                )

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (tile in plan.tiles) {
                    val tx = ox + tile.gridXMm.toFloat() * scale
                    val ty = oy + tile.gridYMm.toFloat() * scale
                    val tw = (if (tile.col == plan.cols - 1) plan.printableWidthMm else plan.stepWidthMm).toFloat() * scale
                    val th = (if (tile.row == plan.rows - 1) plan.printableHeightMm else plan.stepHeightMm).toFloat() * scale

                    if (tile.isBlank && skipBlankPages) {
                        drawRect(
                            color = Color(0xAACBD5E1),
                            topLeft = Offset(tx, ty),
                            size = Size(tw, th)
                        )
                    }
                    drawRect(
                        color = BlueBright,
                        topLeft = Offset(tx, ty),
                        size = Size(tw, th),
                        style = Stroke(width = 2f)
                    )
                    if (plan.overlapMm > 0.1) {
                        val ov = plan.overlapMm.toFloat() * scale
                        if (tile.hasRightNeighbor && ov >= 2f) {
                            drawLine(
                                color = Color(0xFFF59E0B),
                                start = Offset(tx + tw + ov, ty),
                                end = Offset(tx + tw + ov, ty + th),
                                strokeWidth = 1.5f,
                                pathEffect = dashEffect
                            )
                        }
                        if (tile.hasBottomNeighbor && ov >= 2f) {
                            drawLine(
                                color = Color(0xFFF59E0B),
                                start = Offset(tx, ty + th + ov),
                                end = Offset(tx + tw, ty + th + ov),
                                strokeWidth = 1.5f,
                                pathEffect = dashEffect
                            )
                        }
                    }
                }

                // Contorno verde do pôster exato
                drawRect(
                    color = Color(0xFF16A34A),
                    topLeft = Offset(ox, oy),
                    size = Size(posterW.toFloat(), posterH.toFloat()),
                    style = Stroke(width = 3f)
                )
            }

            // Badge discreto "Trocar" no canto inferior direito
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xE6FFFFFF))
                    .border(1.dp, BorderSubtle, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Trocar imagem", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextNavy)
            }
        }
    }
}

@Composable
private fun PillTabButton(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) BlueBright else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else TextNavy,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun DimensionInputRow(
    label: String,
    value: String,
    unit: DimensionUnit,
    onValueChange: (String) -> Unit,
    onUnitChange: (DimensionUnit) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextNavy)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BgInput,
                    unfocusedContainerColor = BgInput,
                    focusedBorderColor = BluePrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextNavy,
                    unfocusedTextColor = TextNavy
                ),
                modifier = Modifier.weight(1f)
            )
            Box {
                Row(
                    modifier = Modifier
                        .width(82.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgInput)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { expanded = true }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(unit.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextNavy)
                    Text("▾", fontSize = 13.sp, color = TextMuted)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DimensionUnit.entries.forEach { u ->
                        DropdownMenuItem(
                            text = { Text(u.label, fontWeight = FontWeight.Bold, color = TextNavy) },
                            onClick = {
                                expanded = false
                                onUnitChange(u)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetStepper(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextNavy)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgInput)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(BgCard)
                    .clickable { onChange(value - 1) },
                contentAlignment = Alignment.Center
            ) { Text("−", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextNavy) }

            Text("$value", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TextNavy)

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(BgCard)
                    .clickable { onChange(value + 1) },
                contentAlignment = Alignment.Center
            ) { Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextNavy) }
        }
    }
}

@Composable
private fun PaperSelector(selected: PaperFormat, onSelect: (PaperFormat) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgInput)
                .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                .clickable { expanded = true }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(selected.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextNavy)
            Text("▾", fontSize = 13.sp, color = TextMuted)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PaperFormat.entries.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.label, fontWeight = FontWeight.Bold, color = TextNavy) },
                    onClick = {
                        expanded = false
                        onSelect(p)
                    }
                )
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = BluePrimary)
        )
        Text(label, fontSize = 13.sp, color = TextBody)
    }
}

@Composable
private fun GradientPillActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(BlueBright, PurpleEnd))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFB6CCE8), Color(0xFFC5CBE8)))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(brush)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}
