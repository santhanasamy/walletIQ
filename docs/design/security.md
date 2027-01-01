# Security, privacy and legal pages

Part of the [Wallet@Ease design](README.md). Related: [sync.md](sync.md#security-rules-summary) (Firestore rules), [auth.md](auth.md) (binding, wipe, Terms gate), [../deployment.md](../deployment.md) (rules deploy, Play data safety).

## HLD

### Purpose

State what protects the user's data, where it goes, and how the app shows its Privacy Policy and Terms & Conditions.

| # | Topic | Status |
|---|---|---|
| S1 | **Ledger isolation** | Strong. Every read checks membership on the ledger document. PERSONAL can't be shared, squatted (id must equal uid) or invited to. Each trip has its own member list. Tested in `firestore-tests/rules.test.js` ("Trip Isolation", "Ledger Discovery Query"). |
| S2 | **Member row integrity** | Weak. A member may edit **any** field of their own row, including `role` and `status`. Any non-viewer member may **create** member rows. Harmless for access (rules read `roles` from the ledger doc), but the UI could show a false role or a fake participant. Fix: restrict self-edits with `onlyKeys(['displayName'])`; allow member creation only to the owner or the invite claim. |
| S3 | **Row payload validation** | None. Sub-collection rules don't check shape, types or `ledgerId`. Any editor can overwrite or tombstone any row. Accepted for v1 (members are trusted). |
| S4 | **Invite hijack** | Mitigated: deterministic invite id, owner-only create, accept needs a verified matching email, PENDING status and the matching ledger; joining adds only yourself with the invite's role. |
| S5 | **Timestamps** | `serverUpdatedAt == request.time` and `updatedBy == auth.uid` on every write. `updatedAt` (client) is not checked, which is what LWW uses (L3). |
| S6 | **Data on the server** | Readable by the service. No end-to-end encryption. Opt-in with an explainer. |
| S7 | **Local data at rest** | Room and SharedPreferences are not encrypted. App lock gates the UI only. The PIN is stored as a PBKDF2 hash with a salt; uid and email are stored as salted SHA-256 hashes. |
| S8 | **Account mismatch** | `syncNow` refuses when the signed-in uid isn't the bound one or a wipe is pending. |
| S9 | **Secrets** | `google-services*.json` must not be printed or copied. No release signing key in the repo. |
| S10 | **Legal documents** | Bundled HTML shown in a locked-down WebView (no JavaScript, no file or content access); links leave the app only for http, https, mailto and tel. |

### Flow: opening a legal document

```mermaid
%%{init: {"htmlLabels": false, "flowchart": {"htmlLabels": false}}}%%
flowchart LR
    subgraph ENTRY["ENTRY"]
        direction TB
        E1["`**Settings, Legal**
        page 6 or 7`"]
        E2["`**Terms gate**
        links on the acceptance screen`"]
        E1 ~~~ E2
    end
    subgraph CONF["CONFIG"]
        direction TB
        C1["`**LegalDocuments**
        PRIVACY_URL, TERMS_URL`"]
        C2["`**VERSION**
        bump to re-prompt`"]
        C1 --> C2
    end
    subgraph VIEW["LEGALDOCUMENTSCREEN"]
        direction TB
        V1["`**WebView**
        JavaScript off, no file access`"]
        V2["`**Loading and error**
        Retry for remote pages`"]
        V1 --> V2
    end
    subgraph LINKS["LINK POLICY"]
        direction TB
        L1["`**Same document set**
        stay in the WebView`"]
        L2["`**Other http, https, mailto, tel**
        open in another app`"]
        L3["`**Anything else**
        dropped`"]
        L1 --> L2
        L2 --> L3
    end
    ENTRY --> CONF
    CONF --> VIEW
    VIEW --> LINKS
    classDef inp fill:#e3f2fd,stroke:#1565c0,color:#0d47a1
    classDef calc fill:#f5f5f5,stroke:#616161,color:#212121
    classDef sec fill:#fce4ec,stroke:#ad1457,color:#880e4f
    classDef out fill:#fff3e0,stroke:#e65100,color:#bf360c
    class E1,E2 inp
    class C1,C2 calc
    class V1,V2 sec
    class L1,L2,L3 out
    style ENTRY stroke:#1565c0
    style CONF stroke:#616161
    style VIEW stroke:#ad1457
    style LINKS stroke:#e65100
```

### Screens

- **Settings, Legal** group (after Security, before Sign out): "Privacy Policy" (page 6) and "Terms & Conditions" (page 7).
- **Legal document page:** top bar with title and back, the WebView below (never inside `ScreenContent`; the WebView scrolls itself).
- **Terms acceptance** after sign-in ([auth.md](auth.md#terms-acceptance-gate)).

<img src="../images/settings.png" alt="Settings" width="30%">

*Settings main page with the profile card (email redacted), Appearance and Theme*

<img src="../images/terms_acceptance.png" alt="Terms acceptance" width="30%">

*Terms acceptance gate shown after first sign-in*

## LLD

### Legal pages

| Piece | File | Notes |
|---|---|---|
| Documents | `app/src/main/assets/legal/privacy_policy.html`, `legal/terms_and_conditions.html` | Self-contained HTML with inline CSS, `color-scheme: light dark` and a `prefers-color-scheme: dark` block. The publisher, contact email, governing law and effective date were filled in on 2026-12-31 (they were `{{…}}` placeholders); `LegalDocumentsTest` fails if any `{{` or `class="placeholder"` remains. Marked as a draft only in an HTML comment. |
| Config | `core/legal/LegalDocuments.kt` | `VERSION = 1`, `PRIVACY_URL = "file:///android_asset/legal/privacy_policy.html"`, `TERMS_URL = "file:///android_asset/legal/terms_and_conditions.html"` |
| Link policy | `core/legal/LegalDocuments.kt` | `opensExternally(documentUrl, target)`, `externalSchemeAllowed(target)` |
| Screen | `feature/legal/LegalDocumentScreen.kt` | `LegalDocumentScreen(title, url, onBack)`; Back goes back inside the WebView first when a followed link added history |
| Settings rows | `feature/settings/sections/LegalSection.kt`, `feature/settings/SettingsScreen.kt` (`PAGE_PRIVACY = 6`, `PAGE_TERMS = 7`) | |
| Acceptance | `core/legal/TermsAcceptanceStore.kt`, `feature/legal/TermsViewModel.kt`, `TermsAcceptanceScreen.kt` | see [auth.md](auth.md#terms-acceptance-gate) |

**Switching to remote URLs:** change `PRIVACY_URL` and `TERMS_URL` to https addresses (INTERNET is already granted) and bump `VERSION` whenever the text changes, so every account accepts the new version once. The same screen handles both; for a remote page it shows a loading state and, on a main-frame error, `legal_load_error` with Retry. The Play Console privacy policy field needs the public https URL ([../deployment.md](../deployment.md#play-console-checklist)).

**WebView hardening** (`legalWebView`):

- `settings.javaScriptEnabled = false`, `allowFileAccess = false`, `allowContentAccess = false`. Bundled `file:///android_asset/` pages still load (asset loading doesn't need file access).
- `shouldOverrideUrlLoading`: if the current document URL is unknown, block. If `opensExternally(document, target)` is false, let the WebView load it. Otherwise open it with `ACTION_VIEW` + `CATEGORY_BROWSABLE` only when `externalSchemeAllowed(target)` (http, https, mailto, tel); `intent:`, `file:`, `javascript:` and others are dropped. A missing handler (`ActivityNotFoundException`) is caught and the user stays on the document.
- `opensExternally`: for an asset document, any non-asset link leaves the app and other bundled documents stay in the WebView (Privacy → Terms). For a remote document, only same-host http or https links stay; everything else, including unparsable URLs, leaves.
- `onReceivedError` reports failures only for the main frame.
- Dark mode: the WebView's theme follows the app's mode so `prefers-color-scheme` matches (Android 13+).

### Data-safety summary

What the Privacy Policy states, matched to the code. Use it for the Play Console data safety form (`docs/store/listing.md`, written by the store task, carries the form answers).

| Data | Where it goes | When | Code |
|---|---|---|---|
| Transactions, categories, budgets, recurring, ledgers, trips | Room on the device | always | `LedgerStore` |
| Same ledger data, plus members and settlements | Cloud Firestore | only with sync on or a shared ledger or trip (accepting an invite turns sync on) | `FirestoreSyncAdapter`, `FirestoreCollaborationService` |
| Member and invite email and display name | Cloud Firestore | shared ledgers and trips | `invites`, `members` |
| Email, display name, uid | Firebase Authentication | sign-in | `FirebaseGoogleAuthenticator` |
| Salted uid and email hashes, masked email hint, PIN hash | `app_lock` on the device | after sign-in | `AccountBindingStore`, `PinStore` |
| Preferences, passcode, place reminders | device only, never uploaded | always | `SettingsRepository`, `PlaceReminders` |
| Location | device only (geofences) | only when a place reminder is set and permission granted | `feature/reminders/` |
| Crash reports (device model, Android version, app version, stack trace, installation id) | Firebase Crashlytics | on crashes and reported errors; no finance data | `FirebaseErrorReporter` |
| Backups and CSV exports | files the user chooses; not uploaded | on request | `BackupService`, `LedgerDocuments` |

- No ads, no advertising or analytics SDKs, no selling of data. Not directed at children under 13.
- **Retention:** uninstall removes local data; Switch account erases the previous account's data first (display settings kept); deletes sync as tombstones; deleting a shared ledger or trip removes its `ledgers/{L}` document (sub-collections may remain, L10); turning sync off stops syncing this device, but membership actions still reach Firestore; account and cloud data deletion is by request to the contact email in the privacy policy.

### Invariants

- Never enable JavaScript or file access in the legal WebView; never hand a non-allow-listed scheme to another app.
- Bump `LegalDocuments.VERSION` with every text change.
- Keep the Privacy Policy in step with what the code collects; update this table and the policy together.
- `google-services*.json` files are never printed, copied or edited.

### Tests

- Unit: `LegalDocumentsTest` (`opensExternally`, `externalSchemeAllowed`, `needsTermsAcceptance`), `TermsAcceptanceStoreTest`, `TermsViewModelTest`, `AccountBindingStoreTest` (Terms key cleared by `unbind`).
- Instrumented: `LegalDocumentScreenTest`, `TermsAcceptanceScreenTest`.
- Rules: `firestore-tests/rules.test.js` ([testing.md](testing.md)).

### Known limitations

- S2, S3 and S7 above.
- The legal text is a draft, not reviewed legal advice; have it reviewed before publishing.
- The rules are deployed by hand; the deployed copy can lag `firestore.rules`.
