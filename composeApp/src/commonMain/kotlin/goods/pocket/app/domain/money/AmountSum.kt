package goods.pocket.app.domain.money

/** Null represents a total outside the integer range, without changing the stored amounts. */
fun Iterable<Long>.sumAmountsOrNull(): Long? {
    var total = 0L
    for (amount in this) {
        total = total.plusAmountOrNull(amount) ?: return null
    }
    return total
}

internal fun Long?.plusAmountOrNull(amount: Long): Long? {
    val total = this ?: return null
    if (amount > 0 && total > Long.MAX_VALUE - amount) return null
    if (amount < 0 && total < Long.MIN_VALUE - amount) return null
    return total + amount
}
