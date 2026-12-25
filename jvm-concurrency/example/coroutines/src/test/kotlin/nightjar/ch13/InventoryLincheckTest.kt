package nightjar.ch13

import nightjar.inventory.AtomicInventory
import nightjar.inventory.RacyInventory
import org.jetbrains.lincheck.LincheckAssertionError
import org.jetbrains.lincheck.datastructures.ModelCheckingOptions
import org.jetbrains.lincheck.datastructures.Operation
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RacyInventoryModel {
    private val inventory = RacyInventory(1)

    @Operation
    fun book() = inventory.book()
}

class AtomicInventoryModel {
    private val inventory = AtomicInventory(1)

    @Operation
    fun book() = inventory.book()
}

class InventoryLincheckTest {
    private fun options() = ModelCheckingOptions().threads(2).actorsPerThread(1).actorsBefore(0).actorsAfter(0)

    @Test
    fun `atomic inventory survives every order Lincheck tries`() = options().check(AtomicInventoryModel::class)

    @Test
    fun `racy inventory does not`() {
        val failure = assertThrows<LincheckAssertionError> { options().check(RacyInventoryModel::class) }
        println(failure.message)
    }
}
