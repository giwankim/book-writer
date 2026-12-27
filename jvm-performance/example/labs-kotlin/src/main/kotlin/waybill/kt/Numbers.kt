@file:JvmName("Numbers")

package waybill.kt

fun list(n: Int): List<Int> = List(n) { 1_000 + it }

fun array(n: Int): Array<Int> = Array(n) { 1_000 + it }

fun intArray(n: Int): IntArray = IntArray(n) { 1_000 + it }

fun smallNumbers(n: Int): List<Int> = List(n) { it % 100 }
