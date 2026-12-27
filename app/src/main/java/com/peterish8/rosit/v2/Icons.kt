package com.peterish8.rosit.v2

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One drawn set: 24 dp, one line weight, tinted where it is used. */
object Icon {
    private fun line(name: String, path: String, fill: Boolean = false) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = if (fill) SolidColor(Color.White) else null, stroke = SolidColor(Color.White),
            strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()

    val Chat by lazy { line("Chat", "M7 4h10a4 4 0 0 1 4 4v6a4 4 0 0 1-4 4h-6l-6 3v-4a4 4 0 0 1-2-3V8a4 4 0 0 1 4-4z M8 10h8 M8 13h5") }
    val Share by lazy { line("Share", "M12 14.500V4M7.500 8 12 3.800 16.500 8M5.500 12.500V18a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2v-5.500") }
    val Photo by lazy { line("Photo", "M6.5 5.0h11.0a3.0 3.0 0 0 1 3.0 3.0v8.0a3.0 3.0 0 0 1 -3.0 3.0h-11.0a3.0 3.0 0 0 1 -3.0 -3.0v-8.0a3.0 3.0 0 0 1 3.0 -3.0z M7.4 10.0a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0z M4.500 17l5-4.500 3.500 3 2.500-2 4.500 3.500") }
    val Phone by lazy { line("Phone", "M7.300 4.500h2.200l1.400 4-2 1.500a11 11 0 0 0 5.100 5.100l1.500-2 4 1.400v2.200a2.300 2.300 0 0 1-2.500 2.300A14.500 14.500 0 0 1 5 7a2.300 2.300 0 0 1 2.300-2.500z") }
    val Up by lazy { line("Up", "m6 14 6-6 6 6") }
    val Down by lazy { line("Down", "m6 10 6 6 6-6") }
    val Home by lazy { line("Home", "M4 11.2 12 4.5l8 6.7V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19z") }
    val Info by lazy { line("Info", "M12 21a9 9 0 1 0 0-18 9 9 0 1 0 0 18M12 11v5M12 8v.2") }
    val Plus by lazy { line("Plus", "M12 5v14M5 12h14") }
    val Calendar by lazy { line("Calendar", "M7.5 5.5h9.0a3.5 3.5 0 0 1 3.5 3.5v8.0a3.5 3.5 0 0 1 -3.5 3.5h-9.0a3.5 3.5 0 0 1 -3.5 -3.5v-8.0a3.5 3.5 0 0 1 3.5 -3.5z M8.5 3.5v4M15.5 3.5v4M4 11h16") }
    val Bucket by lazy { line("Bucket", "M4.5 8.5h15l-1.7 10.2a2 2 0 0 1-2 1.8H8.2a2 2 0 0 1-2-1.8z M6.5 8.5a5.5 5.5 0 0 1 11 0") }
    val Book by lazy { line("Book", "M12 6.500C10 5 7 4.500 4 5v13c3-.5 6 0 8 1.500 2-1.500 5-2 8-1.500V5c-3-.5-6 0-8 1.500z M12 6.500v13") }
    val Close by lazy { line("Close", "m6 6 12 12M18 6 6 18") }
    val Back by lazy { line("Back", "m14.5 5-7 7 7 7") }
    val Search by lazy { line("Search", "M4.5 11.0a6.5 6.5 0 1 0 13.0 0a6.5 6.5 0 1 0 -13.0 0z M16 16l4 4") }
    /** Finding what is close in meaning: one plain star. */
    val Meaning by lazy { line("Meaning", "M12 4.5c.8 4.500 3 6.700 7.500 7.500c-4.500.8-6.700 3-7.500 7.500c-.8-4.500-3-6.700-7.500-7.500c4.500-.8 6.700-3 7.500-7.500z") }
    val Cog by lazy { line("Cog", "M4 8h9M18 8h2M4 16h2M11 16h9 M13.0 8.0a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0z M6.0 16.0a2.5 2.5 0 1 0 5.0 0a2.5 2.5 0 1 0 -5.0 0z") }
    val Play by lazy { line("Play", "M8.5 5.8v12.4l9.5-6.2z", true) }
    val Pause by lazy { line("Pause", "M9 6v12M15 6v12") }
    val Mic by lazy { line("Mic", "M12.0 3.5h0.0a3.0 3.0 0 0 1 3.0 3.0v5.0a3.0 3.0 0 0 1 -3.0 3.0h-0.0a3.0 3.0 0 0 1 -3.0 -3.0v-5.0a3.0 3.0 0 0 1 3.0 -3.0z M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.8") }
    val Mute by lazy { line("Mute", "M12.0 3.5h0.0a3.0 3.0 0 0 1 3.0 3.0v5.0a3.0 3.0 0 0 1 -3.0 3.0h-0.0a3.0 3.0 0 0 1 -3.0 -3.0v-5.0a3.0 3.0 0 0 1 3.0 -3.0z M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.8 M4.5 4l15 16") }
    val Camera by lazy { line("Camera", "M4 9a2 2 0 0 1 2-2h2l1.5-2h5L16 7h2a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z M8.5 13.0a3.5 3.5 0 1 0 7.0 0a3.5 3.5 0 1 0 -7.0 0z") }
    val Check by lazy { line("Check", "m5.5 12.5 4.3 4.2 8.7-9.2") }
    val Flip by lazy { line("Flip", "M4.5 12a7.5 7.5 0 0 1 13-5l2 2M19.5 4.5V9H15M19.5 12a7.5 7.5 0 0 1-13 5l-2-2M4.5 19.5V15H9") }
    val Lock by lazy { line("Lock", "M8.5 10.5h7.0a3.0 3.0 0 0 1 3.0 3.0v3.5a3.0 3.0 0 0 1 -3.0 3.0h-7.0a3.0 3.0 0 0 1 -3.0 -3.0v-3.5a3.0 3.0 0 0 1 3.0 -3.0z M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5") }
    val Delete by lazy { line("Delete", "M9 6h9.500a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H9l-5.500-6z M11.500 9.800l4.400 4.400M15.900 9.800l-4.400 4.400") }
    val Card by lazy { line("Card", "M8.0 3.5h8.0a3.0 3.0 0 0 1 3.0 3.0v11.0a3.0 3.0 0 0 1 -3.0 3.0h-8.0a3.0 3.0 0 0 1 -3.0 -3.0v-11.0a3.0 3.0 0 0 1 3.0 -3.0z M8.500 13.500h7M8.500 16.500h4.500 M8.500 7.500h7v3h-7z") }
    val More by lazy { line("More", "M4.5 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0z M11.0 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0z M17.5 12.0a1.0 1.0 0 1 0 2.0 0a1.0 1.0 0 1 0 -2.0 0z") }
    val Pen by lazy { line("Pen", "M4.5 19.5l1-4.2L16 4.8a1.8 1.8 0 0 1 2.6 0l.6.6a1.8 1.8 0 0 1 0 2.6L8.700 18.500z M14 7l3 3") }
    val Trash by lazy { line("Trash", "M5 7.500h14M9.500 7.500V5.500a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v2M7 7.500l.8 11a1.500 1.500 0 0 0 1.500 1.500h5.400a1.500 1.500 0 0 0 1.500-1.500l.8-11") }
    val Smile by lazy { line("Smile", "M3.8 12a8.2 8.2 0 1 0 16.400 0a8.2 8.2 0 1 0-16.400 0M8.500 14.200c1.700 2.300 5.300 2.300 7 0M9.200 9.600v.200M14.800 9.600v.200") }
    val Sky by lazy { line("Sky", "M8.200 12a3.800 3.800 0 1 0 7.600 0a3.800 3.800 0 1 0-7.600 0M12 3.500v1.500M12 19v1.500M3.500 12H5M19 12h1.500M6 6l1 1M17 17l1 1M18 6l-1 1M7 17l-1 1") }
    val People by lazy { line("People", "M6.200 8.500a3 3 0 1 0 6 0a3 3 0 1 0-6 0M3.500 19c0-3.300 2.500-5.300 5.700-5.300s5.700 2 5.700 5.300M15.500 5.800a2.800 2.800 0 0 1 0 5.400M17.500 14.200c2 .700 3.200 2.300 3.200 4.800") }
    val Send by lazy { line("Send", "M12 19V5.500M6 11.500l6-6 6 6") }
    val Pin by lazy { line("Pin", "M8.500 4h7M9.500 4v5.500L6.500 13.500h11L14.500 9.500V4M12 13.500V20") }
    val Next by lazy { line("Next", "m9.500 5 7 7-7 7") }
}
