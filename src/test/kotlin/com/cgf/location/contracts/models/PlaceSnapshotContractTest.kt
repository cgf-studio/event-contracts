package com.cgf.location.contracts.models

import org.apache.avro.JsonProperties
import org.apache.avro.Schema
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Where an order is delivered (S3-01): the point, where it comes from, its zone and landmark, and the place it was
 * saved as when there is one. order-service copies it onto the order, so a later change of the place never moves an
 * order already placed.
 */
class PlaceSnapshotContractTest {

    @Test
    fun `a snapshot of a saved place round-trips with its place, photo and meeting point`() {
        val written = PlaceSnapshot.newBuilder()
            .setLatitude(9.615123)
            .setLongitude(-13.635456)
            .setSource("PLACE")
            .setAccuracyMeters(8)
            .setZoneId("ratoma-kipe")
            .setCityId("conakry")
            .setLandmarkId("landmark-1")
            .setLandmarkName("Pharmacie Rakia")
            .setLandmarkDistanceMeters(40)
            .setPlaceId("place-1")
            .setPlaceVersion(3L)
            .setEntrancePhotoId("photo-1")
            .setVerified(true)
            .setMeetingPointLandmarkId("landmark-2")
            .setMeetingPointName("Station Total")
            .setRecipientId("owner-1")
            .setNearestMotoLandmarkId("landmark-3")
            .setNearestMotoLandmarkName("Station Total")
            .setForRecipient(true)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertEquals("PLACE", read.source)
        assertEquals(8, read.accuracyMeters)
        assertEquals("ratoma-kipe", read.zoneId)
        assertEquals("conakry", read.cityId)
        assertEquals("landmark-1", read.landmarkId)
        assertEquals("Pharmacie Rakia", read.landmarkName)
        assertEquals(40, read.landmarkDistanceMeters)
        assertEquals("place-1", read.placeId)
        assertEquals(3L, read.placeVersion)
        assertEquals("photo-1", read.entrancePhotoId)
        assertEquals(true, read.verified)
        assertEquals("landmark-2", read.meetingPointLandmarkId)
        assertEquals("Station Total", read.meetingPointName)
        assertEquals("owner-1", read.recipientId)
        assertEquals("landmark-3", read.nearestMotoLandmarkId)
        assertEquals("Station Total", read.nearestMotoLandmarkName)
        assertEquals(true, read.forRecipient)
    }

    /** The first order to an address has no place yet: only the point, its zone and its source are known. */
    @Test
    fun `a snapshot of a first order carries no place, landmark, photo or recipient`() {
        val written = PlaceSnapshot.newBuilder()
            .setLatitude(9.5)
            .setLongitude(-13.7)
            .setSource("MAP_TAP")
            .setZoneId("ratoma-kipe")
            .setCityId("conakry")
            .setVerified(false)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertNull(read.accuracyMeters)
        assertNull(read.landmarkId)
        assertNull(read.landmarkName)
        assertNull(read.landmarkDistanceMeters)
        assertNull(read.placeId)
        assertNull(read.placeVersion)
        assertNull(read.entrancePhotoId)
        assertNull(read.meetingPointLandmarkId)
        assertNull(read.meetingPointName)
        assertNull(read.recipientId)
        assertNull(read.nearestMotoLandmarkId)
        assertNull(read.nearestMotoLandmarkName)
        assertEquals(false, read.forRecipient)
    }

    /** The recipient's account was erased: the point goes with it, and the order must still never reach the orderer. */
    @Test
    fun `a snapshot whose recipient was erased stays marked for someone else, with no recipient`() {
        val written = PlaceSnapshot.newBuilder()
            .setLatitude(9.5)
            .setLongitude(-13.7)
            .setSource("PLACE")
            .setZoneId("ratoma-kipe")
            .setCityId("conakry")
            .setVerified(true)
            .setRecipientId(null)
            .setForRecipient(true)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertNull(read.recipientId)
        assertEquals(true, read.forRecipient)
    }

    /** It is a fact about the order, never absent: a boolean, so that "for me" and "erased" cannot look alike. */
    @Test
    fun `forRecipient is a boolean that defaults to false`() {
        val field = PlaceSnapshot.getClassSchema().getField("forRecipient")

        assertEquals(Schema.Type.BOOLEAN, field.schema().type)
        assertEquals(false, field.defaultVal())
    }

    @Test
    fun `every optional field is a union with null that defaults to null`() {
        val schema = PlaceSnapshot.getClassSchema()
        val optional = listOf(
            "accuracyMeters", "landmarkId", "landmarkName", "landmarkDistanceMeters", "placeId", "placeVersion",
            "entrancePhotoId", "meetingPointLandmarkId", "meetingPointName", "recipientId", "nearestMotoLandmarkId",
            "nearestMotoLandmarkName",
        )

        optional.forEach { name ->
            val field = schema.getField(name)
            assertEquals(Schema.Type.UNION, field.schema().type, "$name is a union")
            assertEquals(Schema.Type.NULL, field.schema().types.first().type, "$name accepts null")
            assertEquals(JsonProperties.NULL_VALUE, field.defaultVal(), "$name defaults to null")
        }
    }

    /** A source added later must not dead-letter readers that have not upgraded. */
    @Test
    fun `source is a string, never an enum`() {
        assertEquals(Schema.Type.STRING, PlaceSnapshot.getClassSchema().getField("source").schema().type)
    }

    private fun roundTrip(event: PlaceSnapshot): PlaceSnapshot {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<PlaceSnapshot>(PlaceSnapshot.getClassSchema()).write(event, encoder)
        encoder.flush()
        return SpecificDatumReader<PlaceSnapshot>(PlaceSnapshot.getClassSchema())
            .read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }
}
