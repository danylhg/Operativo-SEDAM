package com.operaciones.operaciones_android.wear.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import com.caverock.androidsvg.SVG

class MilitarySymbolRenderer(private val context: Context) {
    private val bitmaps = mutableMapOf<String, Bitmap?>()

    fun bitmap(sidc: String): Bitmap? =
        bitmaps.getOrPut(sidc) {
            runCatching {
                val filename = sidc.lowercase().replace('-', '_') + ".svg"
                val svg = SVG.getFromAsset(context.assets, "mil_symbols/$filename")
                val picture = svg.renderToPicture()
                val width = picture.width.coerceAtLeast(1)
                val height = picture.height.coerceAtLeast(1)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    val canvas = Canvas(bitmap)
                    canvas.drawPicture(picture)
                    // Waypoints (SIDC "G...") en un solo color según su identidad, igual que la
                    // página web y la app (WAYPOINT_COLORS en pagina-web/js/sedam.symbols.js).
                    waypointColor(sidc)?.let { canvas.drawColor(it, PorterDuff.Mode.SRC_IN) }
                }
            }.getOrNull()
        }

    fun destroy() {
        bitmaps.values.filterNotNull().forEach(Bitmap::recycle)
        bitmaps.clear()
    }

    private fun waypointColor(sidc: String): Int? {
        if (!sidc.startsWith("G", ignoreCase = true)) return null
        val hex = when (sidc.getOrNull(1)?.uppercaseChar()) {
            'F' -> "#3B82F6"
            'H' -> "#EF4444"
            'N' -> "#22C55E"
            else -> "#EAB308"
        }
        return Color.parseColor(hex)
    }
}
