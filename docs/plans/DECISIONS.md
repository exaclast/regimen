# Regimen Decisions

Why things are the way they are. Tasks live in `BACKLOG.md`; how the app works today is in `AGENTS.md`.
When a decision is made, add it here with the date. When one is reversed, say so rather than deleting it.

---

## Waiting on you

| ID | Question | Recommendation |
|----|----------|----------------|
| D-5 | **Should a History tab replace Providers and Indications in the bottom bar?** Proposed 2026-11-03, before those became optional tabs | Keep four tabs; reach history from the medication page and the calendar |
| D-7 | **Where does list/detail start, and which tabs get it?** At 852 dp (foldable inner) two panes are tight and one column already looks good | Start around 1,000 dp; all three tabs for consistency |
| D-8 | **Today in wide windows: a grid or a capped column?** | Try the grid (T-070) after the width cap (T-066) |
| D-9 | **How does a watch get its data?** A companion that talks to the phone, or a standalone app with its own copy kept in step by sync. See `designs/wear-os.md` | Companion first: it needs no sync, and standalone can follow once sync (M6) exists |

---

## Made

### Data and compatibility

- **Plaintext database excluded from Android Auto Backup (D-3, T-052).** Protected by device backup encryption rather than
  the user's passphrase; Regimen provides its own encrypted backup and restore. Excluded in `backup_rules.xml` and
  `data_extraction_rules.xml`.
- **No backup-format compatibility yet.** There are no users. The backup format is v1. Backups from before the Indications
  rename lose their indications.
- **The database does migrate,** so dev installs keep their data (user decision, 2026-11-09). `RegimenDatabase` is at v6:
  v2 renamed `prescribers`, v3 renamed `conditions` and moved medication link keys, v4 turned the rotation switch into a
  site mode, v5 turned the free-text syringe description into a syringe type, v6 added `deleted_at` soft-deletion on
  `time_buckets` (T-061). Rows from before indication kinds become Chronic.
- **After the first stable release,** both the database and the backup format need real migrations. Anything that reshapes
  data should land before then (milestone M3 — shipped in v0.9).

### Sync

- **Any device can log.** The device marked Primary only decides conflicts: it keeps its own version and others defer.
- **Two non-primary devices:** first to sync wins. No per-record "edited by" tracking.
- **The same dose logged on two devices:** keep one, tombstone the other, tell the user.
- **Reminders ring only on the primary by default,** with a per-device switch (built with sync).
- **Shared settings:** patient name, provider and indication tracking. **Per device:** reminders, alarms, theme, FDA consent,
  medication grouping.
- **Encryption:** a random data key wrapped by a passphrase key in every file's header. The recovery code is the data key.
- **Timing:** pull on open (rate-limited), at each window start, and periodically. Never block a reminder on the network.
  Push about 30 s after the last change and when the app goes to the background.
- **Data split:** one small file for meds, schedules, windows and settings; logs sharded by dose month. Sharding is
  transport-only, added when size warrants.

### Dosing

- **Daily limits count the calendar day a dose was taken (D-2, confirmed 2026-11-30),** with exceptions in `AGENTS.md`: rolling 24 hours would falsely block a once-daily dose taken at a slightly earlier time the next day.
- **Pacing limits disable single-tap Take, while keeping "Take anyway…" with confirmation (D-4, 2026-11-30).** Everywhere a dose can be logged (`TodayScreen`, `MedicationDetailScreen`, `DoseAlarmActivity`), a dose over a minimum interval or daily limit shows `"Take anyway…"` / `"Take all anyway…"` and opens an explanation/confirmation dialog instead of logging on one tap; notifications replace single-tap Take with `"Take anyway…"` (or `"Take N ready"` + `"Open"` when mixed) to open confirmation.
- **Windows always sort by start time** (2026-11-03). Manual reordering was removed.
- **A dose logged at another time is paced at that time,** counting only earlier doses toward the interval, and all of that
  day toward daily limits (2026-11-09).
- **Editing a logged dose doesn't re-check pacing.** It corrects what already happened.
- **Supply is derived, not decremented,** so two devices logging can't conflict (T-095).

### Medications and scanning

- **Photos are read with OCR and only text reaches Gemini Nano,** because AICore's safety check refuses many label photos
  but accepts the same label as text (2026-11-09).
- **No hard-coded OCR parsing,** at the user's request.
- **A complete NDC that resolves to an FDA record overrides the strength read from a label.** The name must still match
  exactly.
- **FDA autofill never applies a non-exact name without asking.**
- **Prefer NDC + manufacturer when evidence matches; otherwise fall back to RxCUI (`T-124`, 2026-11-15).** OpenFDA NDC lookup stays authoritative when an NDC or an exact/probable match including manufacturer is present (supplying `ndc11`, manufacturer, and package/vial volume). When package or labeler signals are missing or ambiguous, resolve at the RxNorm (`RxCUI` SCD/SBD) level instead of guessing a manufacturer or `ndc11`.
- **No separate concentration field** (2026-11-12, T-112). It duplicated the strength. The amount per mL is worked out
  from the strength, which stays the one thing typed.
- **Sites have three modes: Off, Record, Rotate** (2026-11-12, T-111), on every form that has sites. Recording where a
  dose went doesn't imply rotating. Only injectables default to Rotate.
