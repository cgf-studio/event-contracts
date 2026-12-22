package com.cgf.location.contracts.models

import org.apache.avro.Schema
import kotlin.test.assertTrue

/**
 * The events about a place reach every service that reads the topic, so none of them names where the place is, nor what
 * its owner called it. One list for all of them, so that a field added to one cannot slip past the guard of another.
 */
internal object PositionFreeSchema {

    private val FORBIDDEN_FIELD_NAMES = setOf(
        "latitude", "longitude", "lat", "lon", "lng", "coordinate", "coordinates", "position", "point", "location",
        "pluscode", "label", "placelabel",
    )

    fun assertCarriesNone(schema: Schema) {
        val fieldNames = schema.fields.map { it.name() }

        assertTrue(
            fieldNames.none { it.lowercase() in FORBIDDEN_FIELD_NAMES },
            "${schema.name} must carry no coordinate and no label, found: $fieldNames",
        )
    }
}
