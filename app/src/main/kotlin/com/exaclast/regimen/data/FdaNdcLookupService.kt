package com.exaclast.regimen.data

import com.exaclast.regimen.R
import com.exaclast.regimen.model.Concentration
import com.exaclast.regimen.model.DoseUnit
import com.exaclast.regimen.model.InjectionRoute
import com.exaclast.regimen.model.MedicationForm
import com.exaclast.regimen.model.Message
import com.exaclast.regimen.model.MessageException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class ParsedDrugBarcode(
  val rawBarcode: String,
  val extractedNdc: String,
  val gtin14: String? = null,
  val expirationDateIso: String? = null,
  val lotNumber: String? = null,
  val nonNdcHint: Message? = null,
)

data class FdaDrugLookupResult(
  val ndc11: String?,
  val formulaName: String,
  val brandName: String?,
  val manufacturer: String?,
  val strength: String,
  val form: MedicationForm,
  val defaultDoseUnit: DoseUnit,
  val route: InjectionRoute? = null,
  val vialVolumeMl: Double? = null,
  val packageDescription: String? = null,
  val expirationDateIso: String? = null,
  val lotNumber: String? = null,
)

/**
 * Input signals available from the form or from an OCR label scan to cross-reference against OpenFDA.
 */
data class DrugCrossReferenceCriteria(
  val ndc: String? = null,
  val formulaName: String? = null,
  val brandName: String? = null,
  val strength: String? = null,
  val form: MedicationForm? = null,
  val manufacturer: String? = null,
)

/**
 * A single OpenFDA candidate scored and cross-referenced against [DrugCrossReferenceCriteria].
 */
data class CrossReferencedFdaCandidate(
  val result: FdaDrugLookupResult,
  val score: Int,
  val matchedSignals: List<Message>,
  val missingOrDifferentSignals: List<Message>,
  val matchesName: Boolean,
  /** The name's words are the same, not just close: look-alike drugs differ by a letter or two. */
  val exactNameMatch: Boolean,
  val matchesStrength: Boolean,
  val matchesForm: Boolean,
  val matchesManufacturer: Boolean,
)

sealed class CrossReferenceOutcome {
  data class UnambiguousMatch(val candidate: CrossReferencedFdaCandidate) : CrossReferenceOutcome()
  data class NeedsUserSelection(
    val reason: Message,
    val candidates: List<CrossReferencedFdaCandidate>,
  ) : CrossReferenceOutcome()
  data class NoMatch(val message: Message) : CrossReferenceOutcome()
  data class Error(val message: Message) : CrossReferenceOutcome()
}

@Serializable
internal data class OpenFdaNdcResponse(
  val results: List<OpenFdaDrugItem> = emptyList(),
)

@Serializable
internal data class OpenFdaDrugItem(
  @SerialName("product_ndc") val productNdc: String? = null,
  @SerialName("generic_name") val genericName: String? = null,
  @SerialName("brand_name") val brandName: String? = null,
  @SerialName("labeler_name") val labelerName: String? = null,
  @SerialName("dosage_form") val dosageForm: String? = null,
  val route: List<String> = emptyList(),
  @SerialName("active_ingredients") val activeIngredients: List<OpenFdaIngredient> = emptyList(),
  val packaging: List<OpenFdaPackaging> = emptyList(),
)

@Serializable
internal data class OpenFdaIngredient(
  val name: String? = null,
  val strength: String? = null,
)

@Serializable
internal data class OpenFdaPackaging(
  @SerialName("package_ndc") val packageNdc: String? = null,
  val description: String? = null,
)

object FdaNdcLookupService {

  private class FdaNetworkException : MessageException(Message(R.string.fda_network_error))

  private val BARE_PER_ONE_REGEX = Regex("""/\s*1(?![\d.])(?!\s*[A-Za-z\[])""")

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  /**
   * Parses a scanned 2D GS1 DataMatrix, GTIN-14, EAN-13, UPC-A, or raw NDC string
   * and extracts the underlying NDC (10-digit unhyphenated or 11-digit/hyphenated),
   * plus optional GS1 expiration date `(17)` and lot number `(10)`.
   */
  fun parseDrugBarcode(rawInput: String): ParsedDrugBarcode {
    // Strip AIM symbology identifiers like "]d2", "]C1", "]e0" and leading/trailing whitespace
    val cleaned = rawInput
      .trim()
      .replace(Regex("^\\][A-Za-z][0-9]"), "")
      .trim()

    // 0a. Check if there is an explicit 3-segment hyphenated NDC inside the string (e.g. "41167-4122-2")
    val hyphenatedNdcMatch = Regex("""\b(\d{4,5}-\d{3,4}-\d{1,2})\b""").find(cleaned)
    if (hyphenatedNdcMatch != null) {
      return ParsedDrugBarcode(
        rawBarcode = rawInput,
        extractedNdc = hyphenatedNdcMatch.groupValues[1],
      )
    }

    // 0b. Check for an explicit 2-segment hyphenated product NDC (NDC-9: 5-4, 4-4, or 5-3)
    val productNdcMatch = Regex("""\b(\d{4,5}-\d{3,4})\b""").find(cleaned)
    if (productNdcMatch != null) {
      val token = productNdcMatch.groupValues[1]
      val segs = token.split("-")
      val s1 = segs[0].length
      val s2 = segs[1].length
      if ((s1 == 5 && s2 == 4) || (s1 == 4 && s2 == 4) || (s1 == 5 && s2 == 3)) {
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = token,
        )
      }
    }

    // 1. Check parenthesized GS1 human-readable / scanner format: e.g. (01)00300090085106(17)271231(10)LOT123
    val parenGtinMatch = Regex("""\(01\)\s*(\d{14})""").find(cleaned)
    if (parenGtinMatch != null) {
      val gtin14 = parenGtinMatch.groupValues[1]
      val ndc10 = extractNdc10FromGtin14(gtin14) ?: gtin14
      val exp = Regex("""\(17\)\s*(\d{6})""").find(cleaned)?.groupValues?.getOrNull(1)?.let {
        parseGs1DateToIso(it)
      }
      val lot = Regex("""\(10\)\s*([^\(\u001D\s]+)""").find(cleaned)?.groupValues?.getOrNull(1)
      return ParsedDrugBarcode(
        rawBarcode = rawInput,
        extractedNdc = ndc10,
        gtin14 = gtin14,
        expirationDateIso = exp,
        lotNumber = lot,
      )
    }

