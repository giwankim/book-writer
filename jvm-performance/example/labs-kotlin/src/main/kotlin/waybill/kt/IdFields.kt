package waybill.kt

import waybill.eta.ParcelId

interface Key {
    val raw: Long
}

@JvmInline
value class HubKey(override val raw: Long) : Key

@JvmInline
value class CourierRef(val text: String)

data class ParcelKey(val raw: Long)

fun <T> same(value: T): T = value

/** The same number, kept in fields of different types. */
class IdFields {
    var plain = ParcelId(0)
    var nullable: ParcelId? = null
    val list = mutableListOf(ParcelId(0))
    var key: Key = HubKey(0)
    var data = ParcelKey(0)
    var courier: CourierRef? = null

    fun storePlain(raw: Long) {
        plain = ParcelId(raw)
    }

    fun storeNullable(raw: Long) {
        nullable = ParcelId(raw)
    }

    fun storeInList(raw: Long) {
        list[0] = ParcelId(raw)
    }

    fun storeAsInterface(raw: Long) {
        key = HubKey(raw)
    }

    fun storeDataClass(raw: Long) {
        data = ParcelKey(raw)
    }

    fun storeNullableText(text: String) {
        courier = CourierRef(text)
    }

    fun passToGeneric(raw: Long): Long = same(ParcelId(raw)).raw
}
