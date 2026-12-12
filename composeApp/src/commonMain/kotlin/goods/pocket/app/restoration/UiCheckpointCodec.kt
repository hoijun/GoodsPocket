package goods.pocket.app.restoration

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.snapshots.SnapshotMutableState
import androidx.compose.runtime.structuralEqualityPolicy

/** Versioned, platform-independent representation of values produced by Compose Savers. */
internal object UiCheckpointCodec {
    private const val HEADER = "GoodsPocketUi:1:"
    private const val MAX_LENGTH = 1_000_000
    private const val MAX_DEPTH = 64

    fun supports(value: Any?): Boolean = supports(value, 0)

    private fun supports(value: Any?, depth: Int): Boolean = depth <= MAX_DEPTH &&
        when (value) {
            null, is String, is Boolean, is Int, is Long, is Float, is Double,
            is Byte, is Short,
            -> true
            is List<*> -> value.all { supports(it, depth + 1) }
            is Map<*, *> -> value.all { (key, item) -> key is String && supports(item, depth + 1) }
            is SnapshotMutableState<*> -> policy(value) != null && supports(value.value, depth + 1)
            else -> false
        }

    /** Native widget state restarts; portable drafts use explicit Savers. */
    fun encodePortable(values: Map<String, List<Any?>>): String = encode(
        values.filterValues { supports(it) },
    )

    fun encode(values: Map<String, List<Any?>>): String {
        require(supports(values)) { "Checkpoint contains a value without a supported Saver" }
        return buildString {
            append(HEADER)
            appendValue(values)
        }.also { require(it.length <= MAX_LENGTH) { "UI checkpoint exceeds the size limit" } }
    }

    fun decode(encoded: String?): Map<String, List<Any?>>? {
        if (encoded == null ||
            !encoded.startsWith(HEADER) ||
            encoded.length > MAX_LENGTH
        ) {
            return null
        }
        return try {
            val reader = Reader(encoded, HEADER.length)
            val value = reader.read(0) as? Map<*, *> ?: return null
            if (!reader.isFinished ||
                value.any { it.key !is String || it.value !is List<*> }
            ) {
                return null
            }
            value.entries.associate { (key, items) ->
                checkNotNull(key as? String) to checkNotNull(items as? List<*>)
            }
        } catch (_: IllegalArgumentException) {
            // Unknown or damaged checkpoints are optional restoration data, never business data.
            null
        }
    }

    private fun StringBuilder.appendValue(value: Any?) {
        when (value) {
            null -> append('N')
            is Boolean -> append(if (value) 'T' else 'F')
            is String -> appendToken('S', value)
            is Int -> appendToken('I', value.toString())
            is Long -> appendToken('J', value.toString())
            is Float -> appendToken('R', value.toString())
            is Double -> appendToken('D', value.toString())
            is Byte -> appendToken('B', value.toString())
            is Short -> appendToken('H', value.toString())
            is List<*> -> {
                append('L').append(value.size).append(':')
                value.forEach { appendValue(it) }
            }
            is Map<*, *> -> {
                append('M').append(value.size).append(':')
                value.forEach { (key, item) ->
                    appendValue(key)
                    appendValue(item)
                }
            }
            is SnapshotMutableState<*> -> {
                append('V').append(checkNotNull(policy(value)))
                appendValue(value.value)
            }
            else -> error("Unsupported checkpoint value")
        }
    }

    private fun StringBuilder.appendToken(tag: Char, value: String) {
        append(tag).append(value.length).append(':').append(value)
    }

    private fun policy(value: SnapshotMutableState<*>): Char? = when (value.policy) {
        structuralEqualityPolicy<Any?>() -> 'S'
        referentialEqualityPolicy<Any?>() -> 'R'
        neverEqualPolicy<Any?>() -> 'N'
        else -> null
    }

    private class Reader(private val source: String, private var position: Int) {
        val isFinished: Boolean get() = position == source.length

        fun read(depth: Int): Any? {
            require(depth <= MAX_DEPTH && position < source.length)
            return when (source[position++]) {
                'N' -> null
                'T' -> true
                'F' -> false
                'S' -> token()
                'I' -> token().toInt()
                'J' -> token().toLong()
                'R' -> token().toFloat()
                'D' -> token().toDouble()
                'B' -> token().toByte()
                'H' -> token().toShort()
                'L' -> List(count()) { read(depth + 1) }
                'M' -> buildMap {
                    repeat(this@Reader.count()) {
                        val key = read(depth + 1)
                        require(key is String && !containsKey(key))
                        put(key, read(depth + 1))
                    }
                }
                'V' -> {
                    require(position < source.length)
                    val policy = when (source[position++]) {
                        'S' -> structuralEqualityPolicy<Any?>()
                        'R' -> referentialEqualityPolicy<Any?>()
                        'N' -> neverEqualPolicy<Any?>()
                        else -> throw IllegalArgumentException("Unknown state policy")
                    }
                    mutableStateOf(read(depth + 1), policy)
                }
                else -> throw IllegalArgumentException("Unknown checkpoint value")
            }
        }

        private fun count(): Int {
            val end = source.indexOf(':', position)
            require(end >= position && end - position <= 7)
            val count = source.substring(position, end).toInt()
            position = end + 1
            require(count in 0..MAX_LENGTH && count <= source.length - position)
            return count
        }

        private fun token(): String {
            val length = count()
            return source.substring(position, position + length).also { position += length }
        }
    }
}
