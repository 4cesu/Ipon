package io.github.x4cesu.ipon.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One drawn set: 24 dp, one stroke width, round ends. */
object IponIcons {
    val Home = icon("M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val List = icon("M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01")
    val Calendar = icon("M4 5h16v16H4zM4 10h16M8 3v4M16 3v4")
    val Chart = icon("M4 20V10M10 20V4M16 20v-7M21 20H3")
    val More = icon("M4 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0M11 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0M18 12a1 1 0 1 0 2 0 1 1 0 0 0-2 0")
    val Plus = icon("M12 5v14M5 12h14")
    val Eye = icon("M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6")
    val EyeOff = icon("M4 4l16 16M9.5 5.400A10 10 0 0 1 12 5c6 0 10 7 10 7a18 18 0 0 1-3 3.600M6 7.500A17 17 0 0 0 2 12s4 7 10 7a10 10 0 0 0 4.500-1")
    val Close = icon("M6 6l12 12M18 6L6 18")
    val Back = icon("M15 5l-7 7 7 7")
    val Next = icon("M9 5l7 7-7 7")
    val Erase = icon("M9 5h12v14H9l-6-7zM12 9l5 6M17 9l-5 6")
    val Search = icon("M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14M16 16l5 5")
    val Check = icon("M5 13l4 4L19 7")
    val Lock = icon("M5 11h14v10H5zM8 11V7a4 4 0 0 1 8 0v4")
    val Transfer = icon("M4 8h15l-4-4M20 16H5l4 4")
    val People = icon("M9 5a3 3 0 1 0 0 6 3 3 0 0 0 0-6M3 20c0-8 12-8 12 0M16 6a3 3 0 0 1 0 5M17 14c3 1 4 3 4 6")
    val Edit = icon("M4 20l1-5L16 4l4 4L9 19z")
    private val Tag = icon("M3 4h9l9 9-8 8-10-9zM7.500 8.500h.01")

    /** The icons a user can pick, by the name that is saved with a wallet or category. */
    val choices: Map<String, ImageVector> = linkedMapOf(
        "tag" to Tag,
        "food" to icon("M3 11h18a9 9 0 0 1-18 0zM8 7V4M12 7V3M16 7V4"),
        "transport" to icon("M5 4h14v13H5zM5 11h14M8 17v3M16 17v3"),
        "groceries" to icon("M3 4h3l2 11h10l2-8H7M9 20h.01M17 20h.01"),
        "bill" to icon("M13 2L5 14h6l-1 8 8-12h-6z"),
        "shopping" to icon("M5 8h14l1 13H4zM9 8a3 3 0 0 1 6 0"),
        "health" to icon("M12 21S3 15 3 9a5 5 0 0 1 9-3 5 5 0 0 1 9 3c0 6-9 12-9 12z"),
        "fun" to icon("M3 7h18v4a2 2 0 0 0 0 4v3H3v-3a2 2 0 0 0 0-4zM14 7v11"),
        "education" to icon("M2 9l10-5 10 5-10 5zM6 11.500V17c3 2.500 9 2.500 12 0v-5.500"),
        "salary" to icon("M12 3v13M6 11l6 6 6-6M4 21h16"),
        "gift" to icon("M4 12h16v9H4zM3 8h18v4H3zM12 8v13M12 8C9 8 7 7 7 5s4-2 5 3c1-5 5-5 5-3s-2 3-5 3"),
        "wallet" to icon("M4 7h16v13H4zM4 7l11-4v4M16 13.500h.01"),
        "bank" to icon("M3 9l9-6 9 6zM5 9v9M10 9v9M14 9v9M19 9v9M3 21h18"),
        "phone" to icon("M7 2h10v20H7zM11 18.500h2"),
        "savings" to icon("M4 13a7 6 0 0 1 7-6h4l3-2v4l3 3v3l-3 1-2 3h-2v-2h-4v2H8l-1-3a6 6 0 0 1-3-3M15.500 11h.01"),
        "house" to icon("M3 11l9-8 9 8M5 10v11h14V10M10 21v-6h4v6"),
        "travel" to icon("M2 13l20-8-6 16-4-6zM12 15l10-10"),
        "pet" to icon("M12 12c-3 0-5 3-5 5.500S9 20 12 20s5 0 5-2.500S15 12 12 12M5 10v.01M9 6v.01M15 6v.01M19 10v.01"),
    )

    fun named(name: String?): ImageVector = choices[name] ?: Tag

    private fun icon(data: String): ImageVector = ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(data),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
