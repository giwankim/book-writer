package waybill.eta

class ListEtaEstimator : EtaEstimator {
    override fun estimate(history: LegHistory): EtaRange {
        val sorted = history.minutes.toList()
            .filter { it in 1..MAX_MINUTES }
            .map { it + DOCK_MINUTES }
            .sorted()
        if (sorted.isEmpty()) return EtaRange.UNKNOWN
        return EtaRange(
            p50Minutes = sorted[rank(50, sorted.size)],
            p90Minutes = sorted[rank(90, sorted.size)],
        )
    }
}
