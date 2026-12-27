package com.cgf.location.contracts.models

import com.cgf.order.contracts.models.AvroRoundTrip
import org.apache.avro.Schema
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The owner of a place accepted or declined a request made with its code (S3 plan 3). The requester is told that the
 * request was answered, and nothing else: where the place is, whose it is and what its owner called it stay with
 * location-service, which shows the requester the place only once they have the right to.
 */
class PlaceRequestAnsweredContractTest {

    @Test
    fun `an answer carries neither coordinate nor label`() {
        PositionFreeSchema.assertCarriesNone(PlaceRequestAnsweredEvent.getClassSchema())
    }

    /** A declined request must not teach the requester whose place it was, nor which: the answer names neither. */
    @Test
    fun `an answer names neither the place nor its owner, nor anything of where it is`() {
        val fieldNames = PlaceRequestAnsweredEvent.getClassSchema().fields.map { it.name() }

        assertEquals(listOf("requestId", "requesterId", "accepted", "occurredAt"), fieldNames)
        assertTrue(
            fieldNames.none { it.lowercase() in IDENTIFYING_FIELD_NAMES },
            "an answer must name no place and no owner, found: $fieldNames",
        )
    }

    @Test
    fun `an accepted request round-trips with its requester and its time`() {
        val written = answer(accepted = true)

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(REQUEST_ID, read.requestId)
        assertEquals(REQUESTER_ID, read.requesterId)
        assertEquals(true, read.accepted)
        assertEquals(OCCURRED_AT, read.occurredAt)
    }

    @Test
    fun `a declined request round-trips as not accepted`() {
        val written = answer(accepted = false)

        val read = AvroRoundTrip.of(written)

        assertEquals(written, read)
        assertEquals(false, read.accepted)
    }

    @Test
    fun `the answer is a boolean and the time a timestamp in milliseconds, and every field is required`() {
        val schema = PlaceRequestAnsweredEvent.getClassSchema()

        assertEquals(Schema.Type.BOOLEAN, schema.getField("accepted").schema().type)
        assertEquals(Schema.Type.LONG, schema.getField("occurredAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name)
        schema.fields.forEach { field ->
            assertEquals(false, field.schema().type == Schema.Type.UNION, "${field.name()} is not nullable")
            assertEquals(false, field.hasDefaultValue(), "${field.name()} has no default")
        }
    }

    private fun answer(accepted: Boolean): PlaceRequestAnsweredEvent = PlaceRequestAnsweredEvent.newBuilder()
        .setRequestId(REQUEST_ID)
        .setRequesterId(REQUESTER_ID)
        .setAccepted(accepted)
        .setOccurredAt(OCCURRED_AT)
        .build()

    private companion object {
        /** The place and its owner are what the answer must not name; the shared guard already covers coordinates and labels. */
        val IDENTIFYING_FIELD_NAMES = setOf("placeid", "place", "ownerid", "owner", "zoneid", "cityid", "landmarkid")
        const val REQUEST_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc"
        const val REQUESTER_ID = "dddddddd-dddd-dddd-dddd-dddddddddddd"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-27T10:00:00.123Z")
    }
}
