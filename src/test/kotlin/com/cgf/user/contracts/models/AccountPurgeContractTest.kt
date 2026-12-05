package com.cgf.user.contracts.models

import org.apache.avro.Schema
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import org.apache.avro.specific.SpecificRecord
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The purge of a deleted account, 30 days after the request (App Store 5.1.1(v)): user-service asks each service to
 * erase the person's data, and each service confirms, even when it had nothing to erase.
 */
class AccountPurgeContractTest {

    @Test
    fun `a purge request round-trips with its user, role and request time`() {
        val written = AccountPurgeRequestedEvent.newBuilder()
            .setUserId(USER_ID)
            .setRole("CUSTOMER")
            .setRequestedAt(REQUESTED_AT)
            .build()

        val read = roundTrip(written, AccountPurgeRequestedEvent.getClassSchema())

        assertEquals(written, read)
        assertEquals(USER_ID, read.userId)
        assertEquals("CUSTOMER", read.role)
        assertEquals(REQUESTED_AT, read.requestedAt)
    }

    @Test
    fun `an erasure confirmation round-trips with its user, service and time`() {
        val written = AccountDataErasedEvent.newBuilder()
            .setUserId(USER_ID)
            .setService("order-service")
            .setErasedAt(ERASED_AT)
            .build()

        val read = roundTrip(written, AccountDataErasedEvent.getClassSchema())

        assertEquals(written, read)
        assertEquals(USER_ID, read.userId)
        assertEquals("order-service", read.service)
        assertEquals(ERASED_AT, read.erasedAt)
    }

    /** A role or a service added later must not dead-letter readers that have not upgraded. */
    @Test
    fun `role and service are strings, never enums`() {
        assertEquals(Schema.Type.STRING, AccountPurgeRequestedEvent.getClassSchema().getField("role").schema().type)
        assertEquals(Schema.Type.STRING, AccountDataErasedEvent.getClassSchema().getField("service").schema().type)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : SpecificRecord> roundTrip(event: T, schema: Schema): T {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<T>(schema).write(event, encoder)
        encoder.flush()
        return SpecificDatumReader<T>(schema).read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }

    private companion object {
        const val USER_ID = "44444444-4444-4444-4444-444444444444"
        val REQUESTED_AT: Instant = Instant.parse("2026-12-05T10:00:00.123Z")
        val ERASED_AT: Instant = Instant.parse("2027-01-04T03:00:01.456Z")
    }
}
