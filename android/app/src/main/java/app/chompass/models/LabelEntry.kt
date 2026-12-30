package app.chompass.models

/** Manual entry from a food label: values per 100 g plus serving and package weights (Codeberg #236). */
object LabelEntry {
    const val SERVING = "serving"
    const val PACKAGE = "package"

    /** Factor from the typed values to the logged ones. */
    fun scale(per100g: Boolean, grams: Double): Double = if (per100g) grams / 100.0 else 1.0

    /** [options] with a serving and a package unit of the given weights in front. */
    fun withWeights(
        options: List<ServingUnitOption>,
        servingGrams: Double?,
        packageGrams: Double?,
    ): List<ServingUnitOption> {
        val label = listOf(SERVING to servingGrams, PACKAGE to packageGrams)
            .mapNotNull { (unit, grams) -> grams?.takeIf { it > 0 }?.let { ServingUnitOption(unit, it) } }
        return label + options.filter { option -> label.none { it.id == option.id } }
    }
}
