package broken

import fairground.zio.*
import fairground.zio.domain.*
import zio.*

// requestPayout needs a store and a bank. Only the store is provided.
def start(request: PayoutRequest): IO[PayoutRefused, Payout] =
  requestPayout(request).provide(
    JdbcPayoutStore.layer,
    JdbcPayoutStore.dataSource("fairground")
  )
