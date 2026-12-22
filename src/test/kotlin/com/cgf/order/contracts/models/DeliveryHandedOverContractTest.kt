package com.cgf.order.contracts.models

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

/**
 * A courier handed an order over and delivery-service accepted the delivery code (S3-01). location-service uses it to
 * make a place from the first delivery, and to verify it from the following ones. It carries the courier's position,
 * and Kafka has no authentication yet, so its topic keeps a short retention.
 */
class DeliveryHandedOverContractTest {

    @Test
    fun `a handover round-trips with its optional place and meeting point`() {
        val written = DeliveryHandedOverEvent.newBuilder()
            .setDeliveryId("delivery-1")
            .setOrderId("order-1")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setPlaceId(PLACE_ID)
            .setPlaceVersion(2L)
            .setLatitude(9.615123)
            .setLongitude(-13.635456)
            .setAccuracyMeters(12)
            .setPositionAgeSeconds(45)
            .setIsMock(false)
            .setChoice("AT_DOOR")
            .setMeetingPointLandmarkId(LANDMARK_ID)
            .setHandedOverAt(HANDED_OVER_AT)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(COURIER_ID, read.courierId)
        assertEquals(PLACE_ID, read.placeId)
        assertEquals(2L, read.placeVersion)
        assertEquals(9.615123, read.latitude)
        assertEquals(-13.635456, read.longitude)
        assertEquals(12, read.accuracyMeters)
        assertEquals(45, read.positionAgeSeconds)
        assertEquals(false, read.isMock)
        assertEquals("AT_DOOR", read.choice)
        assertEquals(LANDMARK_ID, read.meetingPointLandmarkId)
        assertEquals(HANDED_OVER_AT, read.handedOverAt)
    }

    /** The first delivery to an address has no place yet, and a courier is not always given a meeting point. */
    @Test
    fun `a first handover has no place and no meeting point`() {
        val written = DeliveryHandedOverEvent.newBuilder()
            .setDeliveryId("delivery-2")
            .setOrderId("order-2")
            .setCustomerId(CUSTOMER_ID)
            .setCourierId(COURIER_ID)
            .setLatitude(9.5)
            .setLongitude(-13.7)
            .setAccuracyMeters(18)
            .setPositionAgeSeconds(3)
            .setIsMock(true)
            .setChoice("ELSEWHERE")
            .setHandedOverAt(HANDED_OVER_AT)
            .build()

        val read = roundTrip(written)

        assertEquals(written, read)
        assertNull(read.placeId)
        assertNull(read.placeVersion)
        assertNull(read.meetingPointLandmarkId)
        assertEquals(true, read.isMock)
        assertEquals("ELSEWHERE", read.choice)
    }

    /** A choice added later must not dead-letter readers that have not upgraded. */
    @Test
    fun `choice is a string, never an enum`() {
        assertEquals(Schema.Type.STRING, DeliveryHandedOverEvent.getClassSchema().getField("choice").schema().type)
    }

    @Test
    fun `the place, its version and the meeting point are optional and default to null`() {
        val schema = DeliveryHandedOverEvent.getClassSchema()

        listOf("placeId", "placeVersion", "meetingPointLandmarkId").forEach { name ->
            val field = schema.getField(name)
            assertEquals(Schema.Type.UNION, field.schema().type, "$name is a union")
            assertEquals(Schema.Type.NULL, field.schema().types.first().type, "$name accepts null")
            assertEquals(true, field.hasDefaultValue(), "$name has a default")
            assertEquals(JsonProperties.NULL_VALUE, field.defaultVal(), "$name defaults to null")
        }
    }

    @Test
    fun `the position and the time of the handover are required`() {
        val schema = DeliveryHandedOverEvent.getClassSchema()

        assertEquals(Schema.Type.DOUBLE, schema.getField("latitude").schema().type)
        assertEquals(Schema.Type.DOUBLE, schema.getField("longitude").schema().type)
        assertEquals(Schema.Type.INT, schema.getField("accuracyMeters").schema().type)
        assertEquals(Schema.Type.INT, schema.getField("positionAgeSeconds").schema().type)
        assertEquals(Schema.Type.BOOLEAN, schema.getField("isMock").schema().type)
        assertEquals(Schema.Type.LONG, schema.getField("handedOverAt").schema().type)
        assertEquals("timestamp-millis", schema.getField("handedOverAt").schema().logicalType.name)
    }

    private fun roundTrip(event: DeliveryHandedOverEvent): DeliveryHandedOverEvent {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<DeliveryHandedOverEvent>(DeliveryHandedOverEvent.getClassSchema()).write(event, encoder)
        encoder.flush()
        return SpecificDatumReader<DeliveryHandedOverEvent>(DeliveryHandedOverEvent.getClassSchema())
            .read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }

    private companion object {
        const val CUSTOMER_ID = "22222222-2222-2222-2222-222222222222"
        const val COURIER_ID = "33333333-3333-3333-3333-333333333333"
        const val PLACE_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        const val LANDMARK_ID = "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"
        val HANDED_OVER_AT: Instant = Instant.parse("2026-12-11T12:30:00.789Z")
    }
}
