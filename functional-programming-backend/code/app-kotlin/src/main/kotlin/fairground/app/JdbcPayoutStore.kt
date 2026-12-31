package fairground.app

import fairground.domain.Money
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.Seller
import fairground.domain.SellerId
import fairground.domain.SellerStatus
import fairground.domain.Tier
import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset.UTC
import java.util.UUID
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class JdbcPayoutStore(private val jdbc: JdbcClient) : PayoutStore {

    override fun lockSeller(id: SellerId): Seller? =
        jdbc.sql("select * from sellers where id = :id for update")
            .param("id", id.value)
            .query { row, _ -> row.toSeller() }
            .optional().orElse(null)

    override fun findPayout(id: PayoutId): Payout? =
        jdbc.sql("select * from payouts where id = :id")
            .param("id", id.value)
            .query { row, _ -> row.toPayoutRow().toPayout() }
            .optional().orElse(null)

    override fun usedSince(
        id: SellerId,
        from: Instant,
        until: Instant,
    ): Money =
        jdbc.sql(
            """
            select coalesce(sum(amount_cents), 0) from payouts
            where seller_id = :seller
              and requested_at >= :from and requested_at < :until
              and status not in ('REJECTED', 'FAILED')
            """,
        )
            .param("seller", id.value)
            .param("from", from.toColumn())
            .param("until", until.toColumn())
            .query { row, _ -> Money.ofCents(row.getLong(1)) }
            .single()

    override fun insert(payout: Payout.Opened) {
        val row = payout.toRow()
        jdbc.sql(
            """
            insert into payouts (id, seller_id, status, amount_cents,
              fee_cents, memo, requested_at, approved_at)
            values (:id, :seller, :status, :amount,
              :fee, :memo, :requested, :approved)
            """,
        )
            .param("id", row.id)
            .param("seller", row.sellerId)
            .param("status", row.status)
            .param("amount", row.amountCents)
            .param("fee", row.feeCents)
            .param("memo", row.memo)
            .param("requested", row.requestedAt.toColumn())
            .param("approved", row.approvedAt?.toColumn())
            .update()
    }

    override fun update(payout: Payout) {
        val row = payout.toRow()
        val changed = jdbc.sql(
            """
            update payouts
            set status = :status, approved_at = :approved,
                closed_at = :closed, bank_reference = :reference,
                reason = :reason
            where id = :id
            """,
        )
            .param("id", row.id)
            .param("status", row.status)
            .param("approved", row.approvedAt?.toColumn())
            .param("closed", row.closedAt?.toColumn())
            .param("reference", row.bankReference)
            .param("reason", row.reason)
            .update()
        check(changed == 1) { "payout ${row.id} is not in the table" }
    }

    override fun save(seller: Seller) {
        val changed = jdbc
            .sql("update sellers set available_cents = :available where id = :id")
            .param("id", seller.id.value)
            .param("available", seller.available.cents)
            .update()
        check(changed == 1) { "seller ${seller.id} is not in the table" }
    }

    override fun stuckApproved(before: Instant): List<Payout.Approved> =
        jdbc.sql(
            """
            select * from payouts
            where status = 'APPROVED' and approved_at < :before
            order by approved_at
            """,
        )
            .param("before", before.toColumn())
            .query { row, _ -> row.toPayoutRow().toPayout() }
            .list()
            .filterIsInstance<Payout.Approved>()
}

internal fun ResultSet.toSeller() = Seller(
    id = SellerId(getString("id")),
    name = getString("name"),
    status = SellerStatus.valueOf(getString("status")),
    tier = Tier.valueOf(getString("tier")),
    available = Money.ofCents(getLong("available_cents")),
)

private fun ResultSet.toPayoutRow() = PayoutRow(
    id = getObject("id", UUID::class.java),
    sellerId = getString("seller_id"),
    status = getString("status"),
    amountCents = getLong("amount_cents"),
    feeCents = getLong("fee_cents"),
    memo = getString("memo"),
    requestedAt = checkNotNull(instant("requested_at")),
    approvedAt = instant("approved_at"),
    closedAt = instant("closed_at"),
    bankReference = getString("bank_reference"),
    reason = getString("reason"),
)

private fun ResultSet.instant(column: String): Instant? =
    getObject(column, OffsetDateTime::class.java)?.toInstant()

private fun Instant.toColumn(): OffsetDateTime = atOffset(UTC)
