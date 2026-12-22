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
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

/**
 * A place changed version (S3-01): location-service tells the other services that a place exists or moved, so that
 * they can follow it by identifier. The exact point never travels on this topic: it stays in location-service.
 */
class PlaceVersionCreatedContractTest {

    @Test
    fun `a place version round-trips and carries no coordinate`() {
        val written = PlaceVersionCreatedEvent.newBuilder()
            .setPlaceId(PLACE_ID)
            .setOwnerId(OWNER_ID)
            .setVersion(3L)
            .setZoneId("ratoma-kipe")
            .setCityId("conakry")
            .setVerified(true)
            .setOccurredAt(OCCURRED_AT)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertEquals(PLACE_ID, read.placeId)
        assertEquals(OWNER_ID, read.ownerId)
        assertEquals(3L, read.version)
        assertEquals("ratoma-kipe", read.zoneId)
        assertEquals("conakry", read.cityId)
        assertEquals(true, read.verified)
        assertEquals(OCCURRED_AT, read.occurredAt)
        PositionFreeSchema.assertCarriesNone(PlaceVersionCreatedEvent.getClassSchema())
    }

    @Test
    fun `the version is a long and the time a timestamp in milliseconds`() {
        val schema = PlaceVersionCreatedEvent.getClassSchema()

        assertEquals(Schema.Type.LONG, schema.getField("version").schema().type)
        assertEquals(Schema.Type.LONG, schema.getField("occurredAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("occurredAt").schema().logicalType.name)
    }

    /** A reader follows a place by these fields: none may be absent, so none is a null union and none has a default. */
    @Test
    fun `every field is required, none is nullable and none has a default`() {
        val schema = PlaceVersionCreatedEvent.getClassSchema()

        listOf("placeId", "ownerId", "version", "zoneId", "cityId", "verified", "occurredAt").forEach { name ->
            val field = schema.getField(name)
            assertNotEquals(Schema.Type.UNION, field.schema().type, "$name is not a union")
            assertFalse(field.hasDefaultValue(), "$name has no default")
        }
    }

    private fun roundTrip(event: PlaceVersionCreatedEvent): PlaceVersionCreatedEvent {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<PlaceVersionCreatedEvent>(PlaceVersionCreatedEvent.getClassSchema()).write(event, encoder)
        encoder.flush()
        return SpecificDatumReader<PlaceVersionCreatedEvent>(PlaceVersionCreatedEvent.getClassSchema())
            .read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }

    private companion object {
        const val PLACE_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val OWNER_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-11T09:15:30.123Z")
    }
}
