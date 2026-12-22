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
 */
class OrderPreparingCompatibilityTest {

    /** The released event names OrderStatus without defining it: the parser must know the released OrderStatus first. */
    private val released: Schema = Schema.Parser()
        .apply { parse(frozenSchema("OrderStatus-2.7.0.avsc")) }
        .parse(frozenSchema("OrderPreparingEvent-2.7.0.avsc"))
    private val current: Schema = OrderPreparingEvent.getClassSchema()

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
                .build(),
        )
        .build()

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
