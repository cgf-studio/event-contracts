package com.cgf.order.contracts.models

import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumReader
import org.apache.avro.specific.SpecificDatumWriter
import org.apache.avro.specific.SpecificRecord
import java.io.ByteArrayOutputStream

/** One way to write a record in Avro binary and read it back, for the contract tests that have no frozen schema to read against. */
internal object AvroRoundTrip {

    fun <T : SpecificRecord> of(written: T): T {
        val schema = written.schema
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        SpecificDatumWriter<T>(schema).write(written, encoder)
        encoder.flush()
        return SpecificDatumReader<T>(schema).read(null, DecoderFactory.get().binaryDecoder(out.toByteArray(), null))
    }
}
