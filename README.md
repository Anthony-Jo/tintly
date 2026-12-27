# Tintly

**실시간 카메라 필터 앱 · Android · iOS (Kotlin Multiplatform)**
*Real-time camera filter app for Android and iOS, built with Kotlin Multiplatform*

> 2026-02 레트리카(Retrica) 채용 과제(3일)로 만든 Android 필터 카메라에서 출발한 개인 프로젝트입니다. 출발 시점 코드는 태그 [`v0-assignment`](../../tree/v0-assignment), 제출 문서는 [docs/origin](docs/origin/assignment-writeup.md)에 보존했습니다.


<table>
  <tr>
    <td align="center"><img src="docs/images/buttons-none.jpg" width="240" alt="Tintly None filter"><br>원본 · <i>None</i></td>
    <td align="center"><img src="docs/images/buttons-grayscale.jpg" width="240" alt="Tintly Grayscale filter"><br>흑백 · <i>Grayscale</i></td>
    <td align="center"><img src="docs/images/buttons-sepia.jpg" width="240" alt="Tintly Sepia filter"><br>세피아 · <i>Sepia</i></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/buttons-invert.jpg" width="240" alt="Tintly Invert filter"><br>반전 · <i>Invert</i></td>
    <td align="center"><img src="docs/images/buttons-vignette.jpg" width="240" alt="Tintly Vignette filter"><br>비네트 · <i>Vignette</i></td>
    <td align="center"><img src="docs/images/buttons-posterize.jpg" width="240" alt="Tintly Posterize filter"><br>포스터 · <i>Posterize</i></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/stage2-saved.jpg" width="240" alt="Photo saved banner"><br>촬영 → Pictures/Tintly 저장<br><i>Shutter saves to Pictures/Tintly</i></td>
    <td align="center"><img src="docs/images/stage2-capture-sepia.jpg" width="240" alt="Saved photo with the Sepia filter"><br>저장된 사진 (세피아)<br><i>The saved photo (Sepia)</i></td>
    <td align="center">실시간 30fps · 필터 버튼은 같은 사진에 각 필터를 적용한 모습<br><i>Live 30 fps; each filter button shows one photo through that filter</i><br>Galaxy Z Flip5 · <a href="docs/verification/04-filter-buttons-icon.md">측정표 · benchmarks</a></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/ios-vignette.jpg" width="240" alt="Tintly on iOS with the Vignette filter"><br>iOS · 비네트<br><i>iOS, Vignette</i></td>
    <td align="center"><img src="docs/images/ios-saved.jpg" width="240" alt="Tintly on iOS after saving a photo"><br>iOS · 사진 앱에 저장<br><i>iOS, saved to Photos</i></td>
    <td align="center">같은 Compose 화면과 필터를 iOS에서 Metal로 실행<br><i>The same Compose screen and filters, drawn with Metal on iOS</i><br>시뮬레이터, 샘플 사진 · <i>Simulator with the sample photo</i></td>
  </tr>
</table>

<sub>Android 스크린샷: Galaxy Z Flip5 실기기, 같은 장면에 필터만 바꿔 촬영. 아래 원형 필터 버튼은 앱에 넣은 사진 한 장을 앱 시작 때 각 필터 셰이더로 한 번 그린 것(사진 출처는 아래 Credits). 상단 배경은 흐리게 처리. · <i>Android device screenshots of one scene with each filter. The round filter buttons show one bundled photo drawn once through each filter's shader at start-up (photo credit below); the background strip at the top is blurred.</i></sub>

