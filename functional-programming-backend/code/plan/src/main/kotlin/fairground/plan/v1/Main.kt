package fairground.plan.v1

import fairground.plan.shop.playScenarios

fun main() = playScenarios { request, shop -> requestPayout(request).run(shop) }
