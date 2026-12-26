package com.cgf.order.contracts.models

import com.cgf.location.contracts.models.PlaceSnapshot
import org.apache.avro.Schema
import org.apache.avro.SchemaCompatibility
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType
import org.apache.avro.generic.GenericData
import org.apache.avro.generic.GenericDatumReader
import org.apache.avro.generic.GenericDatumWriter
import org.apache.avro.generic.GenericRecord
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * OrderPreparingEvent gained an optional `place` (S3-01): where the order is delivered. It crosses the wire between
 * services released on different days, so both directions must hold: a reader on the new contract meets events written
 * before the field existed, and a reader still on the released 2.7.0 contract meets events carrying it.
 * The 2.7.0 schemas (OrderPreparingEvent and the OrderStatus it names) are frozen copies of the released ones: never
 * edit them, so that a later change of OrderStatus cannot hide a break against what is deployed.
 *
 * PlaceSnapshot then gained an optional `nearestMotoLandmarkId` (2.9.0, S3 plan 2): the same two directions hold against
 * the frozen 2.8.0 copies, the release that introduced the place. Against both frozen releases, the added fields keep
 * the contract FULL_TRANSITIVE.
 */
class OrderPreparingCompatibilityTest {

    /** The released event names OrderStatus without defining it: the parser must know the released OrderStatus first. */
    private val released: Schema = Schema.Parser()
        .apply { parse(frozenSchema("OrderStatus-2.7.0.avsc")) }
        .parse(frozenSchema("OrderPreparingEvent-2.7.0.avsc"))
    private val current: Schema = OrderPreparingEvent.getClassSchema()

    /** The 2.8.0 event names OrderStatus and PlaceSnapshot without defining them: the parser must know both first. */
    private val released280: Schema = Schema.Parser()
        .apply {
            parse(frozenSchema("OrderStatus-2.7.0.avsc"))
            parse(frozenSchema("PlaceSnapshot-2.8.0.avsc"))
        }
        .parse(frozenSchema("OrderPreparingEvent-2.8.0.avsc"))

