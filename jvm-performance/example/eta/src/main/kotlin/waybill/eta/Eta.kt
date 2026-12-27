package waybill.eta

/** The last 1,000 travel times on one leg, in minutes. */
class LegHistory(val from: String, val to: String, val minutes: IntArray)

data class EtaRange(val p50Minutes: Int, val p90Minutes: Int) {
    companion object {
        @JvmField
        val UNKNOWN = EtaRange(0, 0)
    }
}

fun interface EtaEstimator {
    fun estimate(history: LegHistory): EtaRange
}

/** Longer than four days is a lost scan, not a trip. */
internal const val MAX_MINUTES = 4 * 24 * 60

/** Unloading and sorting after the truck arrives. */
internal const val DOCK_MINUTES = 45

/** Nearest-rank position of a percentile in [size] sorted values. */
internal fun rank(percent: Int, size: Int) = (percent * size + 99) / 100 - 1
