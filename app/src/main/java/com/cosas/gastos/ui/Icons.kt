package com.cosas.gastos.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Íconos de línea al estilo Lucide: lienzo de 24x24, trazo de 2, puntas y uniones redondeadas.
 * El color lo pone quien los usa (tint).
 */
private fun lineIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

object LineIcons {
    // Interfaz
    val Plus = lineIcon("plus", "M12 5v14", "M5 12h14")
    val Close = lineIcon("x", "M18 6 6 18", "M6 6l12 12")
    val Check = lineIcon("check", "M20 6 9 17l-5-5")
    val Sun = lineIcon(
        "sun", circle(12f, 12f, 4f),
        "M12 2v2", "M12 20v2", "M4.93 4.93l1.41 1.41", "M17.66 17.66l1.41 1.41",
        "M2 12h2", "M20 12h2", "M6.34 17.66l-1.41 1.41", "M19.07 4.93l-1.41 1.41",
    )
    val Moon = lineIcon("moon", "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z")
    val Bell = lineIcon(
        "bell",
        "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9",
        "M10.3 21a1.94 1.94 0 0 0 3.4 0",
    )
    val CreditCard = lineIcon(
        "credit-card",
        "M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M2 10h20", "M6 15h4",
    )
    val Pencil = lineIcon("pencil", "M17 3a2.85 2.85 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5z", "M15 5l4 4")
    val Trash = lineIcon(
        "trash", "M3 6h18",
        "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
        "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
    )
    val Wallet = lineIcon(
        "wallet",
        "M19 7V5a2 2 0 0 0-2-2H5a2 2 0 0 0 0 4h14a2 2 0 0 1 2 2v3",
        "M3 5v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-3",
        "M21 12h-4a2 2 0 0 0 0 4h4z",
    )
    val Receipt = lineIcon(
        "receipt",
        "M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1z",
        "M8 8h8", "M8 12h8", "M8 16h5",
    )
    val Note = lineIcon("note", "M4 6h16", "M4 12h16", "M4 18h10")
    val PieChart = lineIcon("pie-chart", "M21.21 15.89A10 10 0 1 1 8 2.83", "M22 12A10 10 0 0 0 12 2v10z")
    val BarChart = lineIcon("bar-chart", "M3 3v18h18", "M18 17V9", "M13 17V5", "M8 17v-3")
    val ListIcon = lineIcon(
        "list", "M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01",
    )
    val Sliders = lineIcon(
        "sliders", "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3",
        "M14 2v4", "M8 10v4", "M16 18v4",
    )
    val Database = lineIcon(
        "database", "M3 5a9 3 0 1 0 18 0a9 3 0 1 0-18 0",
        "M3 5v14a9 3 0 0 0 18 0V5", "M3 12a9 3 0 0 0 18 0",
    )
    val Sheet = lineIcon(
        "file-spreadsheet",
        "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z", "M14 2v6h6",
        "M8 13h8", "M8 17h8", "M12 13v8",
    )
    val Download = lineIcon("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M7 10l5 5 5-5", "M12 15V3")
    val Upload = lineIcon("upload", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "M17 8l-5-5-5 5", "M12 3v12")
    val Folder = lineIcon(
        "folder",
        "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2z",
    )
    val Search = lineIcon("search", circle(11f, 11f, 8f), "M21 21l-4.3-4.3")
    val Gauge = lineIcon("gauge", "M12 14l4-4", "M3.34 19a10 10 0 1 1 17.32 0")
    val Repeat = lineIcon(
        "repeat", "M17 2l4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14",
        "M7 22l-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3",
    )
    val ChevronLeft = lineIcon("chevron-left", "M15 18l-6-6 6-6")
    val ChevronRight = lineIcon("chevron-right", "M9 18l6-6-6-6")

    // Categorías
    val Utensils = lineIcon(
        "utensils",
        "M3 2v7a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2V2", "M7 2v20",
        "M21 15V2a5 5 0 0 0-5 5v6a2 2 0 0 0 2 2h3z", "M21 15v7",
    )
    val Car = lineIcon(
        "car",
        "M5 17H3v-5l2.5-5h13L21 12v5h-2", "M9 17h6", "M3 12h18",
        circle(7f, 17f, 2f), circle(17f, 17f, 2f),
    )
    val Cart = lineIcon(
        "shopping-cart",
        circle(8f, 21f, 1f), circle(19f, 21f, 1f),
        "M2 2h2.5l2.7 12.4a2 2 0 0 0 2 1.6h7.7a2 2 0 0 0 2-1.6L20.5 7H5.1",
    )
    val House = lineIcon(
        "house",
        "M3 10l9-7 9 7v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", "M9 22V12h6v10",
    )
    val Zap = lineIcon("zap", "M13 2 3 14h9l-1 8 10-12h-9l1-8z")
    val Gamepad = lineIcon(
        "gamepad",
        "M6 6h12a4 4 0 0 1 4 4v4a4 4 0 0 1-4 4H6a4 4 0 0 1-4-4v-4a4 4 0 0 1 4-4z",
        "M6 12h4", "M8 10v4", "M15 13h.01", "M18 11h.01",
    )
    val Pill = lineIcon(
        "pill",
        "M10.5 20.5l10-10a4.95 4.95 0 1 0-7-7l-10 10a4.95 4.95 0 1 0 7 7z", "M8.5 8.5l7 7",
    )
    val Bag = lineIcon(
        "shopping-bag",
        "M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z", "M3 6h18", "M16 10a4 4 0 0 1-8 0",
    )
    val Package = lineIcon("package", "M21 8 12 3 3 8v8l9 5 9-5z", "M3 8l9 5 9-5", "M12 13v8")
    val Help = lineIcon(
        "help", circle(12f, 12f, 10f),
        "M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3", "M12 17h.01",
    )
}
