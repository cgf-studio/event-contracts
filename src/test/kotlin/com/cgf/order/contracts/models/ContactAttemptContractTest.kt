package com.cgf.order.contracts.models

import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * One try of the courier to reach the customer at the destination (S3 plan 2). delivery-service records it with its own
 * clock and sends the list on delivery.failed.v1, delivery.handover-unanswered.v1 and delivery.handover-unreachable.v1,
 * so that support reads what was tried without asking the courier.
 */
class ContactAttemptContractTest {

    @Test
    fun `an attempt round-trips with its channel, landmark and server time`() {
        val written = ContactAttempt.newBuilder()
            .setAttemptId(ATTEMPT_ID)
            .setChannel("MEETING_POINT")
            .setLandmarkId(LANDMARK_ID)
            .setAt(AT)
            .build()

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(ATTEMPT_ID, read.attemptId)
        assertEquals("MEETING_POINT", read.channel)
        assertEquals(LANDMARK_ID, read.landmarkId)
        assertEquals(AT, read.at)
    }

    /** Only a meeting point is about a landmark: a ring, a call or a call logged by support names none. */
    @Test
    fun `an attempt that is not a meeting point carries no landmark`() {
        listOf("RING", "CALL", "SUPPORT_CALL").forEach { channel ->
            val written = ContactAttempt.newBuilder()
                .setAttemptId(ATTEMPT_ID)
                .setChannel(channel)
                .setAt(AT)
                .build()

            val read = AvroRoundTrip.of(written)

            assertEquals(written, read, channel)
            assertEquals(channel, read.channel)
            assertNull(read.landmarkId, channel)
        }
    }

    /** A channel added later must not dead-letter readers that have not upgraded. */
    @Test
    fun `channel is a string, never an enum`() {
        assertEquals(Schema.Type.STRING, ContactAttempt.getClassSchema().getField("channel").schema().type)
    }

    @Test
    fun `the landmark is optional and defaults to null`() {
        val field = ContactAttempt.getClassSchema().getField("landmarkId")

        assertEquals(Schema.Type.UNION, field.schema().type)
        assertEquals(Schema.Type.NULL, field.schema().types.first().type)
        assertEquals(JsonProperties.NULL_VALUE, field.defaultVal())
    }

    @Test
    fun `the identifier, the channel and the time are required`() {
        val schema = ContactAttempt.getClassSchema()

        assertEquals(Schema.Type.STRING, schema.getField("attemptId").schema().type)
        assertEquals(Schema.Type.STRING, schema.getField("channel").schema().type)
        assertEquals(Schema.Type.LONG, schema.getField("at").schema().type)
        assertEquals("timestamp-millis", schema.getField("at").schema().logicalType.name)
    }

    private companion object {
        const val ATTEMPT_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        const val LANDMARK_ID = "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"
        val AT: Instant = Instant.parse("2026-12-26T12:30:00.456Z")
    }
}
