package com.cgf.order.contracts.models

import org.apache.avro.Schema
import org.apache.avro.SchemaCompatibility
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType
import org.apache.avro.generic.GenericData
import org.apache.avro.generic.GenericDatumReader
import org.apache.avro.generic.GenericRecord
import org.apache.avro.specific.SpecificDatumReader
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * DeliveryCourierApproachingEvent and DeliveryCourierArrivedDestinationEvent gained an optional `recipientId` and a
 * `forRecipient` (2.10.0, S3 plan 3): the person to tell when the order was placed for someone else. delivery-service and
 * notification-service are released on different days, so both directions must hold for each: a reader on the new
 * contract meets events written by 2.9.0, and a reader still on 2.9.0 meets events carrying the fields.
 * The 2.9.0 schemas are frozen copies of the released ones: never edit them.
 */
class DeliveryCourierRecipientCompatibilityTest {

    private val approachingReleased = FrozenContract.schema("DeliveryCourierApproachingEvent-2.9.0.avsc")
    private val arrivedReleased = FrozenContract.schema("DeliveryCourierArrivedDestinationEvent-2.9.0.avsc")

    @Test
    fun `the new reader reads an approach written without a recipient, and it is not for someone else`() {
        val current = DeliveryCourierApproachingEvent.getClassSchema()
        assertCompatible(reader = current, writer = approachingReleased)
        val writtenBefore = GenericData.Record(approachingReleased).apply {
            put("deliveryId", "delivery-1")
            put("orderId", "order-1")
            put("customerId", CUSTOMER_ID)
            put("courierId", COURIER_ID)
            put("occurredAt", OCCURRED_AT.toEpochMilli())
        }

        val read = SpecificDatumReader<DeliveryCourierApproachingEvent>(approachingReleased, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(writtenBefore)))

        assertEquals("delivery-1", read.deliveryId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(OCCURRED_AT, read.occurredAt)
        assertNull(read.recipientId)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the 2_9_0 reader ignores the recipient of an approach`() {
        val current = DeliveryCourierApproachingEvent.getClassSchema()
        assertCompatible(reader = approachingReleased, writer = current)
        val written = DeliveryCourierApproachingEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setOccurredAt(OCCURRED_AT)
            .setRecipientId(RECIPIENT_ID)
            .setForRecipient(true)
            .build()
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(written))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, approachingReleased).read(null, decoder)

        assertEquals("delivery-1", read["deliveryId"].toString())
        assertEquals(CUSTOMER_ID, read["customerId"].toString())
        assertEquals(OCCURRED_AT.toEpochMilli(), read["occurredAt"])
        assertIgnoresTheRecipient(read, decoder.isEnd)
    }

    @Test
    fun `the new reader reads an arrival written without a recipient, and it is not for someone else`() {
        val current = DeliveryCourierArrivedDestinationEvent.getClassSchema()
        assertCompatible(reader = current, writer = arrivedReleased)
        val writtenBefore = GenericData.Record(arrivedReleased).apply {
            put("deliveryId", "delivery-1")
            put("orderId", "order-1")
            put("customerId", CUSTOMER_ID)
            put("courierId", COURIER_ID)
            put("arrivedAtDestinationAt", OCCURRED_AT.toEpochMilli())
        }

        val read = SpecificDatumReader<DeliveryCourierArrivedDestinationEvent>(arrivedReleased, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(writtenBefore)))

        assertEquals("delivery-1", read.deliveryId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(OCCURRED_AT, read.arrivedAtDestinationAt)
        assertNull(read.recipientId)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the 2_9_0 reader ignores the recipient of an arrival`() {
        val current = DeliveryCourierArrivedDestinationEvent.getClassSchema()
        assertCompatible(reader = arrivedReleased, writer = current)
        val written = DeliveryCourierArrivedDestinationEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(OCCURRED_AT)
            .setRecipientId(RECIPIENT_ID)
            .setForRecipient(true)
            .build()
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(written))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, arrivedReleased).read(null, decoder)

        assertEquals("delivery-1", read["deliveryId"].toString())
        assertEquals(CUSTOMER_ID, read["customerId"].toString())
        assertEquals(OCCURRED_AT.toEpochMilli(), read["arrivedAtDestinationAt"])
        assertIgnoresTheRecipient(read, decoder.isEnd)
    }

    private fun assertCompatible(reader: Schema, writer: Schema) = assertEquals(
        SchemaCompatibilityType.COMPATIBLE,
        SchemaCompatibility.checkReaderWriterCompatibility(reader, writer).type,
    )

    private fun assertIgnoresTheRecipient(read: GenericRecord, streamConsumed: Boolean) {
        assertNull(read.schema.getField("recipientId"), "the 2.9.0 reader does not know the new fields")
        assertNull(read.schema.getField("forRecipient"), "the 2.9.0 reader does not know the new fields")
        assertTrue(streamConsumed, "the 2.9.0 reader must consume the fields it ignores, not leave them in the stream")
    }

    private companion object {
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        const val RECIPIENT_ID = "44444444-4444-4444-4444-444444444444"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-27T11:55:00.321Z")
    }
}
