package com.exaclast.regimen.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberInputTest {

  @Test
  fun filterNdc_keepsOnlyDigitsAndHyphens() {
    assertEquals("00781-1852-20", NumberInput.filterNdc("00781-1852-20"))
    // Pasted text: prefix, spaces, letters and other punctuation are dropped.
    assertEquals("00781-1852-20", NumberInput.filterNdc("NDC 00781-1852-20"))
    assertEquals("007811852", NumberInput.filterNdc(" 00781 1852 "))
    // Only the ASCII hyphen counts, not an en dash.
    assertEquals("00781", NumberInput.filterNdc("0078–1."))
    assertEquals("", NumberInput.filterNdc("abc"))
    // Digits from other scripts aren't digits here.
    assertEquals("12", NumberInput.filterNdc("1٣٤2"))
  }

  @Test
  fun parseDecimal_acceptsCommonDoseNotations() {
    mapOf(
      "1" to 1.0,
      "0.5" to 0.5,
      "0,5" to 0.5,
      ".5" to 0.5,
      " 2.25 " to 2.25,
      "1/2" to 0.5,
      "1 1/2" to 1.5,
      "½" to 0.5,
      "1½" to 1.5,
      "100" to 100.0,
    ).forEach { (text, expected) ->
      assertEquals(text, expected, NumberInput.parseDecimal(text)!!, 1e-9)
    }
  }

  @Test
  fun parseDecimal_rejectsAnythingAmbiguousInsteadOfGuessing() {
    listOf("", "  ", "4h", "two", "1.2.3", "1/0", "1 3/2", "1,000", "-1", "5 mg", "1e3", "9".repeat(400), "${"9".repeat(400)}/2").forEach { text ->
      assertNull(text, NumberInput.parseDecimal(text))
    }
  }

  @Test
  fun fieldChecks_neverSubstituteDefaults() {
    assertFalse(checkRequiredPositiveDecimal("").isValid)
    assertFalse(checkRequiredPositiveDecimal("0").isValid)
    assertEquals(FieldCheck.Valid(0.5), checkRequiredPositiveDecimal("0,5"))

    assertEquals(FieldCheck.Valid(null), checkOptionalPositiveDecimal(""))
    assertFalse("4h must not become 'no limit'", checkOptionalPositiveDecimal("4h").isValid)
    assertEquals(FieldCheck.Valid(4.0), checkOptionalPositiveDecimal("4"))

    assertEquals(FieldCheck.Valid(25), checkOptionalPositiveInt("25"))
    assertFalse(checkOptionalPositiveInt("25.5").isValid)
    assertFalse(checkRequiredPositiveInt("0").isValid)
    assertTrue(checkRequiredPositiveInt("7").isValid)
  }

  @Test
  fun parseIsoDate_isStrict() {
    assertEquals(LocalDate.of(2026, 11, 3), NumberInput.parseIsoDate("2026-11-03"))
    assertNull(NumberInput.parseIsoDate("11/03/2026"))
    assertNull(NumberInput.parseIsoDate("2026-13-01"))
    assertNull(NumberInput.parseIsoDate("2026-2-3"))
  }

  @Test
  fun filterIcd10_normalizesAndCapsCharacters() {
    assertEquals("E11.9", NumberInput.filterIcd10("e11.9"))
    assertEquals("S72.001A", NumberInput.filterIcd10("s72.001a"))
    assertEquals("E11.9", NumberInput.filterIcd10("..e11..9"))
    assertEquals("J01.90", NumberInput.filterIcd10(" J01.90 "))
    assertEquals("S72.001A", NumberInput.filterIcd10("s72.001abc"))
    assertEquals("", NumberInput.filterIcd10("...---"))
  }

  @Test
  fun npiValidationHint_checksTenDigitsWhenNonBlank() {
    assertNull(NumberInput.npiValidationHint(""))
    assertNull(NumberInput.npiValidationHint("   "))
    assertNull(NumberInput.npiValidationHint("1234567890"))
    val partial = NumberInput.npiValidationHint("12345")
    assertEquals("NPI is 10 digits (5 of 10)", partial?.resolve(com.exaclast.regimen.TestTexts))
  }

  @Test
  fun icd10ValidationHint_validatesFormatWhenNonBlank() {
    assertNull(NumberInput.icd10ValidationHint(""))
    assertNull(NumberInput.icd10ValidationHint("E11.9"))
    assertNull(NumberInput.icd10ValidationHint("S72.001A"))
    assertNull(NumberInput.icd10ValidationHint("J01"))
    assertNull(NumberInput.icd10ValidationHint("U07.1"))
    assertEquals(
      "Format: letter + 2 digits, optional . and up to 4 characters (e.g. E11.9)",
      NumberInput.icd10ValidationHint("E1")?.resolve(com.exaclast.regimen.TestTexts),
    )
    assertEquals(
      "Format: letter + 2 digits, optional . and up to 4 characters (e.g. E11.9)",
      NumberInput.icd10ValidationHint("11.9")?.resolve(com.exaclast.regimen.TestTexts),
    )
  }
}
