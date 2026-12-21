# PdfScrollReader — App Context

## 1. App Overview
- **App Name**: PdfScrollReader
- **Package Name**: `com.sanjog.pdfscrollreader`
- **Minimum SDK**: 31 (Android 12)
- **Target SDK**: 35
- **Purpose**: A musician-focused PDF reader optimized for live performance, featuring auto-scroll, setlist management, and stylus-driven annotations.
- **Core Flows**: 
  1. **Launch**: Starts at `SplashActivity` then `MainActivity` showing `FilePickerFragment`.
  2. **Open PDF**: User selects a PDF from local storage or "Recently Opened" list.
  3. **Read**: View PDF with auto-scroll support (calibrated by duration).
  4. **Annotate**: On stylus-supported tablets, users can draw ink, shapes, and highlight.
  5. **Save**: Annotations are saved as sidecar JSON files and can be exported (flattened) back into the PDF.

## 2. Project Structure

### Kotlin Source Files (`app/src/main/java/com/sanjog/pdfscrollreader/`)

#### **UI (Activities & Fragments)**
- [MainActivity.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/MainActivity.kt): Main entry point handling navigation between fragments.
- [SplashActivity.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/SplashActivity.kt): Splash screen shown on launch.
- [PdfViewerFragment.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/PdfViewerFragment.kt): Main PDF viewing and annotation logic (~380 lines).
- [AppEditablePdfViewerFragment.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/AppEditablePdfViewerFragment.kt): Custom subclass of AndroidX `EditablePdfViewerFragment` exposing internal `PdfView`.
- [AnnotationSyncManager.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/AnnotationSyncManager.kt): Bridges the UI annotation models and data persistence models; handles injection into the native PDF editor.
- [FilePickerFragment.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/FilePickerFragment.kt): Home screen for opening/importing PDFs, searching and sorting the library, and managing favorites and setlist links.
- [SetlistFragment.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/SetlistFragment.kt): Management of song setlists.
- [SetlistDetailFragment.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/SetlistDetailFragment.kt): View and edit contents of a specific setlist.
- [PdfRenameDialog.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/PdfRenameDialog.kt): Validates app-local PDF display-name edits and preserves the `.pdf` extension.
- [SetlistSortController.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/SetlistSortController.kt): Sorts setlist entries by manual order, name, or duration for display without overwriting saved performance order.

#### **Custom Views & Logic**
- [InkCanvasView.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkCanvasView.kt): Custom overlay view for drawing ink and shapes (~315 lines).
- [InkCanvasModels.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkCanvasModels.kt): Definitive UI-layer definitions for `Stroke`, `ShapeAnnotation`, and coordinate delegates.
- [InkTouchHandler.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkTouchHandler.kt): Handles touch events for drawing and selection logic.
- [InkRenderer.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkRenderer.kt): Responsible for drawing strokes and shapes on the `InkCanvasView`.
- [InkSelectionHandler.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkSelectionHandler.kt): Manages selection, moving, and deleting of annotations.
- [InkSelectionTransform.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/view/InkSelectionTransform.kt): Applies move/resize transforms to selected annotations.

#### **Data Models**
- [AnnotationData.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/model/AnnotationData.kt): Persistence model for annotations (JSON sidecars).
- [Stroke.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/model/Stroke.kt): Data-layer representation of an ink stroke.
- [ShapeAnnotation.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/model/ShapeAnnotation.kt): Data-layer representation of a shape.