    @Test
    fun `the new reader reads an event written without a place`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released).type,
        )
        val writtenBefore = GenericData.Record(released).apply {
            put("orderId", "order-1")
            put("restaurantId", RESTAURANT_ID.toString())
            put("customerId", CUSTOMER_ID.toString())
            put("deliveryFee", 1500.0)
            put("status", GenericData.EnumSymbol(released.getField("status").schema().types[1], "PREPARING"))
        }

        val read = SpecificDatumReader<OrderPreparingEvent>(released, current)
            .read(null, decoderOf(encodeGeneric(writtenBefore, released)))

        assertEquals("order-1", read.orderId)
        assertEquals(RESTAURANT_ID, read.restaurantId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(1500.0, read.deliveryFee)
        assertEquals(OrderStatus.PREPARING, read.status)
        assertNull(read.place)
    }

    @Test
    fun `the previous reader ignores the place`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released, current).type,
        )
        val decoder = decoderOf(encodeSpecific(eventWithPlace()))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released).read(null, decoder)

        assertEquals("order-1", read["orderId"].toString())
        assertEquals(RESTAURANT_ID.toString(), read["restaurantId"].toString())
        assertEquals(CUSTOMER_ID.toString(), read["customerId"].toString())
        assertEquals(1500.0, read["deliveryFee"])
        assertEquals("PREPARING", read["status"].toString())
        assertTrue(decoder.isEnd, "the previous reader must consume the place it ignores, not leave it in the stream")
    }

    @Test
    fun `an event written with a place keeps it for the new reader`() {
        val written = eventWithPlace()

        val read = SpecificDatumReader<OrderPreparingEvent>(current)
            .read(null, decoderOf(encodeSpecific(written)))

        assertEquals(written, read)
        val place = assertNotNull(read.place)
        assertEquals("place-1", place.placeId)
        assertEquals("ratoma-kipe", place.zoneId)
        assertEquals(9.615123, place.latitude)
        assertEquals("landmark-9", place.nearestMotoLandmarkId)
    }

    @Test
    fun `the new reader reads a place written before the nearest moto landmark existed`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released280).type,
        )
        val writtenBefore = eventWrittenBy280()

        val read = SpecificDatumReader<OrderPreparingEvent>(released280, current)
            .read(null, decoderOf(encodeGeneric(writtenBefore, released280)))

        assertEquals("order-1", read.orderId)
        assertEquals(OrderStatus.PREPARING, read.status)
        val place = assertNotNull(read.place)
        assertEquals("place-1", place.placeId)
        assertEquals("ratoma-kipe", place.zoneId)
        assertEquals("landmark-2", place.meetingPointLandmarkId)
        assertEquals(9.615123, place.latitude)
        assertNull(place.nearestMotoLandmarkId)
    }

    @Test
    fun `the 2_8_0 reader ignores the nearest moto landmark`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released280, current).type,
        )
        val decoder = decoderOf(encodeSpecific(eventWithPlace()))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released280).read(null, decoder)

        val place = read["place"] as GenericRecord
        assertEquals("place-1", place["placeId"].toString())
        assertEquals("ratoma-kipe", place["zoneId"].toString())
        assertEquals(9.615123, place["latitude"])
        assertNull(place.schema.getField("nearestMotoLandmarkId"), "the 2.8.0 reader does not know the new field")
        assertTrue(decoder.isEnd, "the 2.8.0 reader must consume the field it ignores, not leave it in the stream")
    }

    @Test
    fun `the place is optional and defaults to null`() {
        val field = current.getField("place")

        assertEquals(Schema.Type.UNION, field.schema().type)
        assertEquals(Schema.Type.NULL, field.schema().types.first().type)
        assertEquals(PlaceSnapshot.getClassSchema().fullName, field.schema().types[1].fullName)
        assertEquals(org.apache.avro.JsonProperties.NULL_VALUE, field.defaultVal())
    }

    private fun eventWithPlace(): OrderPreparingEvent = OrderPreparingEvent.newBuilder()
        .setOrderId("order-1")
        .setRestaurantId(RESTAURANT_ID)
        .setCustomerId(CUSTOMER_ID)
        .setDeliveryFee(1500.0)
        .setStatus(OrderStatus.PREPARING)
        .setPlace(
            PlaceSnapshot.newBuilder()
                .setLatitude(9.615123)
                .setLongitude(-13.635456)
                .setSource("PLACE")
                .setAccuracyMeters(8)
                .setZoneId("ratoma-kipe")
                .setCityId("conakry")
                .setPlaceId("place-1")
                .setPlaceVersion(2L)
                .setVerified(true)
                .setNearestMotoLandmarkId("landmark-9")
                .build(),
        )
        .build()

    /** What a 2.8.0 producer wrote: written against the frozen schema, so that it can never gain a field by accident. */
    private fun eventWrittenBy280(): GenericRecord {
        val placeSchema = released280.getField("place").schema().types[1]
        val place = GenericData.Record(placeSchema).apply {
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
            put("recipientId", null)
        }
        return GenericData.Record(released280).apply {
            put("orderId", "order-1")
            put("restaurantId", RESTAURANT_ID.toString())
            put("customerId", CUSTOMER_ID.toString())
            put("deliveryFee", 1500.0)
            put("status", GenericData.EnumSymbol(released280.getField("status").schema().types[1], "PREPARING"))
            put("place", place)
        }
    }

    private fun encodeSpecific(event: OrderPreparingEvent): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<OrderPreparingEvent>(OrderPreparingEvent.getClassSchema()).write(event, encoder)
        encoder.flush()
        return out.toByteArray()
    }

    private fun encodeGeneric(record: GenericRecord, schema: Schema): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        GenericDatumWriter<GenericRecord>(schema).write(record, encoder)
        encoder.flush()
        return out.toByteArray()
    }

    private fun decoderOf(bytes: ByteArray) = DecoderFactory.get().binaryDecoder(bytes, null)

    private fun frozenSchema(name: String): String =
        javaClass.getResourceAsStream("/compat/$name")!!.reader().use { it.readText() }

    private companion object {
        val RESTAURANT_ID: UUID = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val CUSTOMER_ID: UUID = UUID.fromString("22222222-2222-2222-2222-222222222222")
    }
}
