package fairground.plan.v2

import fairground.plan.shop.playScenarios

fun main() = playScenarios { request, shop -> requestPayout(request).run(shop) }
