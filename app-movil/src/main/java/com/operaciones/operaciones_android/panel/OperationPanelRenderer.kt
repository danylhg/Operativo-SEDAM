package com.operaciones.operaciones_android.ui.panel

import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.operaciones.operaciones_android.R
import com.operaciones.operaciones_android.model.Operation
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class OperationPanelRenderer(
    private val host: MainPanelRenderer.Host
) {
    fun inflate(panelContent: FrameLayout, operation: Operation) {
        val view = host.getLayoutInflater().inflate(R.layout.panel_operation, panelContent, false)
        panelContent.addView(view)

        view.findViewById<TextView>(R.id.opNombre).text = operation.nombre
        view.findViewById<TextView>(R.id.opDescripcion).text =
            textoOVacio(operation.descripcion) ?: "Sin descripción"
        view.findViewById<TextView>(R.id.opPrioridad).text = operation.prioridad
        view.findViewById<TextView>(R.id.opEstado).text = operation.status.name

        // La API manda la fecha en UTC (ISO); se muestra en la hora local del teléfono.
        val inicio = parseFechaInicio(operation.fechaInicio)
        view.findViewById<TextView>(R.id.opFechaInicio).text =
            inicio?.format(FORMATO_FECHA)?.replaceFirstChar { it.uppercase() }
                ?: textoOVacio(operation.fechaInicio) ?: "—"
        view.findViewById<TextView>(R.id.opHoraInicio).text =
            inicio?.let { "${it.format(FORMATO_HORA)} h" } ?: "—"

        view.findViewById<TextView>(R.id.opPrioridad).setTextColor(priorityColor(operation.prioridad))
        bindSimulationButton(view.findViewById(R.id.btnSimulacion))
    }

    private fun priorityColor(prioridad: String): Int =
        when (prioridad.uppercase()) {
            "ALTA" -> Color.parseColor("#ef4444")
            "MEDIA" -> Color.parseColor("#f59e0b")
            "BAJA" -> Color.parseColor("#22c55e")
            else -> Color.parseColor("#94a3b8")
        }

    private fun textoOVacio(valor: String?): String? =
        valor?.trim()?.takeUnless { it.isEmpty() || it.equals("null", ignoreCase = true) }

    private fun parseFechaInicio(valor: String?): ZonedDateTime? {
        val texto = textoOVacio(valor) ?: return null
        val zona = ZoneId.systemDefault()
        return runCatching { Instant.parse(texto).atZone(zona) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(texto).atZoneSameInstant(zona) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(texto.replace(' ', 'T')).atZone(zona) }.getOrNull()
    }

    private companion object {
        val ESPANOL: Locale = Locale.forLanguageTag("es-MX")
        val FORMATO_FECHA: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", ESPANOL)
        val FORMATO_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", ESPANOL)
    }

    private fun bindSimulationButton(simulationBtn: Button) {
        if (!host.shouldShowSimulationButton()) {
            simulationBtn.visibility = View.GONE
            return
        }

        fun refreshSimulationText() {
            simulationBtn.text = if (host.isSimulationActive()) {
                "Detener simulacion"
            } else {
                "Activar simulacion"
            }
        }

        simulationBtn.visibility = View.VISIBLE
        refreshSimulationText()
        simulationBtn.setOnClickListener {
            host.toggleSimulation()
            refreshSimulationText()
        }
    }
}
