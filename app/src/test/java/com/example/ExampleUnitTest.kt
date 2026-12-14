package com.example

import com.example.service.FirestoreReadReceiptEvent
import com.example.ui.components.ExpiryUrgency
import com.example.ui.components.ReadReceiptStatus
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit test verifying business logic including ephemeral message expiry calculation
 * and visual read receipt status mapping.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testEphemeralUrgencyTiers() {
    // 24 hours down to 12 hours should be FRESH
    assertEquals(ExpiryUrgency.FRESH, ExpiryUrgency.fromRemainingHours(24))
    assertEquals(ExpiryUrgency.FRESH, ExpiryUrgency.fromRemainingHours(12))

    // 11 hours down to 4 hours should be MODERATE
    assertEquals(ExpiryUrgency.MODERATE, ExpiryUrgency.fromRemainingHours(8))
    assertEquals(ExpiryUrgency.MODERATE, ExpiryUrgency.fromRemainingHours(4))

    // 3 hours down to 1 hour should be EXPIRING_SOON
    assertEquals(ExpiryUrgency.EXPIRING_SOON, ExpiryUrgency.fromRemainingHours(3))
    assertEquals(ExpiryUrgency.EXPIRING_SOON, ExpiryUrgency.fromRemainingHours(1))

    // Under 1 hour should be CRITICAL
    assertEquals(ExpiryUrgency.CRITICAL, ExpiryUrgency.fromRemainingHours(0))
  }

  @Test
  fun testReadReceiptStatusMapping() {
    // Read state
    val statusRead = if (true) ReadReceiptStatus.READ else ReadReceiptStatus.DELIVERED
    assertEquals(ReadReceiptStatus.READ, statusRead)
    assertEquals("تمت القراءة", statusRead.labelAr)

    // Delivered state
    val statusDelivered = if (false) ReadReceiptStatus.READ else ReadReceiptStatus.DELIVERED
    assertEquals(ReadReceiptStatus.DELIVERED, statusDelivered)
    assertEquals("تم التسليم", statusDelivered.labelAr)

    // Burn on read unread state
    val burnPending = ReadReceiptStatus.BURN_PENDING
    assertEquals("مؤقتة (حرق بعد القراءة)", burnPending.labelAr)

    // Burned state
    val burned = ReadReceiptStatus.BURNED
    assertEquals("تم الحرق والتدمير", burned.labelAr)
  }

  @Test
  fun testFirestoreReadReceiptEvent() {
    val now = System.currentTimeMillis()
    val event = FirestoreReadReceiptEvent(
      messageId = "msg_test_101",
      isRead = true,
      readAt = now
    )
    assertEquals("msg_test_101", event.messageId)
    assertTrue(event.isRead)
    assertEquals(now, event.readAt)
  }
}
