package com.exaclast.regimen.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class DoseAlarmSnoozeTest {

  @Test
  fun `snoozeMultiples returns 2x, 3x, 4x for each preset`() {
    assertEquals(listOf(30, 45, 60), snoozeMultiples(15))
    assertEquals(listOf(60, 90, 120), snoozeMultiples(30))
    assertEquals(listOf(90, 135, 180), snoozeMultiples(45))
    assertEquals(listOf(120, 180, 240), snoozeMultiples(60))
  }

  @Test
  fun `snoozeMultiples clamps non-positive base minutes`() {
    assertEquals(listOf(2, 3, 4), snoozeMultiples(0))
    assertEquals(listOf(2, 3, 4), snoozeMultiples(-5))
  }
}
