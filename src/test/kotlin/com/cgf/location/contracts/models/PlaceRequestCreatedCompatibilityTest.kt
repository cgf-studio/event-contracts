package com.cgf.location.contracts.models

import com.cgf.order.contracts.models.FrozenContract
import org.apache.avro.Schema
import org.apache.avro.SchemaCompatibility
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType
import org.apache.avro.generic.GenericData
import org.apache.avro.generic.GenericDatumReader
import org.apache.avro.generic.GenericRecord
import org.apache.avro.specific.SpecificDatumReader
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * PlaceRequestCreatedEvent gained an optional `requesterFirstName` (2.11.0): the first name of the person who asks, so
 * that the owner knows who asks. location-service and the readers of place.request-created.v1 are released on different
 * days, so both directions must hold: a reader on the new contract meets events written by 2.10.0, and a reader still
 * on 2.10.0 meets events carrying the name.
 * The 2.10.0 schema is a frozen copy of the released one: never edit it.
 */
class PlaceRequestCreatedCompatibilityTest {

    private val released: Schema = FrozenContract.schema("PlaceRequestCreatedEvent-2.10.0.avsc")
    private val current: Schema = PlaceRequestCreatedEvent.getClassSchema()

    @Test
    fun `the new reader reads a request written before the first name existed, without a first name`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released).type,
        )

        val read = SpecificDatumReader<PlaceRequestCreatedEvent>(released, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(requestWrittenBy2100())))

        assertEquals(REQUEST_ID, read.requestId)
        assertEquals(PLACE_ID, read.placeId)
        assertEquals(OWNER_ID, read.ownerId)
        assertEquals(REQUESTER_ID, read.requesterId)
        assertEquals(EXPIRES_AT, read.expiresAt)
        assertEquals(OCCURRED_AT, read.occurredAt)
        assertNull(read.requesterFirstName)
    }

    @Test
    fun `the 2_10_0 reader ignores the first name`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released, current).type,
        )
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(requestWithTheFirstName()))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released).read(null, decoder)

        assertEquals(REQUEST_ID, read["requestId"].toString())
        assertEquals(PLACE_ID, read["placeId"].toString())
        assertEquals(OWNER_ID, read["ownerId"].toString())
        assertEquals(REQUESTER_ID, read["requesterId"].toString())
        assertEquals(EXPIRES_AT.toEpochMilli(), read["expiresAt"])
        assertEquals(OCCURRED_AT.toEpochMilli(), read["occurredAt"])
        assertNull(read.schema.getField("requesterFirstName"), "the 2.10.0 reader does not know the new field")
        assertTrue(decoder.isEnd, "the 2.10.0 reader must consume the field it ignores, not leave it in the stream")
    }

    /** What a 2.10.0 producer wrote: built against the frozen schema, so that it can never gain a field by accident. */
    private fun requestWrittenBy2100(): GenericRecord = GenericData.Record(released).apply {
        put("requestId", REQUEST_ID)
        put("placeId", PLACE_ID)
        put("ownerId", OWNER_ID)
        put("requesterId", REQUESTER_ID)
        put("expiresAt", EXPIRES_AT.toEpochMilli())
        put("occurredAt", OCCURRED_AT.toEpochMilli())
    }

    private fun requestWithTheFirstName(): PlaceRequestCreatedEvent = PlaceRequestCreatedEvent.newBuilder()
        .setRequestId(REQUEST_ID)
        .setPlaceId(PLACE_ID)
        .setOwnerId(OWNER_ID)
        .setRequesterId(REQUESTER_ID)
        .setExpiresAt(EXPIRES_AT)
        .setOccurredAt(OCCURRED_AT)
        .setRequesterFirstName("Amadou")
        .build()

    private companion object {
        const val REQUEST_ID = "cccccccc-cccc-cccc-cccc-cccccccccccc"
        const val PLACE_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val OWNER_ID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
        const val REQUESTER_ID = "dddddddd-dddd-dddd-dddd-dddddddddddd"
        val OCCURRED_AT: Instant = Instant.parse("2026-12-11T10:00:00.123Z")
        val EXPIRES_AT: Instant = Instant.parse("2026-12-12T10:00:00.456Z")
    }
}
