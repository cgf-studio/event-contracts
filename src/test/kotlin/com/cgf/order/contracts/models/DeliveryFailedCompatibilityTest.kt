package com.cgf.order.contracts.models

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
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * DeliveryFailedEvent gained an optional `attempts` (2.9.0, S3 plan 2): what the courier tried before declaring the
 * customer unreachable. delivery-service and its readers are released on different days, so both directions must hold:
 * a reader on the new contract meets failures written before the field existed, and a reader still on 2.8.0 meets
 * failures carrying it. The event has not changed since it was introduced, so the frozen 2.8.0 copy stands for every
 * release before: never edit it.
 */
class DeliveryFailedCompatibilityTest {

    private val released: Schema = Schema.Parser().parse(frozenSchema("DeliveryFailedEvent-2.8.0.avsc"))
    private val current: Schema = DeliveryFailedEvent.getClassSchema()

    @Test
    fun `the new reader reads a failure written without attempts`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(current, released).type,
        )
        val writtenBefore = GenericData.Record(released).apply {
            put("deliveryId", "delivery-1")
            put("orderId", "order-1")
            put("restaurantId", RESTAURANT_ID.toString())
            put("customerId", CUSTOMER_ID.toString())
            put("driverId", DRIVER_ID.toString())
            put("reason", "CUSTOMER_UNREACHABLE")
            put("verified", true)
            put("failedAt", FAILED_AT.toEpochMilli())
        }

        val read = SpecificDatumReader<DeliveryFailedEvent>(released, current)
            .read(null, decoderOf(encodeGeneric(writtenBefore, released)))

        assertEquals("delivery-1", read.deliveryId)
        assertEquals("order-1", read.orderId)
        assertEquals(RESTAURANT_ID, read.restaurantId)
        assertEquals(CUSTOMER_ID, read.customerId)
        assertEquals(DRIVER_ID, read.driverId)
        assertEquals("CUSTOMER_UNREACHABLE", read.reason)
        assertEquals(true, read.verified)
        assertEquals(FAILED_AT, read.failedAt)
        assertNull(read.attempts)
    }

    @Test
    fun `the previous reader ignores the attempts`() {
        assertEquals(
            SchemaCompatibilityType.COMPATIBLE,
            SchemaCompatibility.checkReaderWriterCompatibility(released, current).type,
        )
        val decoder = decoderOf(encodeSpecific(failureWithAttempts()))

        val read: GenericRecord = GenericDatumReader<GenericRecord>(current, released).read(null, decoder)

        assertEquals("delivery-1", read["deliveryId"].toString())
        assertEquals("order-1", read["orderId"].toString())
        assertEquals(DRIVER_ID.toString(), read["driverId"].toString())
        assertEquals("CUSTOMER_UNREACHABLE", read["reason"].toString())
        assertEquals(true, read["verified"])
        assertEquals(FAILED_AT.toEpochMilli(), read["failedAt"])
        assertNull(read.schema.getField("attempts"), "the 2.8.0 reader does not know the new field")
        assertTrue(decoder.isEnd, "the previous reader must consume the attempts it ignores, not leave them in the stream")
    }

    private fun failureWithAttempts(): DeliveryFailedEvent = DeliveryFailedEvent.newBuilder()
        .setDeliveryId("delivery-1")
        .setOrderId("order-1")
        .setRestaurantId(RESTAURANT_ID)
        .setCustomerId(CUSTOMER_ID)
        .setDriverId(DRIVER_ID)
        .setReason("CUSTOMER_UNREACHABLE")
        .setVerified(true)
        .setFailedAt(FAILED_AT)
        .setAttempts(
            listOf(
                ContactAttempt.newBuilder()
                    .setAttemptId("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb")
                    .setChannel("MEETING_POINT")
                    .setLandmarkId("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee")
                    .setAt(Instant.parse("2026-12-26T12:03:00.000Z"))
                    .build(),
            ),
        )
        .build()

    private fun encodeSpecific(event: DeliveryFailedEvent): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<DeliveryFailedEvent>(DeliveryFailedEvent.getClassSchema()).write(event, encoder)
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
        val DRIVER_ID: UUID = UUID.fromString("33333333-3333-3333-3333-333333333333")
        val FAILED_AT: Instant = Instant.parse("2026-11-15T12:30:00.123Z")
    }
}
