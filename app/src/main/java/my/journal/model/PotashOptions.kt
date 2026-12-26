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

    /**
     * Пропорции замеса: N частей KCL белый к 1 части KCL красный
     * (2/1, 3/1, 4/1, 5/1 … 10/1). Вводится масса белого, красный считается из пропорции.
     */
    val mixRatios: List<String> = (2..10).map { "$it/1" }
}