    // 2. Check raw GS1 AI stream starting with "01" + 14-digit GTIN (e.g. 01003000900851061727123110LOT123)
    val rawGs1Match = Regex("""^(?:\u001D)?01(\d{14})(.*)$""").find(cleaned)
    if (rawGs1Match != null) {
      val gtin14 = rawGs1Match.groupValues[1]
      val remainder = rawGs1Match.groupValues[2]
      val ndc10 = extractNdc10FromGtin14(gtin14)
      if (ndc10 != null) {
        var expIso: String? = null
        var lot: String? = null
        val expMatch = Regex("""17(\d{6})""").find(remainder)
        if (expMatch != null) {
          expIso = parseGs1DateToIso(expMatch.groupValues[1])
          val afterExp = remainder.substring(expMatch.range.last + 1).trimStart('\u001D')
          if (afterExp.startsWith("10") && afterExp.length > 2) {
            lot = afterExp.substring(2).substringBefore('\u001D').take(20)
          }
        }
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = ndc10,
          gtin14 = gtin14,
          expirationDateIso = expIso,
          lotNumber = lot,
        )
      }
    }

    val digitsOnly = cleaned.filter { it.isDigit() }
    val hasHyphens = cleaned.contains("-")

    if (!hasHyphens) {
      // 3. Pure 14-digit GTIN-14 (e.g. 00300090085106)
      if (digitsOnly.length == 14) {
        extractNdc10FromGtin14(digitsOnly)?.let { ndc10 ->
          return ParsedDrugBarcode(
            rawBarcode = rawInput,
            extractedNdc = ndc10,
            gtin14 = digitsOnly,
          )
        }
      }
      // 4. 13-digit EAN-13 starting with "03" (03 + 10-digit NDC + check digit)
      if (digitsOnly.length == 13 && digitsOnly.startsWith("03")) {
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = digitsOnly.substring(2, 12),
        )
      }
      // 5. 12-digit UPC-A starting with "3" (3 + 10-digit NDC + check digit)
      if (digitsOnly.length == 12 && digitsOnly.startsWith("3")) {
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = digitsOnly.substring(1, 11),
        )
      }

      // 6. Detect short packaging/artwork codes (e.g. 6-digit "824208" on OTC label corners; 8–9 digits may be a product NDC)
      if (digitsOnly.length in 1..7) {
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = cleaned,
          nonNdcHint = Message(id = R.plurals.fda_hint_short_code, args = listOf(cleaned, digitsOnly.length), quantity = digitsOnly.length),
        )
      }

      // 7. Detect pharmacy internal Rx refill barcodes (12+ digits not starting with US drug prefix 3 / 03)
      if (digitsOnly.length >= 12) {
        return ParsedDrugBarcode(
          rawBarcode = rawInput,
          extractedNdc = digitsOnly.take(11),
          nonNdcHint = Message(R.string.fda_hint_pharmacy, cleaned),
        )
      }
    }

    return ParsedDrugBarcode(
      rawBarcode = rawInput,
      extractedNdc = cleaned,
    )
  }

  private fun extractNdc10FromGtin14(gtin14: String): String? {
    if (gtin14.length != 14) return null
    return if (gtin14.substring(1, 3) == "03") {
      gtin14.substring(3, 13)
    } else {
      null
    }
  }

  private fun parseGs1DateToIso(yymmdd: String): String? {
    if (yymmdd.length != 6) return null
    val yy = yymmdd.substring(0, 2).toIntOrNull() ?: return null
    val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return null
    val dd = yymmdd.substring(4, 6).toIntOrNull() ?: return null
    if (mm !in 1..12) return null
    val year = 2000 + yy
    val monthLength = java.time.YearMonth.of(year, mm).lengthOfMonth()
    val day = if (dd == 0) monthLength else dd
    if (day !in 1..monthLength) return null
    return java.time.LocalDate.of(year, mm, day).toString()
  }

  /**
   * Returns all possible canonical 5-4 product NDCs (`XXXXX-XXXX`, i.e. NDC-9) when [rawInput] is a
   * product-level NDC (hyphenated `5-4`, `4-4`, `5-3`, or bare 8- or 9-digit). Returns an empty list
   * for package-level (10/11-digit) or invalid inputs.
   */
  fun candidateNdc9s(rawInput: String): List<String> {
    val parsed = parseDrugBarcode(rawInput)
    val target = parsed.extractedNdc.trim()
    val parts = target.split("-").filter { it.isNotEmpty() }
    if (parts.size == 2) {
      val s1 = parts[0].filter { it.isDigit() }
      val s2 = parts[1].filter { it.isDigit() }
      return when {
        s1.length == 5 && s2.length == 4 -> listOf("$s1-$s2")
        s1.length == 4 && s2.length == 4 -> listOf("0$s1-$s2")
        s1.length == 5 && s2.length == 3 -> listOf("$s1-0$s2")
        else -> emptyList()
      }
    }
    if (parts.size >= 3) return emptyList()
    val digits = target.filter { it.isDigit() }
    return when {
      !target.contains("-") && digits.length == 9 ->
        listOf("${digits.substring(0, 5)}-${digits.substring(5, 9)}")
      !target.contains("-") && digits.length == 8 -> listOf(
        "0${digits.substring(0, 4)}-${digits.substring(4, 8)}",
        "${digits.substring(0, 5)}-0${digits.substring(5, 8)}",
      ).distinct()
      else -> emptyList()
    }
  }

  /**
   * Returns all possible canonical 11-digit NDCs (`XXXXX-XXXX-XX`) for a given input.
   * For an unhyphenated 10-digit NDC (from a barcode), returns all 3 zero-padded possibilities
   * (`0XXXX-XXXX-XX`, `XXXXX-0XXX-XX`, `XXXXX-XXXX-0X`).
   */
  fun candidateNdc11s(rawInput: String): List<String> {
    val parsed = parseDrugBarcode(rawInput)
    val target = parsed.extractedNdc.trim()
    val digits = target.filter { it.isDigit() }
    if (!target.contains("-") && digits.length == 10) {
      val c442 = "0${digits.substring(0, 4)}-${digits.substring(4, 8)}-${digits.substring(8, 10)}"
      val c532 = "${digits.substring(0, 5)}-0${digits.substring(5, 8)}-${digits.substring(8, 10)}"
      val c541 = "${digits.substring(0, 5)}-${digits.substring(5, 9)}-0${digits.substring(9, 10)}"
      return listOf(c442, c532, c541).distinct()
    }
    return listOf(toCanonicalNdc11(target))
  }

  /**
   * Normalizes an NDC when its segmentation is unambiguous (hyphenated 9/10/11-digit, or bare 9/11-digit),
   * while keeping bare unhyphenated 8-digit or 10-digit NDCs intact so [candidateNdc9s] / [candidateNdc11s]
   * can try their possible zero-padded layouts.
   */
  fun normalizeIfUnambiguousNdc(raw: String): String {
    val parsed = parseDrugBarcode(raw)
    val trimmed = parsed.extractedNdc.trim()
    val digits = trimmed.filter { it.isDigit() }
    val productCandidates = candidateNdc9s(raw)
    if (productCandidates.isNotEmpty()) {
      return if (productCandidates.size == 1) productCandidates.single() else digits
    }
    if (!trimmed.contains("-") && digits.length == 10) {
      return digits
    }
    return toCanonicalNdc11(trimmed)
  }

  /**
   * Normalizes a 10-digit hyphenated NDC (4-4-2, 5-3-2, 5-4-1), raw 11-digit string,
   * or barcode string into canonical HIPAA 11-digit format (XXXXX-XXXX-XX).
   */
  fun toCanonicalNdc11(raw: String): String {
    val parsed = parseDrugBarcode(raw)
    val trimmed = parsed.extractedNdc.trim()
    val parts = trimmed.split("-").filter { it.isNotEmpty() }
    if (parts.size == 3) {
      val s1 = parts[0].filter { it.isDigit() }
      val s2 = parts[1].filter { it.isDigit() }
      val s3 = parts[2].filter { it.isDigit() }
      return when {
        s1.length == 5 && s2.length == 4 && s3.length == 2 -> "$s1-$s2-$s3"
        s1.length == 4 && s2.length == 4 && s3.length == 2 -> "0$s1-$s2-$s3"
        s1.length == 5 && s2.length == 3 && s3.length == 2 -> "$s1-0$s2-$s3"
        s1.length == 5 && s2.length == 4 && s3.length == 1 -> "$s1-$s2-0$s3"
        else -> trimmed
      }
    }
    val digits = trimmed.filter { it.isDigit() }
    return when (digits.length) {
      11 -> "${digits.substring(0, 5)}-${digits.substring(5, 9)}-${digits.substring(9, 11)}"
      10 -> "0${digits.substring(0, 4)}-${digits.substring(4, 8)}-${digits.substring(8, 10)}"
      else -> trimmed
    }
  }

  /**
   * Generates candidate OpenFDA `package_ndc` and `product_ndc` search tokens from an NDC-11,
   * product NDC-9, hyphenated NDC, or scanned barcode (GS1 DataMatrix / UPC-A / unhyphenated NDC).
   */
  fun buildOpenFdaSearchQuery(rawNdc: String, includeProducts: Boolean = true): String {
    val parsed = parseDrugBarcode(rawNdc)
    val rawClean = parsed.extractedNdc.trim()
    val packageCandidates = linkedSetOf<String>()
    val productCandidates = linkedSetOf<String>()

    val ndc9s = candidateNdc9s(rawNdc)
    if (ndc9s.isNotEmpty()) {
      if (!includeProducts) return ""
      if (rawClean.contains("-")) {
        val rawSegs = rawClean.split("-")
        if (rawSegs.size == 2) productCandidates.add("${rawSegs[0]}-${rawSegs[1]}")
      }
      for (canonical9 in ndc9s) {
        val (s1, s2) = canonical9.split("-")
        productCandidates.add("$s1-$s2")
        if (s1.startsWith("0")) productCandidates.add("${s1.substring(1)}-$s2")
        if (s2.startsWith("0")) productCandidates.add("$s1-${s2.substring(1)}")
      }
      return productCandidates.joinToString("+OR+") { "product_ndc:\"$it\"" }
    }

    if (rawClean.contains("-")) {
      packageCandidates.add(rawClean)
      val rawSegs = rawClean.split("-")
      if (rawSegs.size >= 2) {
        productCandidates.add("${rawSegs[0]}-${rawSegs[1]}")
      }
    }

    for (canonical in candidateNdc11s(rawNdc)) {
      val parts = canonical.split("-")
      if (parts.size == 3 && parts[0].length == 5 && parts[1].length == 4 && parts[2].length == 2) {
        val (s1, s2, s3) = parts
        packageCandidates.add("$s1-$s2-$s3")
        productCandidates.add("$s1-$s2")
        if (s1.startsWith("0")) {
          val u1 = s1.substring(1)
          packageCandidates.add("$u1-$s2-$s3")
          productCandidates.add("$u1-$s2")
        }
        if (s2.startsWith("0")) {
          val u2 = s2.substring(1)
          packageCandidates.add("$s1-$u2-$s3")
          productCandidates.add("$s1-$u2")
        }
        if (s3.startsWith("0")) {
          val u3 = s3.substring(1)
          packageCandidates.add("$s1-$s2-$u3")
        }
      }
    }

    val clauses = mutableListOf<String>()
    packageCandidates.forEach { clauses.add("packaging.package_ndc:\"$it\"") }
    if (includeProducts) productCandidates.forEach { clauses.add("product_ndc:\"$it\"") }
    return clauses.joinToString("+OR+")
  }

  /**
   * Queries OpenFDA `/drug/ndc.json` for the given NDC-11, product NDC-9, 10-digit NDC, or scanned barcode.
   */
  suspend fun lookupByNdc(rawNdc: String): Result<FdaDrugLookupResult> =
    lookupByNdcWithFetcher(rawNdc, ::fetchHttpUrlOrNullIfNotFound)

  internal suspend fun lookupByNdcWithFetcher(
    rawNdc: String,
    fetch: (String) -> String?,
  ): Result<FdaDrugLookupResult> = withContext(Dispatchers.IO) {
    runCatching {
      val parsedBarcode = parseDrugBarcode(rawNdc)
      val ndc9Candidates = candidateNdc9s(rawNdc)
      if (ndc9Candidates.isNotEmpty()) {
        val responseBody = try {
          fetch(ndcSearchUrl(buildOpenFdaSearchQuery(rawNdc, includeProducts = true)))
        } catch (e: MessageException) {
          throw e
        } catch (_: Exception) {
          throw FdaNetworkException()
        }
        val parsed = responseBody?.let { parseOpenFdaJsonForProductNdc(it, ndc9Candidates) }
          ?: throw MessageException(parsedBarcode.nonNdcHint ?: Message(R.string.fda_no_ndc_record, ndc9Candidates.first()))
        return@runCatching parsed.copy(
          expirationDateIso = parsedBarcode.expirationDateIso,
          lotNumber = parsedBarcode.lotNumber,
        )
      }

      val candidates = candidateNdc11s(rawNdc)
      val primaryNdc11 = candidates.first()
      val digitsOnly = primaryNdc11.filter { it.isDigit() }
      if (digitsOnly.length < 10) {
        throw MessageException(parsedBarcode.nonNdcHint ?: Message(R.string.fda_invalid_ndc))
      }

      // 1. Exact package: a bare 10-digit NDC only has three layouts (4-4-2, 5-3-2, 5-4-1), and the
      //    FDA keeps the 10 digits unique across layouts, so at most one of them is a real package.
      // 2. Only if no package matches (e.g. a size the FDA no longer lists), widen to the product
      //    and keep the entered package code.
      for (includeProducts in listOf(false, true)) {
        val responseBody = try {
          fetch(ndcSearchUrl(buildOpenFdaSearchQuery(rawNdc, includeProducts)))
        } catch (e: MessageException) {
          throw e
        } catch (_: Exception) {
          throw FdaNetworkException()
        } ?: continue
        val parsed = parseOpenFdaJson(responseBody, candidates) ?: continue
        return@runCatching parsed.copy(
          expirationDateIso = parsedBarcode.expirationDateIso,
          lotNumber = parsedBarcode.lotNumber,
        )
      }

      throw MessageException(parsedBarcode.nonNdcHint ?: Message(R.string.fda_no_ndc_record, primaryNdc11))
    }
  }

  private fun ndcSearchUrl(searchClause: String): String {
    val encodedSearch = URLEncoder.encode(searchClause, "UTF-8")
      .replace("%2B", "+")
      .replace("%3A", ":")
      .replace("%22", "\"")
    return "https://api.fda.gov/drug/ndc.json?search=$encodedSearch&limit=10"
  }

  /**
   * Cross-references all available medication data ([DrugCrossReferenceCriteria]) against OpenFDA
   * without making blind assumptions when data is limited or multiple matches exist.
   *
   * Priority 1: If an NDC-11 (or 10-digit NDC) was detected via OCR or entered, query it first.
   *   - If it resolves cleanly in OpenFDA (and does not conflict with another explicitly parsed drug name),
   *     it is sufficient on its own for an immediate [CrossReferenceOutcome.UnambiguousMatch].
   * Priority 2: If no NDC was detected or if the NDC lookup was inconclusive, cross-reference
   *   [DrugCrossReferenceCriteria.formulaName], [DrugCrossReferenceCriteria.brandName],
   *   [DrugCrossReferenceCriteria.strength], [DrugCrossReferenceCriteria.form], and
   *   [DrugCrossReferenceCriteria.manufacturer].
   */
  suspend fun searchAndCrossReference(
    criteria: DrugCrossReferenceCriteria,
  ): CrossReferenceOutcome = searchAndCrossReferenceWithFetcher(criteria, ::fetchHttpUrlOrNullIfNotFound)

  internal suspend fun searchAndCrossReferenceWithFetcher(
    criteria: DrugCrossReferenceCriteria,
    fetch: (String) -> String?,
  ): CrossReferenceOutcome = withContext(Dispatchers.IO) {
    // Priority 1: Check explicit NDC first if available
    if (!criteria.ndc.isNullOrBlank()) {
      val ndcLookup = lookupByNdcWithFetcher(criteria.ndc, fetch)
      val ndcError = ndcLookup.exceptionOrNull()
      if (ndcError is FdaNetworkException) {
        return@withContext CrossReferenceOutcome.Error(ndcError.text)
      }
      val ndcResult = ndcLookup.getOrNull()
      if (ndcResult != null) {
        val scored = scoreCandidateAgainstCriteria(ndcResult, criteria)
        if (ndcMatchIsConclusive(scored, criteria)) {
          val withNdcSignal = scored.copy(
            score = scored.score + 100,
            matchedSignals = listOfNotNull(ndcResult.ndc11?.let { Message(R.string.fda_sig_ndc, it) }) + scored.matchedSignals,
          )
          return@withContext CrossReferenceOutcome.UnambiguousMatch(withNdcSignal)
        }
      }
    }

    val nameQuery = criteria.formulaName?.takeIf { it.isNotBlank() }
      ?: criteria.brandName?.takeIf { it.isNotBlank() }
      ?: return@withContext CrossReferenceOutcome.NoMatch(
        if (!criteria.ndc.isNullOrBlank()) {
          Message(R.string.fda_no_record_for_ndc_no_name, criteria.ndc)
        } else {
          Message(R.string.fda_enter_name)
        }
      )

    // Build OpenFDA search query across generic_name, brand_name, and active_ingredients.name
    val rawPrimaryToken = nameQuery
      .split("/", ",", "(", " ")
      .map { it.trim() }
      .firstOrNull { it.length >= 3 && !it.equals("HCl", ignoreCase = true) }
      ?: nameQuery.trim()
    val deobfuscatedPrimary = DrugLabelParser.deobfuscateOcrWord(rawPrimaryToken)

    val searchClauses = mutableListOf<String>()
    val cleanTokens = listOf(deobfuscatedPrimary, rawPrimaryToken)
      .map { it.replace("\"", "").trim() }
      .filter { it.isNotEmpty() }
      .distinctBy { it.lowercase() }

    for (token in cleanTokens) {
      searchClauses.add("generic_name:\"$token\"")
      searchClauses.add("brand_name:\"$token\"")
      searchClauses.add("active_ingredients.name:\"$token\"")
    }

    // Add a 5-character stem wildcard clause so 1-2 character OCR/typing errors in the middle/end
    // of a drug name still retrieve the candidate family from OpenFDA for strict cross-referencing
    val alphaStem = deobfuscatedPrimary.filter { it.isLetter() }.lowercase()
    if (alphaStem.length >= 5) {
      val stem5 = alphaStem.take(5)
      searchClauses.add("generic_name:${stem5}*")
      searchClauses.add("brand_name:${stem5}*")
      searchClauses.add("active_ingredients.name:${stem5}*")
    }

    if (!criteria.brandName.isNullOrBlank() && !criteria.brandName.equals(rawPrimaryToken, ignoreCase = true)) {
      val bToken = DrugLabelParser.deobfuscateOcrWord(criteria.brandName.trim()).replace("\"", "")
      searchClauses.add("brand_name:\"$bToken\"")
    }

    val rawSearch = searchClauses.distinct().joinToString("+OR+")
    val encodedSearch = URLEncoder.encode(rawSearch, "UTF-8")
      .replace("%2B", "+")
      .replace("%3A", ":")
      .replace("%22", "\"")
      .replace("%2A", "*")
    val urlString = "https://api.fda.gov/drug/ndc.json?search=$encodedSearch&limit=40"

    val responseBody = try {
      fetch(urlString)
    } catch (e: MessageException) {
      return@withContext CrossReferenceOutcome.Error(e.text)
    } catch (_: Exception) {
      return@withContext CrossReferenceOutcome.Error(Message(R.string.fda_network_error))
    }

    val apiResults = if (responseBody != null) parseAllOpenFdaItems(responseBody) else emptyList()

    val scoredCandidates = scoreAndFilterCandidates(apiResults, criteria)
    if (scoredCandidates.isEmpty()) {
      return@withContext CrossReferenceOutcome.NoMatch(
        criteria.strength?.let { Message(R.string.fda_no_records_for_name_strength, nameQuery, it) }
          ?: Message(R.string.fda_no_records_for_name, nameQuery),
      )
    }

    // Decide whether we have 1 unambiguous match across all known criteria or if we MUST ask the user
    return@withContext evaluateDisambiguation(scoredCandidates, criteria)
  }

  /**
   * A complete NDC that resolves to an FDA record settles the lookup, and the record then fills in
   * the strength, form and the rest. The strength read off a label is the noisiest field (OCR
   * glitches like "200 mg/25 S mg"), so it never overrules an NDC.
   *
   * The name still has to agree: a name that is not an exact match means the NDC or the label was
   * misread (a wrong digit can land on a look-alike drug), so the user is asked instead.
   */
  internal fun ndcMatchIsConclusive(
    scored: CrossReferencedFdaCandidate,
    criteria: DrugCrossReferenceCriteria,
  ): Boolean {
    val nameEntered = !criteria.formulaName.isNullOrBlank() || !criteria.brandName.isNullOrBlank()
    return !nameEntered || scored.exactNameMatch
  }

  internal fun scoreAndFilterCandidates(
    rawResults: List<FdaDrugLookupResult>,
    criteria: DrugCrossReferenceCriteria,
  ): List<CrossReferencedFdaCandidate> {
    val hasStrengthCriterion = !criteria.strength.isNullOrBlank()
    val scored = rawResults
      .map { scoreCandidateAgainstCriteria(it, criteria) }
      .filter { it.matchesName }
      .filter { candidate ->
        // Never include a candidate that explicitly contradicts a provided strength
        // unless zero candidates matched the strength.
        !hasStrengthCriterion || candidate.matchesStrength
      }
      .sortedByDescending { it.score }
      // An exact name rules out look-alikes (prednisone vs. prednisolone).
      .let { matches -> if (matches.any { it.exactNameMatch }) matches.filter { it.exactNameMatch } else matches }

    // Deduplicate identical (formulaName, brandName, strength, form, manufacturer) combinations
    return scored.distinctBy {
      listOf(
        it.result.formulaName.lowercase(),
        it.result.brandName?.lowercase().orEmpty(),
        normalizeStrengthNumbers(it.result.strength),
        it.result.form.name,
        it.result.manufacturer?.lowercase().orEmpty(),
      )
    }
  }

  internal fun evaluateDisambiguation(
    candidates: List<CrossReferencedFdaCandidate>,
    criteria: DrugCrossReferenceCriteria,
  ): CrossReferenceOutcome {
    if (candidates.isEmpty()) {
      return CrossReferenceOutcome.NoMatch(Message(R.string.fda_no_records))
    }

    val hasStrength = !criteria.strength.isNullOrBlank()
    val hasMfg = !criteria.manufacturer.isNullOrBlank()

    // Check if multiple distinct strengths exist among candidates
    val distinctStrengths = candidates.map { normalizeStrengthNumbers(it.result.strength) }.distinct()
    // Check if multiple distinct manufacturers/labelers exist among top candidates
    val mfgMatchedSubset = if (hasMfg) {
      candidates.filter { it.matchesManufacturer }
    } else {
      emptyList()
    }

    val effectivePool = if (mfgMatchedSubset.isNotEmpty()) mfgMatchedSubset else candidates

    // Only auto-select a single match when:
    // 1. Effective pool has 1 unique product AND
    // 2. If OpenFDA has multiple strengths, the user/label provided the strength AND it matched!
    if (effectivePool.size == 1 && (hasStrength || distinctStrengths.size == 1)) {
      val single = effectivePool.first()
      // A close name may be a different drug, so it's never filled in without asking.
      if (!single.exactNameMatch) {
        return CrossReferenceOutcome.NeedsUserSelection(
          reason = Message(R.string.fda_reason_name_differs),
          candidates = effectivePool,
        )
      }
      // If manufacturer was NOT provided and there were other manufacturers in `candidates`, do not guess the manufacturer!
      if (!hasMfg && candidates.size > 1) {
        return CrossReferenceOutcome.NeedsUserSelection(
          reason = Message(R.string.fda_reason_many_manufacturers, single.result.formulaName, single.result.strength),
          candidates = candidates.take(10),
        )
      }
      return CrossReferenceOutcome.UnambiguousMatch(single)
    }

    val reason = when {
      !hasStrength && distinctStrengths.size > 1 ->
        Message(R.string.fda_reason_many_strengths, distinctStrengths.take(4).joinToString(", "))
      hasMfg && mfgMatchedSubset.size > 1 ->
        Message(R.string.fda_reason_many_packages, criteria.manufacturer)
      else ->
        Message(R.plurals.fda_reason_found, listOf(candidates.size), quantity = candidates.size)
    }

    return CrossReferenceOutcome.NeedsUserSelection(
      reason = reason,
      candidates = effectivePool.ifEmpty { candidates }.take(10),
    )
  }

  internal fun scoreCandidateAgainstCriteria(
    candidate: FdaDrugLookupResult,
    criteria: DrugCrossReferenceCriteria,
  ): CrossReferencedFdaCandidate {
    var score = 0
    val matched = mutableListOf<Message>()
    val missingOrDiff = mutableListOf<Message>()

    // 1. Name cross-reference (Formula / Generic & Brand) with OCR-tolerant fuzzy matching
    val qFormula = criteria.formulaName?.trim()?.lowercase().orEmpty()
    val qBrand = criteria.brandName?.trim()?.lowercase().orEmpty()
    val cFormula = candidate.formulaName.lowercase()
    val cBrand = candidate.brandName?.lowercase().orEmpty()

    var matchesName = false
    var exactNameMatch = false
    if (qFormula.isNotEmpty()) {
      val qTokens = extractAlphaTokens(qFormula)
      val cTokens = extractAlphaTokens(cFormula) + extractAlphaTokens(cBrand)
      if (qTokens.isNotEmpty() && qTokens.all { qt -> cTokens.any { ct -> tokensMatchFuzzy(qt, ct) } }) {
        matchesName = true
        val exactMatch = qTokens.all { qt -> qt in cTokens }
        exactNameMatch = exactMatch
        score += if (exactMatch) 40 else 34
        matched.add(
          Message(if (exactMatch) R.string.fda_sig_formula else R.string.fda_sig_formula_fuzzy, candidate.formulaName),
        )
      }
    }
    if (qBrand.isNotEmpty()) {
      val qBrandTokens = extractAlphaTokens(qBrand)
      val cBrandTokens = extractAlphaTokens(cBrand) + extractAlphaTokens(cFormula)
      val exactBrand = cBrand.contains(qBrand) ||
        qBrand.contains(cBrand.takeIf { it.isNotEmpty() } ?: "___") ||
        cFormula.contains(qBrand)
      val fuzzyBrand = qBrandTokens.isNotEmpty() &&
        qBrandTokens.all { qt -> cBrandTokens.any { ct -> tokensMatchFuzzy(qt, ct) } }
      if (exactBrand || fuzzyBrand) {
        matchesName = true
        if (qBrandTokens.isNotEmpty() && qBrandTokens.all { qt -> qt in cBrandTokens }) exactNameMatch = true
        score += if (exactBrand) 35 else 30
        matched.add(Message(R.string.fda_sig_brand, candidate.brandName ?: candidate.formulaName))
      } else {
        missingOrDiff.add(Message(R.string.fda_sig_brand_differs, candidate.brandName ?: Message(R.string.fda_generic)))
      }
    }

    if (matchesName && !exactNameMatch) {
      missingOrDiff.add(Message(R.string.fda_sig_name_differs, candidate.formulaName))
    }

    // 2. Strength cross-reference
    val qStrength = criteria.strength?.trim().orEmpty()
    var matchesStrength = false
    if (qStrength.isNotEmpty()) {
      // Numeric comparison only — substring matching would equate 5 mg with 0.5 / 2.5 / 25 mg.
      if (DrugStrength.equivalent(qStrength, candidate.strength)) {
        matchesStrength = true
        score += 45
        matched.add(Message(R.string.fda_sig_strength, candidate.strength))
      } else {
        score -= 40
        missingOrDiff.add(Message(R.string.fda_sig_strength_is, candidate.strength, qStrength))
      }
    } else {
      missingOrDiff.add(Message(R.string.fda_sig_strength_unspecified, candidate.strength))
    }

    // 3. Dosage Form cross-reference
    var matchesForm = false
    if (criteria.form != null) {
      if (candidate.form == criteria.form) {
        matchesForm = true
        score += 20
        matched.add(Message(R.string.fda_sig_form, candidate.form))
      } else {
        score -= 15
        missingOrDiff.add(Message(R.string.fda_sig_form_is, candidate.form))
      }
    }

    // 4. Manufacturer / Labeler cross-reference (with OCR-tolerant fuzzy matching)
    val qMfg = criteria.manufacturer?.trim().orEmpty()
    var matchesMfg = false
    if (qMfg.isNotEmpty()) {
      val qMfgTokens = extractAlphaTokens(qMfg.lowercase()).filter {
        it !in setOf("inc", "llc", "ltd", "corp", "company", "pharmaceuticals", "pharma", "usa", "mfg")
      }
      val cMfgTokens = extractAlphaTokens(candidate.manufacturer?.lowercase().orEmpty()).filter {
        it !in setOf("inc", "llc", "ltd", "corp", "company", "pharmaceuticals", "pharma", "usa", "mfg")
      }
      if (qMfgTokens.isNotEmpty() && qMfgTokens.any { qt -> cMfgTokens.any { ct -> tokensMatchFuzzy(qt, ct) } }) {
        matchesMfg = true
        score += 45
        matched.add(Message(R.string.fda_sig_mfg, candidate.manufacturer.orEmpty()))
      } else {
        missingOrDiff.add(Message(R.string.fda_sig_mfg_other, candidate.manufacturer ?: Message(R.string.fda_unknown)))
      }
    }

    return CrossReferencedFdaCandidate(
      result = candidate,
      score = score,
      matchedSignals = matched,
      missingOrDifferentSignals = missingOrDiff,
      matchesName = matchesName,
      exactNameMatch = exactNameMatch,
      matchesStrength = matchesStrength,
      matchesForm = matchesForm,
      matchesManufacturer = matchesMfg,
    )
  }

  private fun extractAlphaTokens(input: String): List<String> {
    return Regex("""[a-z0-9]{3,}""")
      .findAll(input.lowercase())
      .map { DrugLabelParser.deobfuscateOcrWord(it.value).lowercase() }
      .filter { it !in setOf("hcl", "hydrochloride", "sulfate", "sodium", "tablet", "tablets", "capsule", "capsules") }
      .toList()
  }

  /**
   * OCR-tolerant token matcher:
   * - Normalizes OCR lookalike digits (`0`->`o`, `1`->`i`, `5`->`s`, `8`->`b`, `2`->`z`) and `l`/`i` equivalence.
   * - Accepts exact or substring matches (for tokens >= 4 chars).
   * - Accepts Levenshtein edit distance <= 1 for 5..7 char tokens, and <= 2 for 8+ char tokens
   *   (e.g., "amoxicill1n" or "amoxicilin" -> "amoxicillin").
   */
  internal fun tokensMatchFuzzy(queryToken: String, candidateToken: String): Boolean {
    val q = DrugLabelParser.deobfuscateOcrWord(queryToken).lowercase()
    val c = DrugLabelParser.deobfuscateOcrWord(candidateToken).lowercase()
    if (q == c) return true
    if (q.length >= 4 && c.length >= 4 && (c.contains(q) || q.contains(c))) return true

    // Normalize l/i confusions for edit distance comparison
    val qNorm = q.replace('l', 'i')
    val cNorm = c.replace('l', 'i')
    if (qNorm == cNorm) return true

    val minLen = minOf(qNorm.length, cNorm.length)
    val maxAllowedDist = when {
      minLen >= 8 -> 2
      minLen >= 5 -> 1
      else -> 0
    }
    if (maxAllowedDist == 0) return false
    if (kotlin.math.abs(qNorm.length - cNorm.length) > maxAllowedDist) return false
    return levenshteinDistance(qNorm, cNorm) <= maxAllowedDist
  }

  internal fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)

    for (i in a.indices) {
      curr[0] = i + 1
      for (j in b.indices) {
        val cost = if (a[i] == b[j]) 0 else 1
        curr[j + 1] = minOf(
          curr[j] + 1,
          prev[j + 1] + 1,
          prev[j] + cost,
        )
      }
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[b.length]
  }

  private fun normalizeStrengthNumbers(raw: String): String {
    return raw.lowercase()
      .replace(" ", "")
      .replace("/1ml", "/ml")
      .trim()
  }

  internal fun parseAllOpenFdaItems(rawJson: String): List<FdaDrugLookupResult> {
    val response = runCatching { json.decodeFromString<OpenFdaNdcResponse>(rawJson) }.getOrNull()
      ?: return emptyList()
    return response.results.mapNotNull { item ->
      val pkgNdc = item.packaging.firstOrNull()?.packageNdc
      val fallbackNdc = pkgNdc?.let { toCanonicalNdc11(it) }
      mapOpenFdaItemToResult(item, fallbackNdc)
    }
  }

  /**
   * Maps a product-NDC (NDC-9) OpenFDA response to [FdaDrugLookupResult], keeping the canonical
   * `XXXXX-XXXX` product NDC rather than inventing a package suffix. Returns null if zero items match
   * or an ambiguous unhyphenated 8-digit code collides across multiple distinct products.
   */
  internal fun parseOpenFdaJsonForProductNdc(rawJson: String, requestedNdc9s: List<String>): FdaDrugLookupResult? {
    val response = runCatching { json.decodeFromString<OpenFdaNdcResponse>(rawJson) }.getOrNull()
      ?: return null
    val requestedSet = requestedNdc9s.toSet()
    val matchingItems = response.results.filter { productPartOfItem(it) in requestedSet }
    if (matchingItems.isEmpty()) return null
    if (matchingItems.size > 1 && requestedNdc9s.size > 1) return null
    val item = matchingItems.first()
    val matchedNdc9 = productPartOfItem(item) ?: requestedNdc9s.first()
    return mapOpenFdaItemToResult(item, matchedProductNdc9 = matchedNdc9)
  }

  /**
   * Maps an NDC search response to the entered package. [requestedNdc11s] are the canonical
   * NDC-11 readings of the input (one for an 11-digit/hyphenated NDC, up to three for a bare
   * 10-digit one). A product usually has several packages (bottle sizes); the result must be the
   * package that was entered, not whichever the FDA lists first.
   */
  internal fun parseOpenFdaJson(rawJson: String, requestedNdc11s: List<String>): FdaDrugLookupResult? {
    val response = runCatching { json.decodeFromString<OpenFdaNdcResponse>(rawJson) }.getOrNull()
      ?: return null
    val requested = requestedNdc11s.map { toCanonicalNdc11(it) }.toSet()
    val requestedProducts = requested.map { productPartOf(it) }.toSet()
    val items = response.results
    val item = items.firstOrNull { it -> it.packaging.any { pkg -> pkg.canonicalNdc11() in requested } }
      ?: items.firstOrNull { productPartOfItem(it) in requestedProducts }
      ?: items.firstOrNull()
      ?: return null
    return mapOpenFdaItemToResult(item, requestedNdc11s.firstOrNull(), requested)
  }

  /** "45802-0112-22" -> "45802-0112" */
  private fun productPartOf(canonicalNdc11: String): String = canonicalNdc11.substringBeforeLast('-')

  private fun OpenFdaPackaging.canonicalNdc11(): String? = packageNdc?.let { toCanonicalNdc11(it) }

  /** The item's canonical 5-4 product code, from a package (always 3-segment) or the product NDC. */
  private fun productPartOfItem(item: OpenFdaDrugItem): String? {
    item.packaging.firstNotNullOfOrNull { it.canonicalNdc11() }
      ?.takeIf { it.length == 13 }
      ?.let { return productPartOf(it) }
    return item.productNdc?.let { toCanonicalNdc11("$it-00") }?.takeIf { it.length == 13 }?.let { productPartOf(it) }
  }

  private fun mapOpenFdaItemToResult(
    item: OpenFdaDrugItem,
    fallbackCanonicalNdc11: String? = null,
    requestedNdc11s: Set<String> = emptySet(),
    matchedProductNdc9: String? = null,
  ): FdaDrugLookupResult? {
    val rawGeneric = item.genericName?.takeIf { it.isNotBlank() }
      ?: item.activeIngredients.mapNotNull { it.name }.joinToString(" / ").takeIf { it.isNotBlank() }
      ?: item.brandName
      ?: return null

    // 1. The entered package itself. 2. The product matched but this package isn't listed (e.g.
    // discontinued size): keep the entered NDC in the layout that matches the product.
    // 3. For an NDC-9 lookup, keep the product NDC and only infer a package when a single one exists.
    // 4. No NDC was entered (name search): the first listed package.
    val matchedPackage = item.packaging.firstOrNull { it.canonicalNdc11() in requestedNdc11s }
    val itemProduct = productPartOfItem(item)
    val enteredForProduct = requestedNdc11s.firstOrNull { productPartOf(it) == itemProduct }
    val chosenPackage = when {
      matchedProductNdc9 != null -> item.packaging.singleOrNull()
      matchedPackage != null -> matchedPackage
      enteredForProduct == null -> item.packaging.firstOrNull()
      else -> null
    }
    val resolvedNdc11 = matchedProductNdc9
      ?: matchedPackage?.canonicalNdc11()
      ?: enteredForProduct
      ?: chosenPackage?.canonicalNdc11()
      ?: fallbackCanonicalNdc11

    val formulaName = formatTitleCase(rawGeneric)
    val brandName = item.brandName?.takeIf { it.isNotBlank() }?.let { formatTitleCase(it) }
    val manufacturer = item.labelerName?.takeIf { it.isNotBlank() }

    val rawStrength = item.activeIngredients
      .mapNotNull { it.strength?.trim() }
      .filter { it.isNotEmpty() }
      .joinToString(" / ")
      .let { normalizeStrengthText(it) }
      .ifBlank { "See package" }

    val packageDesc = chosenPackage?.description
    val form = if (matchedProductNdc9 != null && chosenPackage == null) {
      item.packaging.map { mapDosageForm(item.dosageForm, it.description, item.route) }.distinct().singleOrNull()
        ?: mapDosageForm(item.dosageForm, null, item.route)
    } else {
      mapDosageForm(item.dosageForm, packageDesc, item.route)
    }
    val route = mapRoute(item.route, form)
    val defaultUnit = when {
      // Insulin and other biologics are dosed in units.
      form.isInjectable && Concentration.parse(rawStrength)?.unit == Concentration.AmountUnit.UNITS -> DoseUnit.UNITS
      form.isInjectable -> DoseUnit.MG
      form == MedicationForm.TABLET || form == MedicationForm.CHEWABLE -> DoseUnit.TABLET
      form == MedicationForm.CAPSULE -> DoseUnit.CAPSULE
      form == MedicationForm.SOFTGEL -> DoseUnit.SOFTGEL
      form == MedicationForm.GUMMY -> DoseUnit.GUMMY
      form == MedicationForm.POWDER -> DoseUnit.SCOOP
      form == MedicationForm.TOPICAL -> DoseUnit.APPLICATION
      form == MedicationForm.LIQUID -> DoseUnit.ML
      form == MedicationForm.INHALER -> DoseUnit.PUFF
      form == MedicationForm.DROPS -> DoseUnit.DROP
      else -> DoseUnit.MG
    }

    val vialVolumeMl = if (matchedProductNdc9 != null && chosenPackage == null) {
      item.packaging.mapNotNull { parseVialVolumeMl(it.description) }.distinct().singleOrNull()
    } else {
      parseVialVolumeMl(packageDesc)
    }

    return FdaDrugLookupResult(
      ndc11 = resolvedNdc11,
      formulaName = formulaName,
      brandName = brandName,
      manufacturer = manufacturer,
      strength = rawStrength,
      form = form,
      defaultDoseUnit = defaultUnit,
      route = route,
      vialVolumeMl = vialVolumeMl,
      packageDescription = packageDesc,
    )
  }

  /**
   * Fetches a URL from OpenFDA. Returns `null` on HTTP 404 (OpenFDA's documented empty-match status),
   * and throws [MessageException] for connectivity, timeout, or non-404 HTTP errors so offline
   * failures are never misreported as "no matching FDA record".
   */
  private fun fetchHttpUrlOrNullIfNotFound(urlString: String): String? {
    val connection = try {
      (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8_000
        readTimeout = 8_000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "RegimenAndroid/1.0")
      }
    } catch (_: Exception) {
      throw FdaNetworkException()
    }
    try {
      val code = connection.responseCode
      return when {
        code in 200..299 -> connection.inputStream.bufferedReader().use { it.readText() }
        code == HttpURLConnection.HTTP_NOT_FOUND -> null
        else -> throw FdaNetworkException()
      }
    } catch (e: MessageException) {
      throw e
    } catch (_: Exception) {
      throw FdaNetworkException()
    } finally {
      connection.disconnect()
    }
  }

  /**
   * FDA dosage forms describe the drug ("INJECTION, SOLUTION"), not the device. Pens,
   * auto-injectors and prefilled syringes only show up in the packaging container type
   * ("3 mL in 1 SYRINGE, PLASTIC"), while vials say "VIAL". Some devices are listed as a KIT.
   */
  internal fun mapDosageForm(
    rawDosageForm: String?,
    packageDescription: String? = null,
    routes: List<String> = emptyList(),
  ): MedicationForm {
    val upper = rawDosageForm?.uppercase().orEmpty()
    // Some injectables are listed as a plain "SOLUTION" (e.g. Enbrel); the route gives them away.
    val parenteral = routes.any { r -> PARENTERAL_ROUTES.any { r.uppercase().contains(it) } }
    val injectable = upper.contains("INJECTION") || upper.contains("INJECTABLE") || parenteral
    return when {
      injectable || upper == "KIT" -> when (injectionDevice(packageDescription)) {
        MedicationForm.INJECTABLE_PEN -> MedicationForm.INJECTABLE_PEN
        MedicationForm.INJECTABLE_VIAL -> MedicationForm.INJECTABLE_VIAL
        else -> if (injectable) MedicationForm.INJECTABLE_VIAL else MedicationForm.OTHER
      }
      upper.contains("TABLET") -> MedicationForm.TABLET
      upper.contains("CAPSULE") -> MedicationForm.CAPSULE
      upper.contains("GEL") || upper.contains("CREAM") || upper.contains("OINTMENT") ||
        upper.contains("PATCH") || upper.contains("LOTION") -> MedicationForm.TOPICAL
      upper.contains("AEROSOL") || upper.contains("INHAL") || upper.contains("SPRAY") -> MedicationForm.INHALER
      upper.contains("OPHTHALMIC") || upper.contains("OTIC") || upper.contains("DROP") -> MedicationForm.DROPS
      upper.contains("SOLUTION") || upper.contains("SUSPENSION") || upper.contains("SYRUP") ||
        upper.contains("ELIXIR") || upper.contains("LIQUID") -> MedicationForm.LIQUID
      else -> MedicationForm.OTHER
    }
  }

  internal fun mapRoute(routes: List<String>, form: MedicationForm): InjectionRoute? {
    if (!form.isInjectable) return null
    val joined = routes.joinToString(" ").uppercase()
    return when {
      joined.contains("SUBCUTANEOUS") -> InjectionRoute.SC
      joined.contains("INTRAMUSCULAR") -> InjectionRoute.IM
      joined.contains("INTRADERMAL") -> InjectionRoute.INTRADERMAL
      joined.contains("INTRAVENOUS") -> InjectionRoute.IV
      else -> InjectionRoute.IM
    }
  }

  internal fun normalizeStrengthText(raw: String): String {
    return raw
      .replace("/1mL", "/mL", ignoreCase = true)
      .replace("/1L", "/L", ignoreCase = true)
      // Only drop a bare "/1" (per dose unit); "/1.5mL" and "/10mL" are real denominators.
      .replace(BARE_PER_ONE_REGEX, "")
      .trim()
  }

  /**
   * Collapses repeated identical multi-salt strengths for display in the FDA match dialog
   * (e.g. "2.5 mg / 2.5 mg / 2.5 mg / 2.5 mg" -> "4 × 2.5 mg") without summing them.
   */
  internal fun displayStrength(raw: String): String {
    val parts = raw.split('/').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size < 2) return raw
    val collapsed = mutableListOf<String>()
    var i = 0
    while (i < parts.size) {
      val current = parts[i]
      val key = current.lowercase().replace(Regex("\\s+"), " ")
      var count = 1
      while (i + count < parts.size && parts[i + count].lowercase().replace(Regex("\\s+"), " ") == key) {
        count++
      }
      collapsed += if (count > 1) "$count × $current" else current
      i += count
    }
    return collapsed.joinToString(" / ")
  }

  private val PARENTERAL_ROUTES = listOf("SUBCUTANEOUS", "INTRAMUSCULAR", "INTRAVENOUS", "INTRADERMAL")

  /** The innermost container in a package description: a vial, or a prefilled device. */
  internal fun injectionDevice(packageDescription: String?): MedicationForm? {
    val upper = packageDescription?.uppercase() ?: return null
    val vial = upper.lastIndexOf("VIAL")
    val device = listOf("SYRINGE", "CARTRIDGE", "INJECTOR", " PEN").maxOf { upper.lastIndexOf(it) }
    return when {
      vial < 0 && device < 0 -> null
      device > vial -> MedicationForm.INJECTABLE_PEN
      else -> MedicationForm.INJECTABLE_VIAL
    }
  }

  /** Volume of one vial or prefilled device, e.g. "10 mL in 1 VIAL" or ".3 mL in 1 SYRINGE". */
  internal fun parseVialVolumeMl(packageDescription: String?): Double? {
    if (packageDescription.isNullOrBlank()) return null
    val regex = Regex(
      """([0-9]*\.?[0-9]+)\s*mL\s+in\s+1\s+(?:VIAL|SYRINGE|CARTRIDGE|INJECTOR|PEN)""",
      RegexOption.IGNORE_CASE,
    )
    val match = regex.find(packageDescription) ?: return null
    return match.groupValues.getOrNull(1)?.toDoubleOrNull()
  }

  private fun formatTitleCase(input: String): String {
    return input.trim().split(Regex("\\s+")).joinToString(" ") { word ->
      if (word.length <= 3 && word.all { it.isUpperCase() } && word in setOf("HCL", "XR", "ER", "SR", "USP")) {
        word
      } else {
        word.lowercase().replaceFirstChar { it.uppercase() }
      }
    }
  }
}
