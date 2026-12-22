package com.cgf.location.contracts.models

import org.apache.avro.Schema
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Someone asked, with a place code, to order for a place that is not theirs (S3-01). The owner is told that a request
 * waits for them; the place itself is never described to anyone but the owner, so the event names it by identifier.
 */
class PlaceRequestCreatedContractTest {

    @Test
    fun `a request carries neither coordinate nor label`() {
        val fieldNames = PlaceRequestCreatedEvent.getClassSchema().fields.map { it.name().lowercase() }

        assertTrue(
            fieldNames.none { it in FORBIDDEN_FIELDS },
            "the request must not carry a coordinate or a label, found: $fieldNames",
        )
    }

    @Test
    fun `a request round-trips with its place, owner, requester and deadline`() {
        val written = PlaceRequestCreatedEvent.newBuilder()
            .setRequestId(REQUEST_ID)
            .setPlaceId(PLACE_ID)
            .setOwnerId(OWNER_ID)
            .setRequesterId(REQUESTER_ID)
            .setExpiresAt(EXPIRES_AT)
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertEquals(REQUEST_ID, read.requestId)
        assertEquals(PLACE_ID, read.placeId)
        assertEquals(OWNER_ID, read.ownerId)
        assertEquals(REQUESTER_ID, read.requesterId)
        assertEquals(EXPIRES_AT, read.expiresAt)
        assertEquals(OCCURRED_AT, read.occurredAt)
    }

    @Test
    fun `the deadline and the time are timestamps in milliseconds`() {
        val schema = PlaceRequestCreatedEvent.getClassSchema()

        assertEquals(Schema.Type.LONG, schema.getField("expiresAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("expiresAt").schema().logicalType.name)
        assertEquals(Schema.Type.LONG, schema.getField("occurredAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name)
    }

    private fun roundTrip(event: PlaceRequestCreatedEvent): PlaceRequestCreatedEvent {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<PlaceRequestCreatedEvent>(PlaceRequestCreatedEvent.getClassSchema()).write(event, encoder)
        encoder.flush()
        return SpecificDatumReader<PlaceRequestCreatedEvent>(PlaceRequestCreatedEvent.getClassSchema())
            .read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }

    private companion object {
        const val REQUEST_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc"
        const val PLACE_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val OWNER_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        const val REQUESTER_ID = "dddddddd-dddd-dddd-dddd-dddddddddddd"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-11T10:00:00.123Z")
        val EXPIRES_AT: Instant = Instant.parse("2026-12-12T10:00:00.456Z")
        val FORBIDDEN_FIELDS = setOf("latitude", "longitude", "label", "placelabel")
    }
}
