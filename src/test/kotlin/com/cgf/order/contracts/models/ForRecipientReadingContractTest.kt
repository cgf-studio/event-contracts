package com.cgf.order.contracts.models

import com.cgf.location.contracts.models.PlaceSnapshot
import org.apache.avro.Schema
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Four contracts carry both `recipientId` and `forRecipient`, and a reader that gets the rule wrong shows the position
 * of an order placed for someone else to the person who ordered it. Data written before 2.10.0 has no forRecipient: it
 * reads false even with a recipientId, so the order is for someone else when forRecipient is true OR recipientId is set.
 * The rule lives in the field documentation of each contract, in the same words.
 */
class ForRecipientReadingContractTest {

    private val carriers: Map<String, Schema> = mapOf(
        "PlaceSnapshot" to PlaceSnapshot.getClassSchema(),
        "OrderReadyForPickupEvent" to OrderReadyForPickupEvent.getClassSchema(),
        "DeliveryCourierApproachingEvent" to DeliveryCourierApproachingEvent.getClassSchema(),
        "DeliveryCourierArrivedDestinationEvent" to DeliveryCourierArrivedDestinationEvent.getClassSchema(),
    )

    @Test
    fun `every contract that carries forRecipient states that it is read together with recipientId`() {
        carriers.forEach { (name, schema) ->
            val doc = schema.getField("forRecipient").doc()
            assertTrue(
                doc.contains("for someone else when forRecipient is true or recipientId is set"),
                "$name.forRecipient must state the reading rule, was: $doc",
            )
            assertTrue(
                doc.contains("older writer"),
                "$name.forRecipient must say that false with a recipientId is an older writer, was: $doc",
            )
        }
    }

    @Test
    fun `every contract that carries recipientId says it is null once the recipient's account is erased`() {
        carriers.forEach { (name, schema) ->
            val doc = schema.getField("recipientId").doc()
            assertTrue(
                doc.contains("erased") && doc.contains("forRecipient is true"),
                "$name.recipientId must say that erasure nulls it while forRecipient stays true, was: $doc",
            )
        }
    }
}
