# GPS Camera with Stamp

Native Android camera app with GPS-stamped photos and videos, built to the
botanical-green design board in `gps-camera-design-board/`.

## Stack

- **Kotlin**, single-activity **MVVM**
- **Navigation Component** + Fragments, all screens in XML layouts (no Compose)
- **CameraX** (`camera-core/camera2/lifecycle/view/video`) for preview, photo and video capture
- **FusedLocationProviderClient** for GPS fixes
- **Preferences DataStore** for the persisted parking spot
- **MediaStore** for gallery browsing and scoped saving
- ViewBinding throughout

## Architecture

```
GpsCameraApp                 service locator: locationRepository, parkingRepository
├── location/LocationRepository   StateFlow<GeoPoint> GPS stream (start/stop/refresh)
├── data/ParkingRepository        DataStore-backed parking spot
├── data/Models.kt                GeoPoint, ParkingSpot, StampConfig/Data, TrackingState
├── util/                         Formatters (haversine, shoelace, labels), GeoUtils
│                                 (reverse geocode), MediaUtils (scoped save + EXIF GPS),
│                                 BitmapUtils (sampled decode), Permissions, Intents
├── map/MapRenderer               procedural street/satellite cartography
├── map/StreetMapView             custom view: markers, accuracy ring, route, polygon, taps
├── stamp/StampRenderer           canvas stamp renderer (Classic/Sidebar/Minimal)
├── stamp/StampOverlayView        live overlay for camera preview + editor
└── ui/                           one Fragment + ViewModel per screen
    ├── camera      CameraX binding, photo stamp burn-in, video via MediaStore output
    ├── moretools   hero parking card + 2×2 tool grid
    ├── parking     saved spot map + panel + navigate/update
    ├── mylocation  accuracy ring + coordinate rows with copy
    ├── tracking    start/stop session, duration/distance/avg-speed, drawn route
    ├── measure     tap-to-add points, area (shoelace) / distance modes
    ├── gallery     MediaStore grid (READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE)
    └── editor      import photo → stamp template + toggles → Save Copy / Share
```

The same `StampRenderer` draws the camera overlay, the editor preview and the
final full-resolution bitmap, so the burned-in stamp always matches the preview.

## Permissions

| Purpose | Permission |
|---|---|
| Capture | `CAMERA` |
| Video audio | `RECORD_AUDIO` |
| Live GPS stamp, tools | `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` |
| Gallery (API 33+) | `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` |
| Gallery (≤32) | `READ_EXTERNAL_STORAGE` |
| Saving (≤28) | `WRITE_EXTERNAL_STORAGE` (maxSdk 28; scoped MediaStore on 29+) |

All requests use `ActivityResultContracts`; the version-appropriate media set
comes from `Permissions.mediaPermissions()`.

## Capture flow

1. CameraX `ImageCapture` writes a temp JPEG in `cacheDir/captures`.
2. The file is decoded EXIF-rotated and downsampled (≤4096 px).
3. `StampRenderer.stampBitmap` burns the configured stamp.
4. `MediaUtils.saveBitmap` publishes to `Pictures/GPSCamera` with EXIF GPS tags.
5. The temp file is deleted — the original is never modified.

Video records straight to MediaStore (`Movies/GPSCamera`, `IS_PENDING` until
finalized). The stamp overlay is visible while recording; the clip itself is
stored unmodified, because burning frames would require a MediaCodec/GL
pipeline (see limitations).

## Editor flow

`GalleryFragment` → tap image → `PhotoEditorFragment(imageUri)`:
live stamp preview over the photo, three templates (Classic / Sidebar /
Minimal), Location / Date & Time / Map toggles, **Save Copy** writes a new
`*_STAMPED_*.jpg` to the gallery (original untouched) and enables **Share**
through the FileProvider.

## Known limitations

- Video: the GPS position is recorded by the surrounding capture session but
  the video stream is not frame-burned with the stamp overlay (needs a
  MediaCodec GL pipeline; photos are fully burned).
- `MapRenderer` is procedural decoration, not a real map SDK; coordinates,
  areas and distances shown in tools are computed from real GPS math
  (haversine + shoelace) but the background tiles are generated.
- No Room database yet — tracking sessions are in-memory per screen visit.

## Build

Open in Android Studio (SDK 37, AGP 9.4.1, built-in Kotlin) and run, or:

```
./gradlew assembleDebug
```

No JDK/Android SDK is available in this workspace, so the project has not been
compile-verified here; resource references, nav destinations, binding classes
and brace balance were cross-checked with static analysis instead.
