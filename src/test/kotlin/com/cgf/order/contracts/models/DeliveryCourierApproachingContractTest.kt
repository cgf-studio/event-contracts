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
 * The courier's position passed 400 m from the destination (S3 plan 2), once per delivery. notification-service turns it
 * into the pre-alert of the customer. The 400 m is the rule of delivery-service: the event carries no distance and no
 * position, only the fact and its time.
 */
class DeliveryCourierApproachingContractTest {

    @Test
    fun `an approach round-trips with its delivery, order, customer, courier and time`() {
        val written = DeliveryCourierApproachingEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(OCCURRED_AT, read.occurredAt)
    }

    @Test
    fun `an approach carries no distance and no position`() {
        val schema = DeliveryCourierApproachingEvent.getClassSchema()
        val fieldNames = schema.fields.map { it.name().lowercase() }

        assertTrue(fieldNames.none { "distance" in it || "meters" in it }, "no distance in $fieldNames")
        PositionFreeSchema.assertCarriesNone(schema)
    }

    @Test
    fun `every field is required, none is nullable and none has a default`() {
        val schema = DeliveryCourierApproachingEvent.getClassSchema()

        listOf("deliveryId", "orderId", "customerId", "courierId", "occurredAt").forEach { name ->
            val field = schema.getField(name)
            assertEquals(false, field.schema().type == Schema.Type.UNION, "$name is not nullable")
            assertEquals(false, field.hasDefaultValue(), "$name has no default")
        }
        assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name)
    }

    @Test
    fun `an approach for someone else names the recipient to tell`() {
        val written = approach().setRecipientId(RECIPIENT_ID).setForRecipient(true).build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(RECIPIENT_ID, read.recipientId)
        assertEquals(true, read.forRecipient)
    }

    /** The recipient's account was erased: nobody is told, and the customer who ordered is never the one to tell. */
    @Test
    fun `an approach whose recipient was erased stays marked for someone else, with no recipient`() {
        val written = approach().setRecipientId(null).setForRecipient(true).build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertNull(read.recipientId)
        assertEquals(true, read.forRecipient)
    }

    @Test
    fun `an approach of an order placed for oneself has no recipient and is not for someone else`() {
        val read = AvroRoundTrip.of(approach().build())

        assertNull(read.recipientId)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the recipient is an optional string defaulting to null, and forRecipient a boolean defaulting to false`() {
        val schema = DeliveryCourierApproachingEvent.getClassSchema()

        val recipientId = schema.getField("recipientId")
        assertEquals(Schema.Type.UNION, recipientId.schema().type)
        assertEquals(Schema.Type.NULL, recipientId.schema().types.first().type)
        assertEquals(Schema.Type.STRING, recipientId.schema().types[1].type)
        assertEquals(JsonProperties.NULL_VALUE, recipientId.defaultVal())
        val forRecipient = schema.getField("forRecipient")
        assertEquals(Schema.Type.BOOLEAN, forRecipient.schema().type)
        assertEquals(false, forRecipient.defaultVal())
    }

    private fun approach(): DeliveryCourierApproachingEvent.Builder = DeliveryCourierApproachingEvent.newBuilder()
        .setDeliveryId("delivery-1")
        .setOrderId("order-1")
        .setCustomerId(CUSTOMER_ID)
        .setCourierId(COURIER_ID)
        .setOccurredAt(OCCURRED_AT)

    private companion object {
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        const val RECIPIENT_ID = "44444444-4444-4444-4444-444444444444"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-26T11:55:00.321Z")
    }
}