#### **Repositories & Utils**
- [AnnotationRepository.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/repository/AnnotationRepository.kt): CRUD operations for sidecar annotation files.
- [RecentlyOpenedRepository.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/repository/RecentlyOpenedRepository.kt): Manages the list of recently opened PDFs.
- [PdfDisplayNameRepository.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/repository/PdfDisplayNameRepository.kt): Persists app-local PDF display-name overrides keyed by URI for future imports and opens.
- [PdfLibraryRepository.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/repository/PdfLibraryRepository.kt): Persists imported/opened PDF references and favorites separately from bounded recent reading-position history.
- [PdfRenameRepository.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/repository/PdfRenameRepository.kt): Propagates a PDF display-name change to the library, recent history, and every setlist entry with the same URI.
- [PdfLibraryEntry.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/data/model/PdfLibraryEntry.kt): Library metadata for a PDF URI, display name, import/open timestamps, and favorite state.
- [PdfLibraryAdapter.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/adapter/PdfLibraryAdapter.kt): Displays searchable and sortable library entries on the home screen.
- [SaftUtil.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/util/SaftUtil.kt): SAF helpers, including validation/acquisition of persisted PDF read grants.
- [AutoScrollManager.kt](file:///d:/Users/itssa/AndroidStudioProjects/PdfScrollReader/app/src/main/java/com/sanjog/pdfscrollreader/ui/fragment/AutoScrollManager.kt): Encapsulates auto-scroll logic, timing, UI updates, and viewport refreshes after zoom or playback stops.

### Viewer helpers (`ui/fragment/`)
- `AppReaderPdfViewerFragment.kt`: Native viewer on S extensions 13-17. The editable AndroidX viewer requires extension 18; older devices below 13 get an update message.
- `pdfviewer/PdfPlaybackTiles.kt`: Requests native tile refreshes during idle programmatic scroll after pinch/drag. The guarded alpha17 internal method must be retested on AndroidX upgrades.
- `pdfviewer/PlaybackClock.kt`: Accounts for the count-in and fractional pixel movement using active playback time.
- `pdfviewer/PlaybackSettingsDialog.kt`: Per-PDF song length and optional opening hold.
- `pdfviewer/AnnotationToolSettings.kt`: Tool presets, swatches and live sliders grouped into undoable edits.

### XML Layouts (`app/src/main/res/layout/`)
- `fragment_pdf_viewer.xml`: Overlay layout containing `PdfView` (in container), `InkCanvasView`, and the annotation toolbar.
- `fragment_file_picker.xml`: Home screen layout.

## 3. Architecture & Refactoring
- **Model Separation**: The project strictly separates UI-layer models (in `ui.view`) from Data-layer models (in `data.model`). `AnnotationSyncManager` acts as the mapper between them.
- **Componentized Logic**: UI logic is broken down from the massive `PdfViewerFragment` into specialized handlers like `AutoScrollManager`, `AnnotationSyncManager`, and `InkTouchHandler`.
- **Coordinate Mapping**: 
  - `PageDelegate` translates between screen pixels and normalized PDF coordinates (0.0 to 1.0).
  - `PdfViewerFragment` copies the rectangles from AndroidX viewport callbacks. Negative screen positions are valid on a zoomed page.

## 4. Key Features
- **Stylus Annotations**: `InkCanvasView` handles stylus-only drawing (PEN, HIGHLIGHTER, RECT, ELLIPSE, FREEFORM).
- **Selection System**: Marquee, Lasso, and Tap-to-select support. Users can move, duplicate, or delete selected annotations.
- **Auto-Scroll**: Tap the time to adjust duration (default 04:15) and opening hold (default 3 seconds, 0-5). The hold counts toward the duration and is skipped on resume. Existing per-PDF custom durations are retained.
- **Undo/Redo**: Full history support for all annotation actions.
- **Export**: Ability to flatten and export annotations back into a standard PDF file.
- **PDF library**: Multi-file import, search, activity/name/date/favorites sorting, favorites, app-local PDF renaming, safe removal from the app library, and setlist linking. Renaming updates all lists that reference the same URI and does not change the source document's filename. Persistent SAF grants are required for saved entries; temporary-only opens are not saved to the library or resume history.
- **Load diagnostics**: AndroidX PDF load errors are logged and surfaced to the user without changing the PDF viewer version or navigation flow.

## 5. Build & Environment
- **Regression checks**: `PlaybackClockTest.kt` covers pacing. `PdfPlaybackTest.kt` uses a temporary PDF on an unlocked tablet to check contrast after pinch and page changes, timing, pause/resume, stylus edits, undo and sidecar reload.
- **Critical Command**: `.\gradlew.bat clean assembleDebug`
- **Device**: Samsung Galaxy Tab (Landscape orientation, S Pen focus).
- **Tooling**: Reflection is used to access internal AndroidX PDF APIs where public access is restricted.

### Signed releases (Windows)
- The production application ID stays `com.sanjog.pdfscrollreader`. Android Studio debug builds now install separately as `com.sanjog.pdfscrollreader.debug` and have their own data.
- Bump `versionName` and increase `versionCode` in `app/build.gradle.kts`. Run `.\gradlew.bat clean assembleDebug assembleRelease testDebugUnitTest`.
- Run `.\tools\Sign-Release.ps1` in Windows PowerShell. The script checks the pinned signing certificates and uses the saved Android v3 rotation history. Do not initialize a new lineage for routine builds.
- The v1.2.0 signer supports upgrades from the original v1.0.0 and tablet debug key. GitHub v1.1.0 used a separate signing key and cannot update in place. Do not uninstall that build to work around the signature mismatch.
- Back up `release.p12` and `release.lineage` from `%USERPROFILE%\.android\PdfScrollReader` securely outside Git. The local password file `release.dpapi` is tied to the Windows profile; it is not a portable backup.
- Before moving PCs, use the JDK keytool to import the private key into a separately password-protected backup keystore with the same alias `pdfscrollreader`. Save its password separately. Restore that backup as `release.p12` alongside the lineage and use `-PromptForPassword`.
- Publish only the verified `app/build/outputs/apk/release/PdfScrollReader-v<version>.apk` with its SHA-256. Check the upgrade in a disposable emulator, never by uninstalling a user's app.