- **Dose changes are steps with an effective date, not edits** (2026-11-12, T-113), so a titration keeps its history and
  can be planned ahead. The record is a `MedicationAdjustment` on the medication (user's name, 2026-11-13). It covers dose
  per schedule, default dose, strength and injection details. Changes to windows, frequency, or date ranges version the
  schedule itself by ending the prior schedule before the effective date and starting a new version (T-014, T-015).
- **Editors show today's values and ask "From a date" or "Correction"** when a tracked value changes and doses were
  logged (2026-11-13). A correction rewrites whichever value is in effect today; a change of form is always a correction.
- **A change to the strength or the vial or device size clears the NDC from that date** (user request, 2026-11-13). A
  different product has a different NDC (and usually a different 9-digit product code), so the old one would be wrong.
  It stays blank until the user fills it in with the FDA lookup; the app never guesses one. Needle, syringe and route
  changes don't clear it. A correction keeps it, since the strength was always that. Filling in a blank NDC is always a
  silent correction, never a step.
- **Syringes are a type plus a size, not free text** (2026-11-13). Free text repeated the size and needle. Insulin
  syringes have the needle attached, so there's no draw needle, and only they show unit markings.
- **Needle hub colors follow ISO 6009** and say so, since some brands differ (user request, 2026-11-13).
- **Separate `Medication` vs `Supplement` under `RegimenItem` with `ItemSource` (`T-127`, 2026-11-18, shipped in `b59c07c` pre-v1.0).** Model a sealed `RegimenItem` interface (`Medication` vs `Supplement`) with an orthogonal `ItemSource` (`PRESCRIBED` vs `OTC`), `KeyIngredient` list, and supplement-friendly forms/units (`SUPPLEMENT_FORMS`), rather than one combined type, because vitamins, minerals, and supplements can be either prescribed (e.g., IM cyanocobalamin, high-dose ergocalciferol) or OTC, and standard drugs can be Rx or OTC. Shipped with separate Medications, Supplements, and Care (`Indications | Providers`) tabs, `RegimenBackupBundle.supplements`, and a separate `Supplements` section in `CareSummary` (mapping Rx to `MedicationRequest` and OTC/supplements to `MedicationStatement` in FHIR R4 `T-125`).
- **Auto-detect Rx vs OTC in OpenFDA and use NIH DSLD for supplements (`T-128`, 2026-11-18).** Use OpenFDA product classification to suggest Prescribed vs OTC on NDC lookup when clear, and use NIH Dietary Supplement Label Database (DSLD `v9`) alongside Supplement Facts label extraction for vitamins, minerals, and supplements that lack NDCs.

### Organization

- **"Indication," not "condition,"** because the reason for a medication isn't always a condition. Kinds are Acute, Chronic
  and Preventive, listed Acute first (2026-11-09).
- **"Provider" everywhere,** but the field on a medication stays labelled Prescriber.
- **No folders.** Medications are grouped by chips (schedule, indication, form), sorted automatically from the schedule.
  Finished medications collapse under every grouping.
- **Short-term comes before Ongoing** in the schedule grouping, matching Acute first.
- **Regular providers are a manual switch,** because nothing recorded tells a regular provider from an occasional one.
- **Keep `Organization` and `Specialty` attributes on `Provider` (`T-126`, 2026-11-15).** A patient typically sees only one or a few providers per clinic, so adding separate organization or specialty tables would add sync and picker complexity for little gain. Store optional `npi`, `taxonomyCode` (NUCC), `credential`, and `practiceNpi` on `Provider` alongside `specialty`, `practice`, `phone`, and `email`; keep specific match fields when NPPES/input confirms them, and synthesize/deduplicate FHIR `Organization` resources by `practiceNpi` or `practice` name on export.

### Project

- **Plans are in git, except `archive/`** (D-1, 2026-11-10). `AGENTS.md` points to the backlog, decisions and designs.
- **Debug/dev builds use the application id `com.exaclast.regimen.dev`** and are labelled "Regimen Dev" (D-6, 2026-11-10; renamed from `.debug` / `"Regimen Debug"` on 2026-11-30),
  so they install beside a release. Each has its own data.

### Permissions and Play Policy

- **Remove `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, keep `USE_FULL_SCREEN_INTENT` and `SCHEDULE_EXACT_ALARM` (`T-056`, 2026-11-15).** Regimen schedules dose alarms via `AlarmManager.setAlarmClock` and `setExactAndAllowWhileIdle` and schedules automatic local backups via `WorkManager`, which do not need a battery optimization exemption (which Google Play restricts to narrow exempt categories). `USE_FULL_SCREEN_INTENT` (for `DoseAlarmActivity`) and `SCHEDULE_EXACT_ALARM` are retained with Play Console justifications and graceful fallbacks (`docs/play-store-compliance.md`).

### UI and tooling

- **Material 3 is pinned to `1.5.0`** (upgraded from `1.5.0-rc01` on 2026-11-30) above the Compose BOM for Expressive APIs, which requires `compileSdk` 37. `targetSdk` is now 37.
- **`minSdk` is 35.**
- **Commit directly to `main`** until there's a stable build. Commit and push only when asked.
