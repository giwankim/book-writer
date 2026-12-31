package fairground.labs.tx

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import fairground.domain.Money
import fairground.domain.PayoutRefused
import fairground.domain.PayoutRefused.MonthlyLimitExceeded
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.concurrent.CompletableFuture
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import io.vavr.control.Either as VavrEither
import io.vavr.control.Try as VavrTry

@Entity
@Table(name = "sellers")
class SellerRow(@Id val id: String = "", var availableCents: Long = 0)

class Refused : RuntimeException()
class RefusedChecked : Exception()

/** Each method takes $480.00 from the balance and then reports a refusal its own way. */
@Service
class Reservations(private val entities: EntityManager) {
    private val refusal: PayoutRefused = MonthlyLimitExceeded(
        Money.ofCents(500_000), Money.ofCents(470_000), Money.ofCents(48_000),
    )

    private fun reserve() {
        entities.find(SellerRow::class.java, "S-1001").availableCents -= 48_000
    }

    @Transactional
    fun succeeds(): Either<PayoutRefused, String> { reserve(); return "ok".right() }

    @Transactional
    fun throwsUnchecked(): String { reserve(); throw Refused() }

    @Transactional
    @Throws(RefusedChecked::class)
    fun throwsChecked(): String { reserve(); throw RefusedChecked() }

    @Transactional
    fun vavrLeft(): VavrEither<PayoutRefused, String> {
        reserve(); return VavrEither.left(refusal)
    }

    @Transactional
    fun vavrTry(): VavrTry<String> { reserve(); return VavrTry.failure(Refused()) }

    @Transactional
    fun vavrTryChecked(): VavrTry<String> {
        reserve(); return VavrTry.failure(RefusedChecked())
    }

    @Transactional
    fun arrowLeft(): Either<PayoutRefused, String> { reserve(); return refusal.left() }

    @Transactional
    fun kotlinResult(): Result<String> { reserve(); return Result.failure(Refused()) }

    @Transactional
    fun failedFuture(): CompletableFuture<String> {
        reserve(); return CompletableFuture.failedFuture(Refused())
    }
}
