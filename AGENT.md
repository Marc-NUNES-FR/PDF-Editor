# AGENT.md — Context for AI coding sessions

> **Project**: Documents Editor — native Android PDF annotation app (Xodo-style clone)
> **Repo**: `Marc-NUNES-FR/PDF-Editor` | **PR**: #1 | **Branch**: `vibe/pdf-editor-app-9ddd59`
> **Package**: `org.marc.documents.editor` | **App name**: Documents Editor
> **Version**: versionCode=1, versionName="1.0" (user wants it to stay at 1)
> **Language**: 100% Kotlin, Jetpack Compose UI
> **UI strings**: French, in `res/values/strings.xml` (note: many Compose strings are hardcoded inline — user hasn't objected)

---

## Git workflow (MANDATORY)

- **Single PR #1** — all work goes onto this PR. Never open new PRs.
- Branch: `vibe/pdf-editor-app-9ddd59`
- **MANDATORY**: build locally with `./gradlew assembleDebug` BEFORE every push. Never push unvalidated code.
- User is French-speaking. Respond in French.
- After push, the GitHub Actions workflow builds a signed release APK (secrets configured by user).

---

## GitHub Actions workflows

Located in `.github/workflows/`. Adapted from the Calculator repo with PDF-Editor specifics:

| Workflow | Trigger | Description |
|----------|---------|-------------|
| `build-apk.yml` | PR to main, manual | Builds debug + release APK, uploads artifacts |
| `release-apk.yml` | Push tag `v*`, manual | Creates GitHub Release with APK + zip + tar.gz |
| `backup-apk.yml` | Nightly 2:30 UTC, manual | Stores debug APK on `backup` branch (keeps last 2) |
| `cleanup-merged-pr-branches.yml` | Manual | Deletes branches of merged PRs |
| `cleanup-workflow-runs.yml` | Manual | Deletes old workflow runs |
| `crowdin-sync.yml` | Manual | Syncs translations with Crowdin (needs crowdin.yml + token) |
| `crowdin-unapprove.yml` | Manual | Removes all Crowdin approvals |
| `greetings.yml` | Every 3h, manual | Welcome messages on new issues/PRs |
| `night-maintenance.yml` | Nightly 2:00 UTC, manual | Triggers nightly workflows |

Secrets used: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (signing),
`CROWDIN_PERSONAL_TOKEN` (Crowdin workflows only).

---

## Local build environment

The sandbox may be wiped between sessions. Check `/tmp` first and reinstall if missing.

### JDK 17
```
/tmp/jdk17  (Temurin 17.0.21.1)
```

### Android SDK
```
/tmp/android-sdk
  platforms/android-34
  build-tools/34.0.0
  platform-tools
```
Installed manually via curl from dl.google.com (sdkmanager fails — Java can't use sandbox HTTPS proxy).
`local.properties` contains `sdk.dir=/tmp/android-sdk` (gitignored, do not commit).

### Proxy (Java cannot use sandbox HTTPS proxy directly)
Python local proxy on `127.0.0.1:3130` forwarding through the upstream authenticated HTTPS proxy.
Truststore: `/tmp/java-security/cacerts.jks` (password `changeit`).
If proxy is dead: `nohup python3 /tmp/local-proxy-3130.py &`

### Build command (verified working)
```bash
cd /workspace/github__Marc-NUNES-FR__PDF-Editor
export JAVA_HOME=/tmp/jdk17
export JAVA_TOOL_OPTIONS="-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=3130 -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=3130 -Djavax.net.ssl.trustStore=/tmp/java-security/cacerts.jks -Djavax.net.ssl.trustStorePassword=changeit"
./gradlew assembleDebug --console=plain --no-daemon
```

---

## Tech stack decisions (DO NOT change these)

- **Kotlin 1.9.24** + `composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }` + Compose BOM 2024.06.00
  - Kotlin 2.0.20 + compose compiler plugin caused type-inference errors. DO NOT upgrade.
- **AGP 8.5.2**, compileSdk 34, minSdk 26, targetSdk 34
- **PDF rendering**: `android.graphics.pdf.PdfRenderer` (native Android)
- **PDF text extraction**: PDFBox-Android 2.0.27.0 (`com.tom_roush.pdfbox.*` package — NOT `org.apache.pdfbox`)
- **Office extraction**: custom XML parser (ZIP + XmlPullParser) — NO Apache POI (too heavy for Android)
- **Image loading**: Coil 2.6.0
- **Persistence**: DataStore Preferences 1.1.1
- **ML Kit Document Scanner**: 16.0.0-beta1

---

## Known pitfalls (errors encountered & fixed)

1. `android:drawable/ic_menu_forward` / `ic_menu_highlight` — private/nonexistent. Use custom vector drawables.
2. `PdfRenderer.getPageIndex()` — doesn't exist. Use internal `currentPageIndex`.
3. `Float.toPx()` — doesn't exist. Only `Dp.toPx()` / `TextUnit.toPx()`. Use `with(density) { someFloatDp.dp.toPx() }`.
4. `keyAlias = keyAlias` in signingConfigs DSL — self-references receiver. Use `envKeyAlias` etc. as local var names.
5. PDFBox imports `org.apache.pdfbox.*` — WRONG. Correct: `com.tom_roush.pdfbox.*`. Use `TextPosition.getUnicode()` not `getText()`.
6. Java direct HTTPS through sandbox proxy fails. Must use local Python HTTP proxy.
7. `pkill -f <pattern>` kills the invoking shell itself. Avoid.
8. `XmlPullParser.setInput()` needs `setInput(inputStream, "UTF-8")`, not just `setInput(stream)`.
9. `SecondaryScrollableTabRow` is experimental — needs `@OptIn(ExperimentalMaterial3Api::class)`.
10. Gradle daemon can crash — use `--no-daemon` flag.

---

## Current features (all committed & pushed to PR #1)

### File management
- File list with real names (DISPLAY_NAME), real sizes, per-kind icons
- Filters: All / Recent / Favorites / Folders; grid/list view; search
- Import picker accepts: PDF, images, text, Word, Excel, PowerPoint, archives
- **Persistence via DataStore** — documents survive app restart
- Persistable URI permissions taken on import

### PDF reader
- PdfRenderer rendering, page sized to exact PDF aspect ratio
- White/sepia page background (page Box only, not full screen)
- Drawing layer: pen / highlighter (α=0.4) / eraser tools, color palette, stroke width slider
- Undo / clear page; annotations stored per tab per page in ViewModel
- Text annotations: tap to select, drag to move, floating toolbar (edit/duplicate/rotate/delete)
- TextStyleEditDialog: content, size 8–72sp, color, font (Default/Serif/Monospace), bold, italic
- PDF text extraction with positions → tap on text line with Highlighter/Strike/Underline tool to mark
- Mode dropdown (10 ReaderModes), page-number pill with ◀ ▶ navigation
- "Modifier [mode]" dialog to customize toolbar per mode
- "Open with" association: Manifest VIEW intent-filters for application/pdf

### Multi-format support (new)
- **Images**: native display via Coil
- **.txt / .md**: direct text display
- **.docx / .xlsx**: text extraction via custom XML parser (OfficeTextExtractor.kt)
- GenericFileViewerScreen routes non-PDF files to appropriate viewer

### Version display
- Settings screen footer shows `Version {versionName} ({versionCode})`
- User asked to identify builds — versionCode stays at 1, so consider showing commit hash instead

---

## Pending / proposed next steps

1. **Build identifier**: show commit hash in version footer (user undecided between incrementing versionCode vs commit hash)
2. **Text annotation resizing handles** + full style panel (border/fill color, stroke, opacity, alignments, presets) per Xodo screenshots
3. **Complete per-mode toolbars** for Mesurer, Stylos, Remplir et signer, Préparer le formulaire, Convertir, Rédiger
4. **Strikeout refinement**: Xodo uses press-and-hold text selection, current impl uses tap
5. **.odt/.ods/.odp** (LibreOffice) — not yet supported (ODF format)
6. **PowerPoint** — picker accepts but no viewer yet

---

## Architecture overview

```
app/src/main/java/org/marc/documents/editor/
├── MainActivity.kt              # PendingOpenFile singleton for "Open with"
├── navigation/PdfReaderNavHost.kt  # NavHost: files/reader/thumbnails/search/toolbox/settings/generic_viewer
├── files/
│   ├── FileManagerUiState.kt    # FileManagerViewModel (AndroidViewModel + DataStore persistence)
│   ├── FileManagerScreen.kt     # File list UI + import picker
│   ├── FileUtils.kt             # resolveDisplayName, resolveSizeBytes, resolveFileKind, supportedMimeTypes
│   └── DocumentStore.kt         # DataStore persistence for document list
├── annotator/
│   ├── AnnotatorUiState.kt      # AnnotatorViewModel, ReaderMode, AnnotationTool, DocumentTab, etc.
│   ├── PdfReaderAnnotatorScreen.kt  # Main reader screen
│   ├── AnnotatablePdfPage.kt    # PDF page render + drawing canvas + text annotations
│   ├── PdfPageViewer.kt         # Simple PDF page viewer
│   ├── CustomizeToolbarDialog.kt
│   └── TextStyleEditDialog.kt
├── pdf/PdfTextExtractor.kt      # PDFBox text extraction with positions
├── office/OfficeTextExtractor.kt # .docx/.xlsx text extraction via XML parsing
├── ui/screens/
│   ├── GenericFileViewerScreen.kt  # Image/text/Office viewer
│   └── ReaderPanelsScreen.kt
├── thumbnails/, search/, toolbox/, settings/, fillandsign/, scanner/
└── ui/theme/PdfReaderTheme.kt
```

---

## User preferences & communication

- User is French, casual tone, uses emojis. Respond in French.
- User wants near-identical Xodo clone.
- User monitors GitHub Actions builds and reports failures.
- User explicitly demanded: **build locally before every push** (after 12/24 CI builds failed).
- User has debug APK and added GitHub secrets for signed release builds.
- User wants ONE single PR (#1), all changes added incrementally.
- User wants app name "Documents Editor", package `org.marc.documents.editor`, version stays at 1.
