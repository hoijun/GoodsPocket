package goods.pocket.app.domain.money

/** 합계가 정수 범위를 벗어나면 이후 금액을 더해도 null을 유지한다. */
internal fun Long?.plusAmountOrNull(amount: Long): Long? {
    val total = this ?: return null
    if (amount > 0 && total > Long.MAX_VALUE - amount) return null
    if (amount < 0 && total < Long.MIN_VALUE - amount) return null
    return total + amount
}
