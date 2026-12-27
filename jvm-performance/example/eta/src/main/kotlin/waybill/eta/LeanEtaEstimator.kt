package waybill.eta

class LeanEtaEstimator : EtaEstimator {
    override fun estimate(history: LegHistory): EtaRange {
        val usable = IntArray(history.minutes.size)
        var size = 0
        for (minutes in history.minutes) {
            if (minutes in 1..MAX_MINUTES) {
                usable[size++] = minutes + DOCK_MINUTES
            }
        }
        if (size == 0) return EtaRange.UNKNOWN
        usable.sort(0, size)
        return EtaRange(usable[rank(50, size)], usable[rank(90, size)])
    }
}
