# Tintly 아키텍처

> 2026-12 기준(3단계 완료, `d3ff6a8`). 채용 과제 당시 구조는 [출발점 문서](origin/assignment-writeup.md)에 따로 있습니다.

Tintly는 **MVVM + 단방향 데이터 흐름(UDF)** 으로 만든 Kotlin Multiplatform 앱입니다. 화면·상태·설정·필터 계산식은 Android와 iOS가 함께 쓰고, 카메라·GPU·사진 저장·권한처럼 플랫폼 API가 필요한 부분만 인터페이스 뒤에서 따로 구현합니다.

1. [한눈에 보기](#1-한눈에-보기)
2. [디자인 패턴](#2-디자인-패턴)
3. [동작 흐름](#3-동작-흐름)
4. [Android와 iOS 비교](#4-android와-ios-비교)
5. [스레드 구조](#5-스레드-구조)
6. [주요 결정](#6-주요-결정)
7. [테스트하기 쉬운 이유](#7-테스트하기-쉬운-이유)
8. [한계와 개선 계획](#8-한계와-개선-계획)

## 1. 한눈에 보기

화살표는 "의존한다(코드에서 참조한다)"는 뜻입니다.

```mermaid
flowchart TD
    app["<b>:app</b> · Android 앱<br/>BaseApplication, MainActivity"]
    ios["<b>iosApp</b> · iOS 앱 (Swift)<br/>CameraEngine, FilterRenderer (Metal)"]
    subgraph shared[":shared (KMP)"]
        am["<b>androidMain</b><br/>CameraX, OpenGL ES, MediaStore"]
        im["<b>iosMain</b><br/>권한, 사진 앱 저장, Swift용 인터페이스"]
        cm["<b>commonMain</b><br/>화면, ViewModel, 설정, 플랫폼 인터페이스"]
    end
    core["<b>:filter-core</b> · 순수 Kotlin<br/>필터 정의, 셰이더 생성, 프레임 통계"]
    app --> am
    ios --> im
    am --> cm
    im --> cm
    cm --> core
```

- 의존은 아래로만 향합니다. `:filter-core`는 아무 모듈도 모르고, `commonMain`은 Android·iOS 전용 API를 import하지 않습니다.
- iOS의 카메라는 Swift에 있지만 Kotlin이 Swift를 참조하지는 않습니다. Kotlin이 인터페이스(`IosGraphics`, `IosCameraEngine`)를 정하고 Swift가 구현해서 앱 시작 때 넘겨줍니다.
- `iosApp`은 `:filter-core`도 직접 씁니다(`Filters`, `MetalShaderSource`, `FrameStats`). `Shared` 프레임워크가 함께 내보내기 때문입니다.

## 2. 디자인 패턴

| 패턴 | 쓰인 곳 | 고른 이유 |
| --- | --- | --- |
| MVVM | `CameraScreen` ↔ `CameraViewModel` | 화면은 그리기만 하고 상태와 판단은 ViewModel에 둡니다. ViewModel이 공통 코드라 두 앱의 동작이 같습니다 |
| 단방향 데이터 흐름(UDF) | `CameraUiState` 하나를 `StateFlow`로 내려 주고, 이벤트는 함수로 올림 | 화면에 보이는 값이 한곳에 있어 서로 어긋나지 않습니다. 렌더링 스레드에서 오는 FPS도 같은 길로 들어옵니다 |
| Repository | `SettingsRepository` → `DataStoreSettingsRepository` | ViewModel은 마지막 필터와 카메라가 어디에 저장되는지 모릅니다 |
| 의존성 주입(DI) | Koin `sharedModule` + `androidModule` / `iosModule` | 공통 모듈은 필요한 인터페이스만 말하고, 구현은 플랫폼 모듈이 채웁니다 |
| Ports & Adapters | `PhotoSaver`, `FilterThumbnailSource`, `CameraPreviewSlot`, iOS의 `IosGraphics`·`IosCameraEngine` | 플랫폼 API가 필요한 곳만 바꿔 끼웁니다. 테스트에서는 가짜 구현을 넣습니다 |
| 데이터로 정의한 필터 | `FilterSpec` 하나에서 `ShaderSource`(GLSL)와 `MetalShaderSource`(Metal)가 셰이더를 생성 | 필터 계산식을 플랫폼마다 다시 쓰지 않아 색이 달라질 여지가 줄어듭니다 |
| 콜백(Observer) | `PreviewCallbacks`, iOS의 `IosCameraListener` | 렌더러는 ViewModel을 모른 채 FPS와 촬영 결과만 알립니다 |

### 플랫폼 경계

| 인터페이스 (공통) | Android 구현 | iOS 구현 |
| --- | --- | --- |
| `CameraPreviewSlot` | `CameraPreview` + `FilterRenderer` (Kotlin, OpenGL ES) | `IosCameraPreview` → Swift `CameraEngine` + `FilterRenderer` (Metal) |
| `PhotoSaver` | `MediaStorePhotoSaver` | `PhotosPhotoSaver` |
| `FilterThumbnailSource` | `SamplePhotoThumbnailSource` | `MetalThumbnailSource` → Swift `AppGraphics` |

설정 저장(`DataStoreSettingsRepository`)은 공통이고, 플랫폼 모듈은 파일 위치만 정합니다.

## 3. 동작 흐름

### 카메라 프레임이 화면에 나오기까지

```mermaid
flowchart TB
    subgraph android["Android"]
        a1["CameraX Preview"] --> a2["SurfaceTexture"] --> a3["FilterRenderer<br/>(OpenGL ES)"] --> a4["화면"]
        a3 -.->|"셔터: glReadPixels"| a5["MediaStore<br/>Pictures/Tintly"]
    end
    subgraph ios["iOS"]
        i1["AVCaptureSession"] --> i2["CVMetalTextureCache"] --> i3["FilterRenderer<br/>(Metal)"] --> i4["화면"]
        i3 -.->|"셔터: 한 번 더 그림"| i5["사진 앱"]
    end
```

실선은 프레임마다, 점선은 셔터를 눌렀을 때만 지나는 길입니다. 점선은 공통 ViewModel을 거칩니다([촬영·저장](#촬영저장)).

### 필터 선택

```mermaid
sequenceDiagram
    participant UI as CameraScreen
    participant VM as CameraViewModel
    participant Repo as SettingsRepository
    participant R as 플랫폼 렌더러
    UI->>VM: selectFilter(id)
    VM->>VM: CameraUiState.filterId 변경
    VM-->>UI: 새 상태 (StateFlow)
    UI->>R: 새 filterId 전달
    Note over R: 다음 프레임부터 새 필터로 그림
    VM->>Repo: setFilter(id) (비동기)
```

- 저장이 끝나기를 기다리지 않고 화면이 먼저 바뀝니다.
- 셰이더 6개는 미리 컴파일해 두므로, 필터를 바꿀 때는 어느 것을 쓸지만 바뀝니다.
- 다음 실행 때는 저장된 필터와 카메라를 읽은 뒤(`isLoaded`) 카메라 화면을 보여 줍니다.

### 촬영·저장

```mermaid
sequenceDiagram
    participant UI as TintlyApp
    participant VM as CameraViewModel
    participant R as 플랫폼 렌더러
    participant S as PhotoSaver
    UI->>VM: onShutter()
    VM->>VM: capture = Saving
    UI->>R: PreviewController.capture()
    R->>R: 필터가 적용된 다음 프레임을 읽음
    R-->>VM: onFrameCaptured(CapturedFrame)
    VM->>S: save(frame)
    S-->>VM: 저장 위치 또는 예외
    VM-->>UI: Saved / Failed → 안내 문구 2초 뒤 Idle
```

- 저장 중에 셔터를 다시 누르면 `onShutter()`가 `false`를 돌려주고 무시합니다.
- 미리보기가 연결되지 않았거나 읽기·저장이 실패하면 `Failed`로 끝나, 셔터를 다시 누를 수 있습니다.
- 두 플랫폼은 `CapturedFrame`(RGBA, 아래 줄부터)이라는 같은 형식으로 결과를 넘깁니다.

## 4. Android와 iOS 비교

| | Android | iOS |
| --- | --- | --- |
| 카메라 | CameraX `Preview` | AVFoundation `AVCaptureSession` (1920×1440, 30fps, sRGB) |
| 프레임 → GPU | `SurfaceTexture` (OES 텍스처) | `CVMetalTextureCache` (복사 없이 Metal 텍스처로) |
| 필터 | OpenGL ES 셰이더 (GLSL ES 1.00) | Metal 셰이더 (앱 실행 중 컴파일) |
| 화면 | `GLSurfaceView`를 `AndroidView`로 | `CAMetalLayer`를 `UIKitView`로 |
| 촬영 | 방금 그린 화면을 `glReadPixels`로 읽음 → 크기는 미리보기 영역 | 같은 프레임을 카메라 해상도(1440×1920)로 한 번 더 그림 |
| 저장 | MediaStore `Pictures/Tintly` (Android 9 이하는 파일로 직접) | 사진 앱에 추가 (`PHPhotoLibrary`) |
| 권한 | 시작할 때 카메라 (Android 9 이하는 저장 공간도) | 시작할 때 카메라, 첫 촬영 때 "사진 추가"만 |
| 버튼 이미지 | 전용 EGL 컨텍스트에서 6종을 한 장에 그려 나눔 | Metal로 필터마다 한 장씩 그림 |
| 카메라 없는 환경 | 해당 없음 | 시뮬레이터에서는 샘플 사진을 30fps로 그림 |

## 5. 스레드 구조

| 일 | Android | iOS |
| --- | --- | --- |
| 화면, 상태 변경 이벤트 | 메인 스레드 | 메인 스레드 |
| 미리보기 그리기 | `GLSurfaceView`의 GL 스레드 | 카메라 큐 (`tintly.camera`) |
| 촬영한 프레임 읽기 | GL 스레드 | 카메라 큐에서 그리고 읽은 뒤, 픽셀 순서 변환은 전역 큐 |
| JPEG 변환·저장 | `Dispatchers.IO` | `Dispatchers.Default` |
| 버튼 이미지 | `Dispatchers.Default` | `Dispatchers.Default` |

- 화면 주사율에 맞춰 계속 그리지 않고, 새 카메라 프레임이 오면 그립니다. Android는 `RENDERMODE_WHEN_DIRTY`(필터를 바꾸거나 셔터를 누를 때도 한 번 그림), iOS는 카메라 콜백을 씁니다. iOS는 처리하지 못한 늦은 프레임을 버립니다(`alwaysDiscardsLateVideoFrames`).
- FPS는 렌더링 스레드에서 바로 `MutableStateFlow.update`로 올립니다. 여러 스레드에서 불러도 안전한 함수입니다.
- 촬영 결과는 `viewModelScope`를 거쳐 저장용 스레드로 넘어갑니다.
- 촬영하는 프레임에서는 두 플랫폼 모두 렌더링 스레드가 GPU 결과를 기다립니다.

측정값(필터별 FPS, 렌더 시간, 메모리)은 [검증문서 05](verification/05-kmp-ios.md)에 있습니다. iPhone 14 Pro에서는 6종 모두 약 30fps이고 프레임당 렌더 CPU 시간은 0.22~0.28ms입니다. GPU 시간은 따로 재지 않았습니다.

## 6. 주요 결정

### Hilt → Koin
Hilt는 Android 전용이라 공통 코드에서 쓸 수 없습니다. 주입 대상이 적어 옮기는 비용이 작았습니다. 대신 Hilt가 컴파일할 때 해 주던 연결 검사가 사라지므로, Android 쪽 연결을 실제로 만들어 보는 `KoinModulesTest`를 추가했습니다.

### iOS 카메라와 Metal은 Swift로
Metal의 화면 버퍼(drawable)는 개수가 정해져 있어 프레임마다 바로 돌려줘야 합니다. Swift는 다 쓴 즉시 놓지만, Kotlin/Native는 가비지 컬렉션 때까지 들고 있을 수 있어 미리보기가 멈출 위험이 있습니다. 이 판단은 두 방식을 비교해 잰 결과가 아니라 메모리 관리 방식의 차이에 근거한 것입니다.

### 필터 계산식은 한 번만
필터 본문은 GLSL 문장 하나입니다. `MetalShaderSource`가 `vec3` → `float3` 같은 자료형 별칭을 붙여 같은 본문을 Metal에서 컴파일합니다. 결과가 같은지는 CPU로 계산한 기준값(`FilterReference`)과 두 플랫폼의 GPU 출력을 픽셀 단위로 비교해 확인합니다. iPhone 14 Pro와 Galaxy A32에서 6종 모두 최대 1/255 차이였습니다([색 비교 표](verification/05-kmp-ios.md#필터-색-비교-표-b3에서-채움)).

## 7. 테스트하기 쉬운 이유

화면, ViewModel, 필터 정의가 카메라와 GPU를 직접 알지 못해서 대부분을 기기 없이 테스트할 수 있습니다.

| 대상 | 방법 | 실행 환경 |
| --- | --- | --- |
| 필터 정의, 셰이더 문자열, 프레임 통계 | `:filter-core` 공통 테스트 | JVM, iOS 시뮬레이터 |
| `CameraViewModel` | 가짜 `SettingsRepository`·`PhotoSaver`·`FilterThumbnailSource`를 넣어 상태 변화를 확인 | JVM, iOS 시뮬레이터 |
| `CameraScreen` | 미리보기 자리에 단색 상자를 넣고 버튼과 문구를 확인 (Robolectric) | JVM |
| Koin 연결 | `KoinModulesTest` | JVM (Android 쪽만) |
| 필터 색 | `FilterColourTest`, `FilterRendererTests`에서 `FilterReference`와 비교 | GPU 필요: Android 기기, iOS 앱 테스트 |

카메라 미리보기, 전·후면 전환, 실제 저장 결과는 실기기에서 직접 확인하고 검증문서에 기록합니다.

## 8. 한계와 개선 계획

### 지금 구조의 한계
- **UseCase 층이 없습니다.** ViewModel이 Repository와 `PhotoSaver`를 바로 부르므로 엄밀한 Clean Architecture는 아닙니다. 지금은 화면이 하나이고 "필터 저장", "사진 저장"처럼 호출 한 번으로 끝나는 일이 대부분이라, 층을 더하면 전달만 하는 클래스가 늘어납니다. 여러 저장소를 묶는 규칙이 생기거나 같은 로직을 여러 화면이 쓰게 되면 추가합니다.
- **`CameraUiState`가 Compose의 `ImageBitmap`을 담습니다.** 버튼 이미지 때문에 상태가 UI 라이브러리에 묶여 있습니다. 두 앱 모두 Compose 화면이라 그대로 두었습니다.
- **iOS의 Koin 연결은 자동 테스트가 없습니다.** 앱을 실행해야 확인됩니다.
- **필터를 추가할 때 고칠 곳이 한 군데는 아닙니다.** `Filters` 외에 화면 이름(`FilterNames`, 문자열)과 테스트용 기준값(`FilterReference`)도 더해야 합니다.

### iOS 최적화 계획
Android까지 포함한 전체 계획과 측정 방법은 [작업지시서 07](work-orders/07-performance.md)에 있습니다.

코드를 읽고 찾은 후보입니다. **아직 구현하지 않았고 효과도 재지 않았습니다.** 별도 PR에서 전후를 측정하며 진행합니다.

| # | 지금 코드 | 계획 |
| --- | --- | --- |
| 1. 촬영 때 픽셀 복사 | 사진 한 장이 Metal 텍스처 → Swift `Data` → 순서를 바꾼 `Data` → Kotlin `ByteArray` → 위아래를 되돌린 `ByteArray`로 복사됩니다. `rgbaBottomUp`에서 뒤집은 것을 `rgbaTopDown`에서 다시 뒤집습니다 | 위아래 순서를 한 가지로 맞춰 두 번 뒤집지 않게 하고 중간 복사를 줄입니다. 촬영 중 최대 메모리와 저장 시간을 비교합니다 |
| 2. 셰이더 컴파일 | 앱을 실행할 때마다 `FilterRenderer`가 셰이더 6개를 소스에서 컴파일합니다. 카메라 화면을 만드는 메인 스레드가 이 작업을 하거나 끝나기를 기다릴 수 있습니다 | 빌드할 때 미리 컴파일하거나 결과를 저장해 다시 쓰는 방법을 비교합니다. 앱 시작부터 첫 프레임까지의 시간을 잽니다 |
| 3. 버튼 사진 디코딩 | `renderSquare`가 필터마다 불려 같은 샘플 사진을 6번 디코딩합니다 | 한 번 디코딩한 텍스처를 6종에 같이 씁니다. 버튼 이미지가 준비되는 시간을 잽니다 |
