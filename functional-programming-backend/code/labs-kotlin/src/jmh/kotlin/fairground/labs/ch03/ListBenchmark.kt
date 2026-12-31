package fairground.labs.ch03

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.openjdk.jmh.annotations.*
import java.util.concurrent.TimeUnit.MICROSECONDS

@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(MICROSECONDS)
open class ListBenchmark {
    @Param("100", "10000")
    var size = 0

    private lateinit var source: Array<Long>
    private lateinit var arrayList: List<Long>
    private lateinit var persistentList: PersistentList<Long>

    @Setup
    fun fill() {
        source = Array(size) { 1_000L + it }
        arrayList = source.toCollection(ArrayList())
        persistentList = arrayList.toPersistentList()
    }

    @Benchmark
    fun addToArrayList(): List<Long> {
        val list = ArrayList<Long>()
        for (cents in source) list.add(cents)
        return list
    }

    @Benchmark
    fun copyEveryTime(): List<Long> {
        var list = emptyList<Long>()
        for (cents in source) list = list + cents
        return list
    }

    @Benchmark
    fun addToPersistentList(): List<Long> {
        var list = persistentListOf<Long>()
        for (cents in source) list = list.adding(cents)
        return list
    }

    @Benchmark
    fun addToPersistentBuilder(): List<Long> {
        val builder = persistentListOf<Long>().builder()
        for (cents in source) builder.add(cents)
        return builder.build()
    }

    @Benchmark
    fun sumArrayList(): Long = sum(arrayList)

    @Benchmark
    fun sumPersistentList(): Long = sum(persistentList)

    private fun sum(list: List<Long>): Long {
        var total = 0L
        for (cents in list) total += cents
        return total
    }
}
