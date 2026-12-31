package fairground.zio.labs

import fairground.zio.*
import zio.*

/** One sweep, two minutes after the sample time. */
object ResendStuck extends ZIOAppDefault {
  def run = Lab.at("2026-12-15T10:02:00Z")(resendStuck)
    .flatMap(closed => Lab.say(s"resendStuck closed $closed"))
    .provide(Lab.store, Lab.bank)
}
