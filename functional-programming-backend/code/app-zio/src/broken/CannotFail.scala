package broken

import zio.*

// UIO cannot fail, so there is nothing for catchAll to catch.
val greeting: UIO[String] = ZIO.succeed("hello")
val careful = greeting.catchAll(_ => ZIO.succeed("oops"))
