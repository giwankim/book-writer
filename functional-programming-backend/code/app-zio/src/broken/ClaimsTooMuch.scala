package broken

import fairground.zio.*
import fairground.zio.domain.*
import zio.*

// The type claims that nothing is needed. requestPayout says otherwise.
def start(request: PayoutRequest): IO[PayoutRefused, Payout] =
  requestPayout(request)
