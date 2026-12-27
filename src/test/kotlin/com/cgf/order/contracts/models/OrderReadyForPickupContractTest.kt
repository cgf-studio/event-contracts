package com.cgf.order.contracts.models

import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The restaurant says the order is ready (order.ready.v1). Since 2.10.0 the event also says who the order is for when it
 * was placed for someone else (S3 plan 3), so that the pre-pickup news goes to the recipient and never to the customer
 * who ordered. `forRecipient` survives the erasure of the recipient's account, where `recipientId` does not.
 */
class OrderReadyForPickupContractTest {

    @Test
    fun `an order for someone else names its recipient`() {
        val written = readyEvent().setRecipientId(RECIPIENT_ID).setForRecipient(true).build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(RECIPIENT_ID, read.recipientId)
        assertEquals(true, read.forRecipient)
    }

    /** The recipient's account was erased: nobody is told, and the customer who ordered is never the one to tell. */
    @Test
    fun `an order whose recipient was erased stays marked for someone else, with no recipient`() {
        val written = readyEvent().setRecipientId(null).setForRecipient(true).build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertNull(read.recipientId)
        assertEquals(true, read.forRecipient)
    }

    @Test
    fun `an order the customer placed for themselves has no recipient and is not for someone else`() {
        val written = readyEvent().build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertNull(read.recipientId)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the recipient is an optional user id defaulting to null, and forRecipient a boolean defaulting to false`() {
        val schema = OrderReadyForPickupEvent.getClassSchema()

        val recipientId = schema.getField("recipientId")
        assertEquals(Schema.Type.UNION, recipientId.schema().type)
        assertEquals(Schema.Type.NULL, recipientId.schema().types.first().type)
        assertEquals("uuid", recipientId.schema().types[1].logicalType.name)
        assertEquals(JsonProperties.NULL_VALUE, recipientId.defaultVal())

        val forRecipient = schema.getField("forRecipient")
        assertEquals(Schema.Type.BOOLEAN, forRecipient.schema().type)
        assertEquals(false, forRecipient.defaultVal())
    }

    private fun readyEvent(): OrderReadyForPickupEvent.Builder = OrderReadyForPickupEvent.newBuilder()
        .setOrderId("order-1")
        .setRestaurantId(RESTAURANT_ID)
        .setCustomerId(CUSTOMER_ID)
        .setStatus(OrderStatus.READY_FOR_PICKUP)

    private companion object {
        val RESTAURANT_ID: UUID = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val CUSTOMER_ID: UUID = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val RECIPIENT_ID: UUID = UUID.fromString("44444444-4444-4444-4444-444444444444")
    }
}
