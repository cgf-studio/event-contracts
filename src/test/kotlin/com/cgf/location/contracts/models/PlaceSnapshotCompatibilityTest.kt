package com.cgf.location.contracts.models

import com.cgf.order.contracts.models.FrozenContract
import org.apache.avro.Schema
import org.apache.avro.SchemaCompatibility
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType
import org.apache.avro.generic.GenericData
import org.apache.avro.generic.GenericDatumReader
import org.apache.avro.generic.GenericRecord
import org.apache.avro.specific.SpecificDatumReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * PlaceSnapshot gained `forRecipient` (2.10.0, S3 plan 3): whether the order was placed for someone else, which survives
 * the erasure of the recipient's account where `recipientId` does not; and `nearestMotoLandmarkName`, the name that goes
 * with `nearestMotoLandmarkId`. The snapshot rides inside OrderPreparingEvent,
 * so order-service and its readers are released on different days and both directions must hold: a reader on the new
 * contract meets snapshots written by 2.9.0, and a reader still on 2.9.0 meets snapshots carrying the field.
 * The 2.9.0 schema is a frozen copy of the released one: never edit it.
 */
class PlaceSnapshotCompatibilityTest {

    private val released: Schema = FrozenContract.schema("PlaceSnapshot-2.9.0.avsc")
    private val current: Schema = PlaceSnapshot.getClassSchema()

    /**
     * A 2.9.0 writer has no forRecipient: the new reader sees false, and recipientId is the only record. False with a
     * recipientId is therefore an older writer, never an order for oneself: a reader decides on
     * `forRecipient || recipientId != null`, as the field documentation says.
     */
    @Test
    fun `the new reader reads a snapshot written before forRecipient existed as forRecipient false with its recipientId, still for someone else`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released).type,
        )

        val read = SpecificDatumReader<PlaceSnapshot>(released, current)
            .read(null, FrozenContract.decoderOf(FrozenContract.encodeGeneric(snapshotWrittenBy290())))

        assertEquals("place-1", read.placeId)
        assertEquals("ratoma-kipe", read.zoneId)
        assertEquals(9.615123, read.latitude)
        assertEquals("owner-1", read.recipientId)
        assertEquals("landmark-3", read.nearestMotoLandmarkId)
        assertNull(read.nearestMotoLandmarkName)
        assertEquals(false, read.forRecipient)
    }

    @Test
    fun `the 2_9_0 reader ignores forRecipient and the name of the nearest moto landmark`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released, current).type,
        )
        val decoder = FrozenContract.decoderOf(FrozenContract.encodeSpecific(snapshotWithTheNewFields()))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released).read(null, decoder)

        assertEquals("place-1", read["placeId"].toString())
        assertEquals("ratoma-kipe", read["zoneId"].toString())
        assertEquals(9.615123, read["latitude"])
        assertNull(read["recipientId"])
        assertNull(read.schema.getField("forRecipient"), "the 2.9.0 reader does not know the new fields")
        assertNull(read.schema.getField("nearestMotoLandmarkName"), "the 2.9.0 reader does not know the new fields")
        assertTrue(decoder.isEnd, "the 2.9.0 reader must consume the fields it ignores, not leave them in the stream")
    }

    /** What a 2.9.0 producer wrote: built against the frozen schema, so that it can never gain a field by accident. */
    private fun snapshotWrittenBy290(): GenericRecord = GenericData.Record(released).apply {
        put("latitude", 9.615123)
        put("longitude", -13.635456)
        put("source", "PLACE")
        put("accuracyMeters", 8)
        put("zoneId", "ratoma-kipe")
        put("cityId", "conakry")
        put("landmarkId", "landmark-1")
        put("landmarkName", "Pharmacie Rakia")
        put("landmarkDistanceMeters", 40)
        put("placeId", "place-1")
        put("placeVersion", 2L)
        put("entrancePhotoId", null)
        put("verified", true)
        put("meetingPointLandmarkId", "landmark-2")
        put("meetingPointName", "Station Total")
        put("recipientId", "owner-1")
        put("nearestMotoLandmarkId", "landmark-3")
    }

    /** The recipient's account is gone, so no recipientId any more, and the order is still not the orderer's own. */
    private fun snapshotWithTheNewFields(): PlaceSnapshot = PlaceSnapshot.newBuilder()
        .setLatitude(9.615123)
        .setLongitude(-13.635456)
        .setSource("PLACE")
        .setZoneId("ratoma-kipe")
        .setCityId("conakry")
        .setPlaceId("place-1")
        .setPlaceVersion(2L)
        .setVerified(true)
        .setRecipientId(null)
        .setNearestMotoLandmarkId("landmark-3")
        .setNearestMotoLandmarkName("Station Total")
        .setForRecipient(true)
        .build()
}
