package com.aol.moneytracker.presentation.components

import com.aol.moneytracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionRichMetaCodecTest {
    @Test
    fun legacyTransactionWithoutMetadataDoesNotGainInventedItemsOrLocation() {
        val details = TransactionRichMetaCodec.decodeOrDefault(
            rawNote = "",
            title = "Coffee",
            amount = 55_000L,
            categoryId = "food",
            type = TransactionType.EXPENSE
        )

        assertEquals(emptyList<PurchasedItem>(), details.items)
        assertNull(details.location)
        assertEquals("", details.plainNote)
    }
}
