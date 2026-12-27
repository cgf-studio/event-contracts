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
 * DeliveryHandoverUnansweredEvent and DeliveryHandoverUnreachableEvent gained an optional `landmarkId` and
 * `landmarkName` (2.10.0, S3 plan 3): where the courier waits, for support. delivery-service and its readers are
 * released on different days, so both directions must hold for each: a reader on the new contract meets events written
 * by 2.9.0, and a reader still on 2.9.0 meets events carrying the landmark.
 * The 2.9.0 schemas, and the ContactAttempt they name, are frozen copies of the released ones: never edit them.
 */
class DeliveryHandoverLandmarkCompatibilityTest {

    /** The released events name ContactAttempt without defining it: the parser must know it first. */
    private val unansweredReleased =
        FrozenContract.schema("DeliveryHandoverUnansweredEvent-2.9.0.avsc", "ContactAttempt-2.9.0.avsc")
    private val unreachableReleased =
        FrozenContract.schema("DeliveryHandoverUnreachableEvent-2.9.0.avsc", "ContactAttempt-2.9.0.avsc")

    @Test
    fun `the new reader reads an unanswered handover written without a landmark`() {
        val current = DeliveryHandoverUnansweredEvent.getClassSchema()
        assertCompatible(reader = current, writer = unansweredReleased)

        val read = SpecificDatumReader<DeliveryHandoverUnansweredEvent>(unansweredReleased, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(writtenBy290(unansweredReleased))))

        assertEquals("delivery-1", read.deliveryId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(ARRIVED_AT, read.arrivedAtDestinationAt)
        assertEquals(listOf("RING"), read.attempts.map { it.channel })
        assertEquals(OCCURRED_AT, read.occurredAt)
        assertNull(read.landmarkId)
        assertNull(read.landmarkName)
    }

    @Test
    fun `the 2_9_0 reader ignores the landmark of an unanswered handover`() {
        val current = DeliveryHandoverUnansweredEvent.getClassSchema()
        assertCompatible(reader = unansweredReleased, writer = current)
        val written = DeliveryHandoverUnansweredEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(listOf(ringAttempt()))
            .setOccurredAt(OCCURRED_AT)
            .setLandmarkId("lm_3f2a")
            .setLandmarkName("Station Total")
            .build()
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(written))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, unansweredReleased).read(null, decoder)

        assertEquals("delivery-1", read["deliveryId"].toString())
        assertEquals(OCCURRED_AT.toEpochMilli(), read["occurredAt"])
        assertIgnoresTheLandmark(read, decoder.isEnd)
    }

    @Test
    fun `the new reader reads an unreachable handover written without a landmark`() {
        val current = DeliveryHandoverUnreachableEvent.getClassSchema()
        assertCompatible(reader = current, writer = unreachableReleased)

        val read = SpecificDatumReader<DeliveryHandoverUnreachableEvent>(unreachableReleased, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(writtenBy290(unreachableReleased))))

        assertEquals("delivery-1", read.deliveryId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(ARRIVED_AT, read.arrivedAtDestinationAt)
        assertEquals(listOf("RING"), read.attempts.map { it.channel })
        assertEquals(OCCURRED_AT, read.occurredAt)
        assertNull(read.landmarkId)
        assertNull(read.landmarkName)
    }

    @Test
    fun `the 2_9_0 reader ignores the landmark of an unreachable handover`() {
        val current = DeliveryHandoverUnreachableEvent.getClassSchema()
        assertCompatible(reader = unreachableReleased, writer = current)
        val written = DeliveryHandoverUnreachableEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(listOf(ringAttempt()))
            .setOccurredAt(OCCURRED_AT)
            .setLandmarkId("lm_3f2a")
            .setLandmarkName("Station Total")
            .build()
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(written))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, unreachableReleased).read(null, decoder)

        assertEquals("delivery-1", read["deliveryId"].toString())
        assertEquals(OCCURRED_AT.toEpochMilli(), read["occurredAt"])
        assertIgnoresTheLandmark(read, decoder.isEnd)
    }

    /** What a 2.9.0 producer wrote: built against the frozen schema, so that it can never gain a field by accident. */
    private fun writtenBy290(released: Schema): GenericRecord {
        val attemptSchema = released.getField("attempts").schema().elementType
        val attempt = GenericData.Record(attemptSchema).apply {
            put("attemptId", ATTEMPT_ID)
            put("channel", "RING")
            put("landmarkId", null)
            put("at", ARRIVED_AT.plusSeconds(60).toEpochMilli())
        }
        return GenericData.Record(released).apply {
            put("deliveryId", "delivery-1")
            put("orderId", "order-1")
            put("customerId", CUSTOMER_ID)
            put("courierId", COURIER_ID)
            put("arrivedAtDestinationAt", ARRIVED_AT.toEpochMilli())
            put("attempts", listOf(attempt))
            put("occurredAt", OCCURRED_AT.toEpochMilli())
        }
    }

    private fun ringAttempt(): ContactAttempt = ContactAttempt.newBuilder()
        .setAttemptId(ATTEMPT_ID)
        .setChannel("RING")
        .setAt(ARRIVED_AT.plusSeconds(60))
        .build()

    private fun assertCompatible(reader: Schema, writer: Schema) = assertEquals(
        SchemaCompatibilityType.COMPATIBLE,
        SchemaCompatibility.checkReaderWriterCompatibility(reader, writer).type,
    )

    private fun assertIgnoresTheLandmark(read: GenericRecord, streamConsumed: Boolean) {
        assertNull(read.schema.getField("landmarkId"), "the 2.9.0 reader does not know the new fields")
        assertNull(read.schema.getField("landmarkName"), "the 2.9.0 reader does not know the new fields")
        assertTrue(streamConsumed, "the 2.9.0 reader must consume the fields it ignores, not leave them in the stream")
    }

    private companion object {
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        const val ATTEMPT_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        val ARRIVED_AT: Instant = Instant.parse("2026-12-27T12:00:00.123Z")
        val OCCURRED_AT: Instant = Instant.parse("2026-12-27T12:05:00.456Z")
    }
}
