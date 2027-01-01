package com.cgf.location.contracts.models

import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Someone asked, with a place code, to order for a place that is not theirs (S3-01). The owner is told that a request
 * waits for them; the place itself is never described to anyone but the owner, so the event names it by identifier.
 */
class PlaceRequestCreatedContractTest {

    @Test
    fun `a request carries neither coordinate nor label`() {
        PositionFreeSchema.assertCarriesNone(PlaceRequestCreatedEvent.getClassSchema())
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
        assertNull(read.requesterFirstName)
    }

    @Test
    fun `a request round-trips with the first name of the person who asks`() {
        val written = request().setRequesterFirstName(REQUESTER_FIRST_NAME).build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertEquals(REQUESTER_FIRST_NAME, read.requesterFirstName)
    }

    @Test
    fun `the first name is the last field, an optional string that defaults to null`() {
        val schema = PlaceRequestCreatedEvent.getClassSchema()

        val field = schema.getField("requesterFirstName")
        assertEquals(schema.fields.last(), field)
        assertEquals(Schema.Type.UNION, field.schema().type)
        assertEquals(Schema.Type.NULL, field.schema().types.first().type)
        assertEquals(Schema.Type.STRING, field.schema().types[1].type)
        assertEquals(JsonProperties.NULL_VALUE, field.defaultVal())
    }

    /** Only the first name goes to the owner, so that they know who asks: nothing that could reach the person outside the app. */
    @Test
    fun `a request carries neither the last name nor the phone of the person who asks`() {
        val fieldNames = PlaceRequestCreatedEvent.getClassSchema().fields.map { it.name() }

        assertTrue(
            fieldNames.none { name -> PERSONAL_NAME_PARTS.any { it in name.lowercase() } },
            "PlaceRequestCreatedEvent must carry only the first name and the phone of nobody, found: $fieldNames",
        )
    }

    @Test
    fun `the deadline and the time are timestamps in milliseconds`() {
        val schema = PlaceRequestCreatedEvent.getClassSchema()

        assertEquals(Schema.Type.LONG, schema.getField("expiresAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("expiresAt").schema().logicalType.name)
        assertEquals(Schema.Type.LONG, schema.getField("occurredAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name)
    }

    private fun request(): PlaceRequestCreatedEvent.Builder = PlaceRequestCreatedEvent.newBuilder()
        .setRequestId(REQUEST_ID)
        .setPlaceId(PLACE_ID)
        .setOwnerId(OWNER_ID)
        .setRequesterId(REQUESTER_ID)
        .setExpiresAt(EXPIRES_AT)
        .setOccurredAt(OCCURRED_AT)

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
        const val REQUESTER_FIRST_NAME = "Amadou"
        val PERSONAL_NAME_PARTS = setOf("lastname", "familyname", "surname", "fullname", "phone")
        val OCCURRED_AT: Instant = Instant.parse("2026-12-11T10:00:00.123Z")
        val EXPIRES_AT: Instant = Instant.parse("2026-12-12T10:00:00.456Z")
    }
}
