package com.operaciones.operaciones_android.ui.map

import android.content.Context
import android.util.Log
import com.operaciones.operaciones_android.webview.CesiumWebController
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Posición de una unidad, blanco (T…) o waypoint (W…) de la red SEDAM. */
data class SedamUnitPosition(
    val id: String,
    val lat: Double,
    val lon: Double,
    val courseDeg: Double?,
    val speed: Double?,
    /** SIDC propio del mensaje; si es nulo se usa el catálogo por id. */
    val sidc: String?,
    val name: String?,
    /** Sistema externo que la manda (VIRGULA, LORA...); nulo si viene de la red SEDAM. */
    val provider: String? = null
)

/** Elemento SEDAM para la lista de Recursos (unidad, blanco T… o waypoint W…). */
data class SedamListItem(
    val id: String,
    val label: String,
    val sidc: String,
    val lat: Double,
    val lon: Double,
    val speed: Double?,
    val course: Double?,
    /** Nombre de quien lo creó (solo blancos y waypoints). */
    val owner: String?,
    val seenAt: Long,
    val provider: String? = null
) {
    val isTarget get() = id.startsWith("T")
    val isWaypoint get() = id.startsWith("W")
    val isUnit get() = !isTarget && !isWaypoint
    /** Radio VIRGULA (llega de su RabbitMQ por la API): va en su propia pestaña. */
    val isVirgulaRadio get() = isUnit && provider.equals("VIRGULA", ignoreCase = true)
}

/**
 * Muestra en el mapa las unidades de la red SEDAM (las mismas del dashboard web): las recibe de la
 * API de Operaciones (eventos del Bridge SEDAM) y las dibuja con su símbolo MIL-STD-2525 según el catálogo por id.
 */
class SedamUnitsController(
    private val context: Context,
    private val cesiumWebController: CesiumWebController
) {
    private data class CatalogEntry(val sidc: String, val name: String)

    private val catalog: Map<Int, CatalogEntry> by lazy { loadCatalog() }
    private val aliases = ConcurrentHashMap<String, String>()
    private val lastPositions = ConcurrentHashMap<String, SedamUnitPosition>()
    private val seenAt = ConcurrentHashMap<String, Long>()

    /** Avisa (desde cualquier hilo) que cambió algo de la red SEDAM, para refrescar la lista de Recursos. */
    var onChanged: (() -> Unit)? = null

    /** Todo lo que se tiene de la red SEDAM, con el nombre que se muestra en el mapa. */
    fun items(): List<SedamListItem> = lastPositions.values.map { unit ->
        val entry = unit.id.toIntOrNull()?.let(catalog::get)
        val owner = if (unit.id.startsWith("T") || unit.id.startsWith("W")) {
            unit.id.drop(1).substringBefore("-").let { ownerId ->
                aliases[ownerId] ?: ownerId.toIntOrNull()?.let(catalog::get)?.name ?: ownerId
            }
        } else null
        SedamListItem(
            id = unit.id,
            label = labelFor(unit),
            sidc = unit.sidc ?: entry?.sidc ?: DEFAULT_SIDC,
            lat = unit.lat,
            lon = unit.lon,
            speed = unit.speed,
            course = unit.courseDeg,
            owner = owner,
            seenAt = seenAt[unit.id] ?: 0L,
            provider = unit.provider
        )
    }

    private fun labelFor(unit: SedamUnitPosition): String {
        val entry = unit.id.toIntOrNull()?.let(catalog::get)
        return aliases[unit.id] ?: entry?.name ?: unit.name ?: unit.id
    }

    fun stop() {
        lastPositions.clear()
        seenAt.clear()
        onChanged?.invoke()
        cesiumWebController.evaluate("if(typeof clearSedamUnits === 'function') clearSedamUnits()")
    }

    /** Evento que la API de Operaciones reenvía del bridge SEDAM: { type: unit | alias | gone, id, ... }. */
    fun handleBridgeEvent(event: JSONObject) {
        val id = event.optString("id").takeIf { it.isNotBlank() } ?: return
        when (event.optString("type")) {
            "unit" -> {
                if (!event.has("lat") || !event.has("lon")) return
                showUnit(
                    SedamUnitPosition(
                        id = id,
                        lat = event.optDouble("lat"),
                        lon = event.optDouble("lon"),
                        courseDeg = event.takeUnless { it.isNull("course") }?.optDouble("course"),
                        speed = event.takeUnless { it.isNull("speed") }?.optDouble("speed"),
                        sidc = event.optString("sidc").takeIf { it.length >= 10 },
                        name = event.optString("name").takeIf { it.isNotBlank() },
                        provider = event.optString("provider").takeIf { it.isNotBlank() }
                    )
                )
            }
            "alias" -> {
                aliases[id] = event.optString("alias")
                lastPositions[id]?.let(::showUnit)
            }
            "gone" -> removeUnit(id)
        }
    }

    private fun showUnit(unit: SedamUnitPosition) {
        lastPositions[unit.id] = unit
        seenAt[unit.id] = System.currentTimeMillis()
        onChanged?.invoke()
        val entry = unit.id.toIntOrNull()?.let(catalog::get)
        val label = labelFor(unit)
        val meta = JSONObject()
            .put("sidc", unit.sidc ?: entry?.sidc ?: DEFAULT_SIDC)
            .put("velocidad", unit.speed ?: 0.0)
            // Los blancos llevan siempre su rumbo (como en SEDAM); las unidades solo si se mueven.
            .apply { unit.courseDeg?.takeIf { unit.id.startsWith("T") || (unit.speed != null && unit.speed > 0.5) }?.let { put("rumbo_grados", it) } }
            // Curso tal cual llega, para el cuadro de la unidad (SEDAM lo muestra aunque esté detenida).
            .apply { unit.courseDeg?.let { put("curso", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateSedamUnit === 'function') updateSedamUnit('${js(unit.id)}', ${unit.lat}, ${unit.lon}, '${js(label)}', $meta)"
        )
    }

    private fun removeUnit(id: String) {
        lastPositions.remove(id)
        seenAt.remove(id)
        onChanged?.invoke()
        cesiumWebController.evaluate("if(typeof removeSedamUnit === 'function') removeSedamUnit('${js(id)}')")
    }

    private fun loadCatalog(): Map<Int, CatalogEntry> = try {
        val json = context.assets.open("sedam_units.json").bufferedReader().use { JSONObject(it.readText()) }
        buildMap {
            json.keys().forEach { key ->
                val item = json.getJSONObject(key)
                key.toIntOrNull()?.let { put(it, CatalogEntry(item.getString("sidc"), item.getString("name"))) }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "No se pudo leer sedam_units.json", e)
        emptyMap()
    }

    private fun js(value: String) = value.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ")

    private companion object {
        const val TAG = "SedamUnits"
        // Unidad terrestre amiga genérica.
        const val DEFAULT_SIDC = "SFGPU----------"
    }
}
