package fairground.app

import fairground.domain.Money
import fairground.domain.PayoutRequest
import fairground.domain.RawPayoutRequest
import fairground.domain.Seller
import fairground.domain.SellerId
import fairground.domain.SellerStatus
import fairground.domain.Tier
import fairground.domain.parseRequest
import java.time.Instant

private const val ID_PREFIX = "00000000-0000-4000-8000-00000000"

val NOW: Instant = Instant.parse("2026-12-15T10:00:00Z")

val INES = Seller(SellerId("S-1001"), "Ines Moreau Ceramics",
    SellerStatus.ACTIVE, Tier.STARTER, usd("1240.00"))
val TOMAS = Seller(SellerId("S-1002"), "Tomas Okafor Prints",
    SellerStatus.ACTIVE, Tier.ESTABLISHED, usd("8500.00"))

fun usd(text: String): Money = Money.parse(text).getOrNull()!!

fun request(seller: Seller, amount: String, id: String = "0480"): PayoutRequest =
    parseRequest(
        seller.id.value,
        RawPayoutRequest("$ID_PREFIX$id", amount, "December kiln fund"),
    ).getOrNull()!!
