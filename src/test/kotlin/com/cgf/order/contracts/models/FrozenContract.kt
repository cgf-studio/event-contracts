package com.cgf.order.contracts.models

import org.apache.avro.Schema
import org.apache.avro.generic.GenericDatumWriter
import org.apache.avro.generic.GenericRecord
import org.apache.avro.io.BinaryDecoder
import org.apache.avro.io.DatumWriter
import org.apache.avro.io.DecoderFactory
import org.apache.avro.io.EncoderFactory
import org.apache.avro.specific.SpecificDatumWriter
import org.apache.avro.specific.SpecificRecord
import java.io.ByteArrayOutputStream

/**
 * The released schemas frozen under src/test/resources/compat, and the bytes the compatibility tests exchange between a
 * release and the current contract. The frozen files are copies of the released ones: never edit them.
 */
internal object FrozenContract {

    /** The frozen schema [name]; [dependencies] are the frozen schemas it names without defining, parsed first. */
    fun schema(name: String, vararg dependencies: String): Schema {
        val parser = Schema.Parser()
        dependencies.forEach { parser.parse(text(it)) }
        return parser.parse(text(name))
    }

    /**
     * What a producer on a release writes: a record built against its frozen schema. Named apart from [encodeSpecific]
     * on purpose: a generated class is also a GenericRecord, and the generic writer cannot write its logical types.
     */
    fun encodeGeneric(record: GenericRecord): ByteArray = encode(GenericDatumWriter<GenericRecord>(record.schema), record)

    /** What a producer on the current contract writes: a generated class. */
    fun <T : SpecificRecord> encodeSpecific(record: T): ByteArray = encode(SpecificDatumWriter<T>(record.schema), record)

    fun decoderOf(bytes: ByteArray): BinaryDecoder = DecoderFactory.get().binaryDecoder(bytes, null)

    private fun <T> encode(writer: DatumWriter<T>, record: T): ByteArray {
        val out = ByteArrayOutputStream()
        val encoder = EncoderFactory.get().binaryEncoder(out, null)
        writer.write(record, encoder)
        encoder.flush()
        return out.toByteArray()
    }

    private fun text(name: String): String =
        FrozenContract::class.java.getResourceAsStream("/compat/$name")!!.reader().use { it.readText() }
}
