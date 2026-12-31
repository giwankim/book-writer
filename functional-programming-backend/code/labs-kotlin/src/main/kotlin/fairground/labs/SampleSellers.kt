package fairground.labs

import fairground.domain.*
import fairground.domain.SellerStatus.ACTIVE
import fairground.domain.SellerStatus.SUSPENDED
import fairground.domain.Tier.ESTABLISHED
import fairground.domain.Tier.STARTER
import java.time.Instant

/** The four sellers of db/seed.sql, for programs that need no database. */
val NOW: Instant = Instant.parse("2026-12-15T10:00:00Z")

fun usd(text: String): Money =
    Money.parse(text).fold({ error("not an amount: $text") }, { it })

val SELLERS: Map<SellerId, Seller> = listOf(
    seller("S-1001", "Ines Moreau Ceramics", ACTIVE, STARTER, "1240.00"),
    seller("S-1002", "Tomas Okafor Prints", ACTIVE, ESTABLISHED, "8500.00"),
    seller("S-1003", "Juniper Leatherworks", SUSPENDED, STARTER, "300.00"),
    seller("S-1004", "Small Hours Candles", ACTIVE, STARTER, "60.00"),
).associateBy { it.id }

fun usedThisMonth(id: SellerId): Money =
    if (id == SellerId("S-1001")) usd("4700.00") else usd("0.00")

fun rawRequest(amount: String, idEnd: String = "0480") =
    RawPayoutRequest("00000000-0000-4000-8000-00000000$idEnd", amount, "December kiln fund")

private fun seller(
    id: String, name: String, status: SellerStatus, tier: Tier, available: String,
) =
    Seller(SellerId(id), name, status, tier, usd(available))
