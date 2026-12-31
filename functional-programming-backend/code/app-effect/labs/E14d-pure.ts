import { ofCents, reserve, type Seller, type SellerId } from "../src/domain.ts"

const candles: Seller = {
  id: "S-1004" as SellerId, name: "Small Hours Candles",
  status: "ACTIVE", tier: "STARTER", available: ofCents(6_000)
}

function requestPayout(cents: number): Seller {
  const seller = openPayout(cents)
  return seller
}
function openPayout(cents: number): Seller {
  const seller = reserveBalance(cents)
  return seller
}
function reserveBalance(cents: number): Seller {
  return reserve(candles, ofCents(cents))
}

try {
  requestPayout(48_000)
} catch (defect) {
  console.log((defect as Error).stack)
}
