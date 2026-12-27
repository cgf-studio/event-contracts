package com.cgf.order.contracts.models

import org.apache.avro.Schema
import org.apache.avro.SchemaCompatibility
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType
import org.apache.avro.generic.GenericData
import org.apache.avro.generic.GenericDatumReader
import org.apache.avro.generic.GenericRecord
import org.apache.avro.specific.SpecificDatumReader
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * OrderReadyForPickupEvent gained an optional `recipientId` and `forRecipient` (2.10.0, S3 plan 3). order-service and
 * the readers of order.ready.v1 are released on different days, so both directions must hold: a reader on the new
 * contract meets events written by 2.9.0, and a reader still on 2.9.0 meets events carrying the fields.
 * The 2.9.0 schema is a frozen copy of the released one, and OrderStatus has not changed since the 2.7.0 copy: never
 * edit them.
 */
class OrderReadyForPickupCompatibilityTest {

    /** The released event names OrderStatus without defining it: the parser must know it first. */
    private val released: Schema =
        FrozenContract.schema("OrderReadyForPickupEvent-2.9.0.avsc", "OrderStatus-2.7.0.avsc")
    private val current: Schema = OrderReadyForPickupEvent.getClassSchema()

    @Test
    fun `the new reader reads an event written without a recipient, and it is not for someone else`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released).type,
        )
        val writtenBefore = GenericData.Record(released).apply {
            put("orderId", "order-1")
            put("restaurantId", RESTAURANT_ID.toString())
            put("customerId", CUSTOMER_ID.toString())
            put("status", GenericData.EnumSymbol(released.getField("status").schema().types[1], "READY_FOR_PICKUP"))
        }

        val read = SpecificDatumReader<OrderReadyForPickupEvent>(released, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(writtenBefore)))

        assertEquals("order-1", read.orderId)
        assertEquals(RESTAURANT_ID, read.restaurantId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(OrderStatus.READY_FOR_PICKUP, read.status)
        assertNull(read.recipientId)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the 2_9_0 reader ignores the recipient`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released, current).type,
        )
        val written = OrderReadyForPickupEvent.newBuilder()
            .setOrderId("order-1")
            .setRestaurantId(RESTAURANT_ID)
            .setCustomerId(CUSTOMER_ID)
            .setStatus(OrderStatus.READY_FOR_PICKUP)
            .setRecipientId(UUID.fromString("44444444-4444-4444-4444-444444444444"))
            .setForRecipient(true)
            .build()
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(written))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released).read(null, decoder)

        assertEquals("order-1", read["orderId"].toString())
        assertEquals(RESTAURANT_ID.toString(), read["restaurantId"].toString())
        assertEquals(CUSTOMER_ID.toString(), read["customerId"].toString())
        assertEquals("READY_FOR_PICKUP", read["status"].toString())
        assertNull(read.schema.getField("recipientId"), "the 2.9.0 reader does not know the new fields")
        assertNull(read.schema.getField("forRecipient"), "the 2.9.0 reader does not know the new fields")
        assertTrue(decoder.isEnd, "the 2.9.0 reader must consume the fields it ignores, not leave them in the stream")
    }

    private companion object {
        val RESTAURANT_ID: UUID = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val CUSTOMER_ID: UUID = UUID.fromString("22222222-2222-2222-2222-222222222222")
    }
}
