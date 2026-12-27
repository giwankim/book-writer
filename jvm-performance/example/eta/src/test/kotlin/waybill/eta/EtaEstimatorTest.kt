package waybill.eta

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EtaEstimatorTest {
    private val estimators = listOf(ListEtaEstimator(), LeanEtaEstimator())

    @Test
    fun `lost scans do not count`() {
        val minutes = (1..100).toList() + listOf(0, -5, 99_999)
        val history = history(minutes.shuffled())
        for (estimator in estimators) {
            assertEquals(EtaRange(95, 135), estimator.estimate(history))
        }
    }

    @Test
    fun `no usable trips means unknown`() {
        val history = history(listOf(0))
        for (estimator in estimators) {
            assertEquals(EtaRange.UNKNOWN, estimator.estimate(history))
        }
    }

    private fun history(minutes: List<Int>) =
        LegHistory("BER-01", "HAM-01", minutes.toIntArray())
}
