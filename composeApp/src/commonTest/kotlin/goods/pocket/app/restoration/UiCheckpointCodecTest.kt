package goods.pocket.app.restoration

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.snapshots.SnapshotMutableState
import androidx.compose.runtime.structuralEqualityPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class UiCheckpointCodecTest {
    @Test
    fun checkpointRoundTripRetainsNavigationDraftAndPrimitiveTypes() {
        val values = mapOf(
            "navigation" to listOf(listOf("Collection", "editor", "entry-1")),
            "draft" to listOf(listOf("한글 상품 📦", "name:with\nseparators", "")),
            "primitives" to
                listOf(null, true, false, 42, Long.MAX_VALUE, 1.25f, 2.5, 3.toByte(), 4.toShort()),
            "nested" to listOf(mapOf("one" to listOf("two", null))),
        )

        assertEquals(values, UiCheckpointCodec.decode(UiCheckpointCodec.encode(values)))
    }

    @Test
    fun composeMutableStateSaverValuesRetainTheirPolicyAndPayload() {
        val policies = listOf(
            structuralEqualityPolicy<Any?>(),
            referentialEqualityPolicy<Any?>(),
            neverEqualPolicy<Any?>(),
        )
        policies.forEach { policy ->
            val values = mapOf(
                "draft" to listOf(mutableStateOf<Any?>(listOf("unsaved", "42"), policy)),
            )
            val decoded = checkNotNull(UiCheckpointCodec.decode(UiCheckpointCodec.encode(values)))
            val state = decoded.getValue("draft").single() as SnapshotMutableState<*>
            assertEquals(listOf("unsaved", "42"), state.value)
            assertSame(policy, state.policy)
        }
    }

    @Test
    fun freshRegistryConsumesCheckpointExactlyOnceAndKeepsUncomposedEntries() {
        val original = SaveableStateRegistry(null, UiCheckpointCodec::supports)
        original.registerProvider("navigation") { listOf("Events") }
        original.registerProvider("later-editor") { mutableStateOf(listOf("unsaved")) }
        val encoded = UiCheckpointCodec.encode(original.performSave())
        val restored =
            SaveableStateRegistry(UiCheckpointCodec.decode(encoded), UiCheckpointCodec::supports)

        assertEquals(listOf("Events"), restored.consumeRestored("navigation"))
        assertNull(restored.consumeRestored("navigation"))
        val second = SaveableStateRegistry(
            UiCheckpointCodec.decode(UiCheckpointCodec.encode(restored.performSave())),
            UiCheckpointCodec::supports,
        )
        val draft = second.consumeRestored("later-editor") as SnapshotMutableState<*>
        assertEquals(listOf("unsaved"), draft.value)
    }

    @Test
    fun nativeWidgetStateIsOmittedWithoutDroppingPortableDrafts() {
        val values = mapOf(
            "sheet" to listOf(mutableStateOf(WidgetState.OPEN)),
            "draft" to listOf(listOf("unsaved")),
        )
        val decoded =
            checkNotNull(UiCheckpointCodec.decode(UiCheckpointCodec.encodePortable(values)))
        assertEquals(mapOf("draft" to listOf(listOf("unsaved"))), decoded)
    }

    private enum class WidgetState { OPEN }

    @Test
    fun obsoleteDamagedOrUnsupportedCheckpointsAreRejected() {
        assertNull(UiCheckpointCodec.decode(null))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:0:M0:"))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:1:M1:S20:truncated"))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:1:M0:garbage"))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:1:M1:I1:1L0:"))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:1:M2:S1:aL0:S1:bI1:1"))
        assertNull(UiCheckpointCodec.decode("GoodsPocketUi:1:L0:"))
        assertFalse(UiCheckpointCodec.supports(Any()))
        assertTrue(UiCheckpointCodec.supports(mutableStateOf(listOf("draft"))))
    }
}