[한국어](#한국어) · [English](#english)

---

## 한국어

### 무엇을 하나
CameraX로 받은 카메라 프레임을 OpenGL ES 셰이더로 실시간 처리해 필터를 적용합니다. 필터 6종(원본·흑백·세피아·반전·비네트·포스터), 전·후면 전환, 실시간 FPS·프레임 시간 표시, 필터가 적용된 사진 촬영·저장(Pictures/Tintly), 마지막 설정 복원을 지원합니다. UI는 Jetpack Compose이고, 화면·상태·설정은 Kotlin Multiplatform `:shared` 모듈에, 필터 정의는 플랫폼 코드가 없는 `:filter-core` 모듈에 있습니다. iOS 앱(`iosApp`)은 같은 화면과 필터를 쓰고, 찍은 사진을 사진 앱에 저장합니다.

### 로드맵
| 단계 | 내용 | 상태 |
| --- | --- | --- |
| 0 | 채용 과제 제출본 (Kotlin, XML, MVVM, Hilt, CameraX, OpenGL ES) | ✅ `v0-assignment` |
| 1 | 이름·패키지 정리, 빌드 도구 최신화 | ✅ |
| 2 | Jetpack Compose 전환, 필터 엔진 모듈 분리, 사진 촬영·저장, 테스트·성능 측정 | ✅ [검증문서](docs/verification/02-compose-engine.md) |
| 3 | Kotlin Multiplatform 공유 모듈 + Compose Multiplatform iOS 앱 (AVFoundation + Metal 필터) | ✅ [검증문서](docs/verification/05-kmp-ios.md) |
| 4 | (선택) Ktor 필터 프리셋 공유 서버 | ⏳ |

### 구조 (현재)
**화면·상태·필터는 한 번만 만들고, 카메라·GPU·저장만 플랫폼마다 따로 만들었습니다.**

```mermaid
flowchart TB
    subgraph common["두 앱이 함께 쓰는 코드"]
        direction LR
        ui["<b>화면</b><br/>Compose"] -->|"버튼"| vm["<b>상태</b><br/>ViewModel"]
        vm -->|"새 상태"| ui
        filters["<b>필터 6종</b><br/>계산식 하나로"]
        vm ~~~ filters
    end
    common -->|"필터 선택, 셔터"| android["<b>Android</b><br/>CameraX<br/>OpenGL ES<br/>MediaStore"]
    common -->|"필터 선택, 셔터"| ios["<b>iOS</b><br/>AVFoundation<br/>Metal<br/>사진 앱"]
    classDef shared fill:#16697A,stroke:#0E4C59,color:#ffffff
    classDef platform fill:#FFE3B3,stroke:#C98A1B,color:#3A2A00
    class ui,vm,filters shared
    class android,ios platform
```

| 모듈 | 내용 |
| --- | --- |
| `:filter-core` | 필터 정의와 셰이더 생성 (순수 Kotlin) |
| `:shared` | 화면, 상태, 설정 저장, Android 카메라·렌더러, 플랫폼별 사진 저장 |
| `:app` | Android 앱 시작점 |
| `iosApp` | iOS 앱 시작점, Swift 카메라와 Metal 렌더러 |

MVVM + 단방향 데이터 흐름(UDF) 구조입니다. 화면·ViewModel·설정 저장(Repository)은 두 앱이 함께 쓰고, 카메라·GPU·사진 저장은 인터페이스 뒤에서 플랫폼별로 구현해 Koin으로 연결합니다(Ports & Adapters). 필터는 `FilterSpec` 하나에서 GLSL과 Metal 셰이더를 만듭니다.
**자세한 내용: [아키텍처 문서](docs/architecture.md)** (클래스와 프레임 흐름, 패턴을 고른 이유, 스레드, 한계와 개선 계획)

과제 당시의 기술 선택 이유(CameraX vs Camera2, GPU 셰이더 vs CPU 버퍼)와 성능 최적화 내용은 [출발점 문서](docs/origin/assignment-writeup.md)에 있습니다.

### 개발 방식: 작업지시서 → 검증 → 구현
AI 코딩 에이전트와 함께 개발합니다. 단계마다 먼저 **작업지시서**(목적, 할 일, 하지 않을 것, 완료 조건)와 **검증문서**(무엇을 어떻게 확인할지)를 쓰고, 구현 후 검증문서를 채웁니다. 판단과 검증은 직접 합니다.
- 작업지시서: [docs/work-orders](docs/work-orders)
- 검증문서: [docs/verification](docs/verification)

### 빌드
Android Studio 최신 안정 버전에서 열고 `app`을 실행합니다. 최소 Android 7.0 (API 24). 테스트: `./gradlew :filter-core:allTests :shared:allTests` (필터 모듈, ViewModel, DataStore, Robolectric Compose UI 테스트. iOS 시뮬레이터 테스트는 Mac과 Xcode 필요).

iOS: Xcode에서 `iosApp/iosApp.xcodeproj`를 열고 `Tintly`를 실행합니다. 최소 iOS 16. iPhone에 설치하려면 `iosApp/Configuration/Local.xcconfig.example`을 `Local.xcconfig`로 복사해 팀 ID를 넣습니다.

---

## English

### What it does
Applies filters in real time by running CameraX preview frames through OpenGL ES fragment shaders. Six filters (none, grayscale, sepia, invert, vignette, posterize), front/back camera switching, a live FPS and frame-time overlay, filtered photo capture to Pictures/Tintly, and restoring the last-used settings. The UI is Jetpack Compose; screens, state and settings live in `:shared`, a Kotlin Multiplatform module, and filter definitions in `:filter-core`, which has no platform code. The iOS app (`iosApp`) uses the same screens and filters and saves photos to the Photos app.

### Origin
Started as a 3-day hiring assignment in February 2026. The original state is preserved at tag `v0-assignment` and in [docs/origin](docs/origin/assignment-writeup.md) (Korean).

### Roadmap
1. Rename and toolchain cleanup ✅
2. Jetpack Compose UI, filter engine as a module, photo capture, tests and frame-time benchmarks ✅ ([verification](docs/verification/02-compose-engine.md): 29.8–29.9 fps for every filter on a Galaxy Z Flip5)
3. Kotlin Multiplatform shared module + Compose Multiplatform iOS app (AVFoundation + Metal filters) ✅ ([verification](docs/verification/05-kmp-ios.md): 30 fps for every filter on an iPhone 14 Pro)
4. (Optional) Ktor server for sharing filter presets

### Architecture
**Screens, state and filters are written once; only the camera, GPU and photo saving are written per platform.** The pattern is MVVM with unidirectional data flow, on Kotlin Multiplatform.

```mermaid
flowchart TB
    subgraph common["Shared by both apps"]
        direction LR
        ui["<b>Screen</b><br/>Compose"] -->|"taps"| vm["<b>State</b><br/>ViewModel"]
        vm -->|"new state"| ui
        filters["<b>6 filters</b><br/>defined once"]
        vm ~~~ filters
    end
    common -->|"filter, shutter"| android["<b>Android</b><br/>CameraX<br/>OpenGL ES<br/>MediaStore"]
    common -->|"filter, shutter"| ios["<b>iOS</b><br/>AVFoundation<br/>Metal<br/>Photos"]
    classDef shared fill:#16697A,stroke:#0E4C59,color:#ffffff
    classDef platform fill:#FFE3B3,stroke:#C98A1B,color:#3A2A00
    class ui,vm,filters shared
    class android,ios platform
```

| Module | Contents |
| --- | --- |
| `:filter-core` | Pure Kotlin: filter definitions, GLSL and Metal shader generation, frame statistics |
| `:shared` | Compose Multiplatform screens, `CameraViewModel` (one `StateFlow<CameraUiState>`), settings repository (DataStore), Koin modules; Android's CameraX + OpenGL ES renderer and each platform's photo saving |
| `:app` | Android entry point |
| `iosApp` | iOS entry point, plus the AVFoundation camera and Metal renderer in Swift |

Camera, GPU and photo-library code sits behind small interfaces that each platform implements (ports and adapters), so the screen and the ViewModel are tested without a camera. Each filter is defined once as a `FilterSpec`, and both the GLSL and the Metal shader are generated from it.

More detail: [docs/architecture.md](docs/architecture.md) (Korean, with diagrams).

### How it is built
Developed with AI coding agents under a *work order → verification* loop: every stage starts with a written work order and a verification checklist in [docs/](docs), and ends with the checklist filled in.

---

## 출처 · Credits
- 앱 아이콘: [Camera icon by fjstudio – Flaticon](https://www.flaticon.com/free-icon/camera_10756618) (Flaticon 라이선스, 출처 표기 필수)
  *App icon: [Camera icon by fjstudio – Flaticon](https://www.flaticon.com/free-icon/camera_10756618) (Flaticon license, attribution required)*
- 필터 버튼 사진: [Group of Friends Enjoying Autumn Outdoors](https://www.pexels.com/photo/group-of-friends-enjoying-autumn-outdoors-36763393/) by Vitaly Gariev, Pexels (Pexels 라이선스). 256px 정사각형으로 잘라 앱에 넣고, 각 필터를 적용해 버튼 이미지로 씀
  *Filter button photo: [Group of Friends Enjoying Autumn Outdoors](https://www.pexels.com/photo/group-of-friends-enjoying-autumn-outdoors-36763393/) by Vitaly Gariev on Pexels (Pexels License), cropped to a 256 px square and shown through each filter on the buttons*

---
Anthony Jo · [anthony-jo.github.io](https://anthony-jo.github.io)
