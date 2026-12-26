package com.cgf.order.contracts.models

import com.cgf.location.contracts.models.PositionFreeSchema
import org.apache.avro.Schema
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The courier said he is at the destination (S3 plan 2). It starts the waiting ladder: notification-service tells the
 * customer, and delivery-service arms its two deadlines. It says when, never where: no position travels on this topic.
 */
class DeliveryCourierArrivedDestinationContractTest {

    @Test
    fun `an arrival round-trips with its delivery, order, customer, courier and time`() {
        val written = DeliveryCourierArrivedDestinationEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setArrivedAtDestinationAt(ARRIVED_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(ARRIVED_AT, read.arrivedAtDestinationAt)
    }

    @Test
    fun `the time is a timestamp in milliseconds and the arrival carries no position`() {
        val schema = DeliveryCourierArrivedDestinationEvent.getClassSchema()

        assertEquals(Schema.Type.LONG, schema.getField("arrivedAtDestinationAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("arrivedAtDestinationAt").schema().logicalType.name)
        PositionFreeSchema.assertCarriesNone(schema)
    }

    /** A reader reacts to every one of these fields: none may be absent, so none is a null union and none has a default. */
    @Test
    fun `every field is required, none is nullable and none has a default`() {
        val schema = DeliveryCourierArrivedDestinationEvent.getClassSchema()

        listOf("deliveryId", "orderId", "customerId", "courierId", "arrivedAtDestinationAt").forEach { name ->
            val field = schema.getField(name)
            assertEquals(false, field.schema().type == Schema.Type.UNION, "$name is not nullable")
            assertEquals(false, field.hasDefaultValue(), "$name has no default")
        }
    }

    private companion object {
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        val ARRIVED_AT: Instant = Instant.parse("2026-12-26T12:00:00.123Z")
    }
}
