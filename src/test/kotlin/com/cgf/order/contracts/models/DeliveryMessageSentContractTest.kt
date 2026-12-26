package com.cgf.order.contracts.models

import com.cgf.location.contracts.models.PositionFreeSchema
import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A message of the delivery was sent (S3 plan 2): a phrase of the closed catalogue, from the courier to the customer or
 * back, or an automatic one. notification-service turns it into a push to the recipient. Only the identifier of the
 * phrase travels: each phone reads it in the language of its own user, so no language is stored anywhere.
 */
class DeliveryMessageSentContractTest {

    @Test
    fun `a message round-trips with its phrase, sender, recipient and priority`() {
        val written = DeliveryMessageSentEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setMessageId(MESSAGE_ID)
            .setPhraseId("COURIER_AT_GATE")
            .setSenderRole("COURIER")
            .setRecipientId(CUSTOMER_ID)
            .setPriority(false)
            .setSentAt(SENT_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(MESSAGE_ID, read.messageId)
        assertEquals("COURIER_AT_GATE", read.phraseId)
        assertEquals("COURIER", read.senderRole)
        assertEquals(CUSTOMER_ID, read.recipientId)
        assertEquals(false, read.priority)
        assertNull(read.landmarkId)
        assertEquals(SENT_AT, read.sentAt)
    }

    /** The meeting point is proposed with its landmark, so that the phone shows the photo and the name of its sign. */
    @Test
    fun `a priority message about a meeting point carries its landmark`() {
        val written = DeliveryMessageSentEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setMessageId(MESSAGE_ID)
            .setPhraseId("AUTO_MEETING_POINT")
            .setSenderRole("COURIER")
            .setRecipientId(CUSTOMER_ID)
            .setPriority(true)
            .setLandmarkId(LANDMARK_ID)
            .setSentAt(SENT_AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(true, read.priority)
        assertEquals(LANDMARK_ID, read.landmarkId)
    }

    /** A phrase or a role added later must not dead-letter readers that have not upgraded. */
    @Test
    fun `phraseId and senderRole are strings, never enums`() {
        val schema = DeliveryMessageSentEvent.getClassSchema()

        assertEquals(Schema.Type.STRING, schema.getField("phraseId").schema().type)
        assertEquals(Schema.Type.STRING, schema.getField("senderRole").schema().type)
    }

    @Test
    fun `the landmark is optional and defaults to null`() {
        val field = DeliveryMessageSentEvent.getClassSchema().getField("landmarkId")

        assertEquals(Schema.Type.UNION, field.schema().type)
        assertEquals(Schema.Type.NULL, field.schema().types.first().type)
        assertEquals(JsonProperties.NULL_VALUE, field.defaultVal())
    }

    @Test
    fun `every other field is required and the message carries no position`() {
        val schema = DeliveryMessageSentEvent.getClassSchema()

        listOf("deliveryId", "orderId", "messageId", "phraseId", "senderRole", "recipientId", "priority", "sentAt")
            .forEach { name ->
                val field = schema.getField(name)
                assertEquals(false, field.schema().type == Schema.Type.UNION, "$name is not nullable")
                assertEquals(false, field.hasDefaultValue(), "$name has no default")
            }
        assertEquals(Schema.Type.BOOLEAN, schema.getField("priority").schema().type)
        assertEquals("timestamp-millis", schema.getField("sentAt").schema().logicalType.name)
        PositionFreeSchema.assertCarriesNone(schema)
    }

    private companion object {
        const val MESSAGE_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc"
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val LANDMARK_ID = "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"
        val SENT_AT: Instant = Instant.parse("2026-12-26T12:01:00.654Z")
    }
}
