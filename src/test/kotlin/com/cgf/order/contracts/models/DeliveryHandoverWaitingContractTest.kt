package com.cgf.order.contracts.models

import com.cgf.location.contracts.models.PositionFreeSchema
import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The courier is at the destination and the handover did not happen (S3 plan 2): after 5 minutes the customer has not
 * answered (delivery.handover-unanswered.v1, support calls him), after 10 the customer is unreachable
 * (delivery.handover-unreachable.v1, the courier's button unlocks and support is warned). The two carry the same facts,
 * the attempts made so far among them, so that support reads what was tried without asking the courier.
 */
class DeliveryHandoverWaitingContractTest {

    @Test
    fun `an unanswered handover round-trips with the attempts made`() {
        val written = DeliveryHandoverUnansweredEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(ATTEMPTS)
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(ARRIVED_AT, read.arrivedAtDestinationAt)
        assertEquals(ATTEMPTS, read.attempts)
        assertEquals(OCCURRED_AT, read.occurredAt)
    }

    @Test
    fun `an unreachable handover round-trips with the attempts made`() {
        val written = DeliveryHandoverUnreachableEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(ATTEMPTS)
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(ARRIVED_AT, read.arrivedAtDestinationAt)
        assertEquals(ATTEMPTS, read.attempts)
        assertEquals(OCCURRED_AT, read.occurredAt)
    }

    /** A courier who tried nothing is a fact support needs: the list is required, and may be empty. */
    @Test
    fun `a handover with no attempt made keeps an empty list`() {
        val written = DeliveryHandoverUnreachableEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(emptyList())
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertTrue(read.attempts.isEmpty())
    }

    @Test
    fun `both events carry the same fields, with the attempts as a list of the shared ContactAttempt`() {
        val expected = REQUIRED_FIELDS + OPTIONAL_FIELDS

        listOf(DeliveryHandoverUnansweredEvent.getClassSchema(), DeliveryHandoverUnreachableEvent.getClassSchema())
            .forEach { schema ->
                assertEquals(expected, schema.fields.map { it.name() }, schema.name)
                val attempts = schema.getField("attempts").schema()
                assertEquals(Schema.Type.ARRAY, attempts.type, schema.name)
                assertEquals(ContactAttempt.getClassSchema().fullName, attempts.elementType.fullName, schema.name)
                assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name, schema.name)
                assertEquals(
                    "timestamp-millis", schema.getField("arrivedAtDestinationAt").schema().logicalType.name, schema.name,
                )
            }
    }

    @Test
    fun `every field but the landmark is required, none is nullable and none has a default, and no position travels`() {
        listOf(DeliveryHandoverUnansweredEvent.getClassSchema(), DeliveryHandoverUnreachableEvent.getClassSchema())
            .forEach { schema ->
                REQUIRED_FIELDS.forEach { name ->
                    val field = schema.getField(name)
                    assertEquals(false, field.schema().type == Schema.Type.UNION, "${schema.name}.$name is not nullable")
                    assertEquals(false, field.hasDefaultValue(), "${schema.name}.$name has no default")
                }
                PositionFreeSchema.assertCarriesNone(schema)
            }
    }

    /** Where the courier waits is for support: a destination with no landmark is a destination without one, not an error. */
    @Test
    fun `the landmark is an optional pair of strings defaulting to null`() {
        listOf(DeliveryHandoverUnansweredEvent.getClassSchema(), DeliveryHandoverUnreachableEvent.getClassSchema())
            .forEach { schema ->
                OPTIONAL_FIELDS.forEach { name ->
                    val field = schema.getField(name)
                    assertEquals(Schema.Type.UNION, field.schema().type, "${schema.name}.$name is a union")
                    assertEquals(Schema.Type.NULL, field.schema().types.first().type, "${schema.name}.$name accepts null")
                    assertEquals(Schema.Type.STRING, field.schema().types[1].type, "${schema.name}.$name is a string")
                    assertEquals(JsonProperties.NULL_VALUE, field.defaultVal(), "${schema.name}.$name defaults to null")
                }
            }
    }

    @Test
    fun `an unanswered handover keeps the landmark where the courier waits`() {
        val written = DeliveryHandoverUnansweredEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(ATTEMPTS)
            .setOccurredAt(OCCURRED_AT)
            .setLandmarkId("lm_3f2a")
            .setLandmarkName("Station Total")
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("lm_3f2a", read.landmarkId)
        assertEquals("Station Total", read.landmarkName)
    }

    @Test
    fun `an unreachable handover keeps the landmark where the courier waits`() {
        val written = DeliveryHandoverUnreachableEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .setAttempts(ATTEMPTS)
            .setOccurredAt(OCCURRED_AT)
            .setLandmarkId("lm_3f2a")
            .setLandmarkName("Station Total")
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("lm_3f2a", read.landmarkId)
        assertEquals("Station Total", read.landmarkName)
    }

    @Test
    fun `a handover of a destination with no landmark carries none`() {
        val read = AvroRoundTrip.of(
            DeliveryHandoverUnreachableEvent.newBuilder()
                .setDeliveryId("delivery-1")
                .setOrderId("order-1")
                .setCustomerId(CUSTOMER_ID)
                .setCourierId(COURIER_ID)
                .setArrivedAtDestinationAt(ARRIVED_AT)
                .setAttempts(ATTEMPTS)
                .setOccurredAt(OCCURRED_AT)
                .build(),
        )

        assertNull(read.landmarkId)
        assertNull(read.landmarkName)
    }

    private companion object {
        val REQUIRED_FIELDS = listOf(
            "deliveryId", "orderId", "customerId", "courierId", "arrivedAtDestinationAt", "attempts", "occurredAt",
        )
        val OPTIONAL_FIELDS = listOf("landmarkId", "landmarkName")
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        val ARRIVED_AT: Instant = Instant.parse("2026-12-26T12:00:00.123Z")
        val OCCURRED_AT: Instant = Instant.parse("2026-12-26T12:05:00.456Z")
        val ATTEMPTS: List<ContactAttempt> = listOf(
            ContactAttempt.newBuilder()
                .setAttemptId("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb")
                .setChannel("RING")
                .setAt(Instant.parse("2026-12-26T12:01:00.000Z"))
                .build(),
            ContactAttempt.newBuilder()
                .setAttemptId("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbc")
                .setChannel("MEETING_POINT")
                .setLandmarkId("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee")
                .setAt(Instant.parse("2026-12-26T12:03:00.000Z"))
                .build(),
        )
    }
}
