package de.tecali.scootercontrol

/**
 * Ein E-Roller-Modell mit seinem eigenen km/h-Bereich für das Tempolimit.
 * [hints] sind Teile des Bluetooth-Namens (ohne Leerzeichen, Großbuchstaben),
 * an denen das Modell beim Suchen vorgeschlagen wird.
 */
data class ScooterModel(
  val id: String,
  val brand: String,
  val name: String,
  val minKmh: Int,
  val maxKmh: Int,
  val defaultKmh: Int,
  val hints: List<String>,
) {
  val fullName: String get() = if (brand.isEmpty()) name else "$brand $name"
}

object ScooterModels {
  val generic = ScooterModel("generic", "", "Anderer E-Roller", SPEED_MIN, SPEED_MAX, 22, emptyList())

  val all: List<ScooterModel> = listOf(
    ScooterModel("so1", "SoFlow", "SO1", 8, 25, 20, listOf("SO1")),
    ScooterModel("so1pro", "SoFlow", "SO1 Pro", 8, 25, 20, listOf("SO1PRO")),
    ScooterModel("so2air", "SoFlow", "SO2 Air", 8, 25, 20, listOf("SO2AIR")),
    ScooterModel("so2zero", "SoFlow", "SO2 Zero", 8, 25, 20, listOf("SO2ZERO")),
    ScooterModel("so2", "SoFlow", "SO2", 8, 25, 20, listOf("SO2")),
    ScooterModel("so3", "SoFlow", "SO3", 8, 30, 20, listOf("SO3")),
    ScooterModel("so3pro", "SoFlow", "SO3 Pro", 8, 30, 20, listOf("SO3PRO")),
    ScooterModel("so4", "SoFlow", "SO4", 8, 30, 20, listOf("SO4")),
    ScooterModel("so4pro", "SoFlow", "SO4 Pro", 8, 30, 20, listOf("SO4PRO")),
    ScooterModel("so4pro2", "SoFlow", "SO4 Pro Gen 2", 8, 30, 20, listOf("SO4PROGEN2", "SO4PRO2")),
    ScooterModel("so6", "SoFlow", "SO6", 8, 35, 20, listOf("SO6")),
    ScooterModel("soone", "SoFlow", "SO ONE", 8, 25, 20, listOf("SOONE")),
    ScooterModel("soonep", "SoFlow", "SO ONE+", 8, 30, 20, listOf("SOONE+", "SOONEPLUS", "SOONEPRO")),
    generic,
  )

  fun byId(id: String?): ScooterModel? = if (id == null) null else all.firstOrNull { it.id == id }

  /** Schlägt anhand des Bluetooth-Namens ein Modell vor (längster passender Treffer gewinnt). */
  fun guess(btName: String?): ScooterModel? {
    if (btName.isNullOrBlank()) return null
    val n = btName.uppercase().replace(" ", "").replace("-", "").replace("_", "")
    var best: ScooterModel? = null
    var bestLen = 0
    for (m in all) {
      for (h in m.hints) {
        if (h.length > bestLen && n.contains(h)) {
          best = m
          bestLen = h.length
        }
      }
    }
    return best
  }
}

data class SpeedCode(val kmh: Int, val hex: String)

/** Alle km/h-Codes (fertige Frames inkl. Prüfsumme) für den Bereich des Modells. */
fun speedCodes(model: ScooterModel): List<SpeedCode> =
  (model.minKmh..model.maxKmh).map { v -> SpeedCode(v, bytesToHex(speedLimitFrame(v))) }

data class SavedScooter(val address: String, val modelId: String, val btName: String?) {
  val model: ScooterModel get() = ScooterModels.byId(modelId) ?: ScooterModels.generic
}
