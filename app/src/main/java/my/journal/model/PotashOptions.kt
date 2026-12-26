package my.journal.model

/**
 * Справочники для раздела «СКЛАД ХЛОРИСТОГО КАЛИЯ».
 */
object PotashOptions {
    const val WHITE = "KCL белый"
    const val RED = "KCL красный"
    const val MIX = "KCL смесь"
    const val OFF_SPEC = "некондиция"

    val names: List<String> = listOf(
        WHITE,
        RED,
        MIX,
        OFF_SPEC,
    )

    const val OP_OPENING = "первичный остаток т"
    const val OP_INCOMING = "приход тонн"
    const val OP_OUTGOING = "расход тонн"

    val operations: List<String> = listOf(
        OP_OPENING,
        OP_INCOMING,
        OP_OUTGOING,
    )

    /** Транспорт, которым приходит сырьё (только для операции «приход»). */
    const val TRANSPORT_HOPPER = "хоппер"
    const val TRANSPORT_BELAZ = "белаз"

    val incomingTransports: List<String> = listOf(
        TRANSPORT_HOPPER,
        TRANSPORT_BELAZ,
    )

    /** Пропорции замеса: 1 часть KCL белый к N частям KCL красный. */
    val mixRatios: List<String> = (2..10).map { "1/$it" }
}
