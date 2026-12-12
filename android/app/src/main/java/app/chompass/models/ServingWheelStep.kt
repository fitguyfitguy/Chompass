package app.chompass.models

/**
 * How far one turn of the gram serving wheel moves (Codeberg #139). Typed
 * entry stays exact at any step. Stored as a plain DataStore int (grams);
 * unknown values fall back to [Default].
 */
enum class ServingWheelStep(val grams: Int) {
    G1(1),
    G5(5),
    G10(10),
    G25(25);

    companion object {
        val Default = G1

        fun fromGrams(raw: Int?): ServingWheelStep =
            entries.firstOrNull { it.grams == raw } ?: Default
    }
}
