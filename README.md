# Tintly

**실시간 카메라 필터 앱 · Android → Kotlin Multiplatform + iOS로 확장 중**
*Real-time camera filter app, growing from Android into Kotlin Multiplatform + iOS*

> 2026-02 레트리카(Retrica) 채용 과제(3일)로 만든 Android 필터 카메라에서 출발한 개인 프로젝트입니다. 출발 시점 코드는 태그 [`v0-assignment`](../../tree/v0-assignment), 제출 문서는 [docs/origin](docs/origin/assignment-writeup.md)에 보존했습니다.

[한국어](#한국어) · [English](#english)

---

## 한국어

### 무엇을 하나
CameraX로 받은 카메라 프레임을 OpenGL ES 셰이더로 실시간 처리해 필터를 적용합니다. 현재 필터 6종(원본·흑백·세피아·반전·비네트·포스터), 전·후면 전환, 실시간 FPS 표시, 마지막 설정 복원을 지원합니다.

### 로드맵
| 단계 | 내용 | 상태 |
| --- | --- | --- |
| 0 | 채용 과제 제출본 (Kotlin, XML, MVVM, Hilt, CameraX, OpenGL ES) | ✅ `v0-assignment` |
| 1 | 이름·패키지 정리, 빌드 도구 최신화 | 🚧 진행 중 |
| 2 | Jetpack Compose 전환, 필터 엔진 모듈 분리, 사진 촬영·저장, 테스트·성능 측정 | ⏳ |
| 3 | Kotlin Multiplatform 공유 모듈 + Compose Multiplatform iOS 앱 (AVFoundation + Metal 필터) | ⏳ |
| 4 | (선택) Ktor 필터 프리셋 공유 서버 | ⏳ |

### 구조 (현재)
```
CameraX Preview ─▶ SurfaceTexture ─▶ GLRenderer (fragment shader 교체) ─▶ GLSurfaceView
                         ▲                       ▲
                   MainActivity ◀── MainViewModel ◀── SharedPreferences (마지막 필터·카메라)
```
기술 선택 이유(CameraX vs Camera2, GPU 셰이더 vs CPU 버퍼)와 성능 최적화 내용은 [출발점 문서](docs/origin/assignment-writeup.md)에 있습니다.

### 개발 방식: 작업지시서 → 검증 → 구현
AI 코딩 에이전트와 함께 개발합니다. 단계마다 먼저 **작업지시서**(목적, 할 일, 하지 않을 것, 완료 조건)와 **검증문서**(무엇을 어떻게 확인할지)를 쓰고, 구현 후 검증문서를 채웁니다. 판단과 검증은 직접 합니다.
- 작업지시서: [docs/work-orders](docs/work-orders)
- 검증문서: [docs/verification](docs/verification)

### 빌드
Android Studio 최신 안정 버전에서 열고 `app`을 실행합니다. 최소 Android 7.0 (API 24).

---

## English

### What it does
Applies filters in real time by running CameraX preview frames through OpenGL ES fragment shaders. Six filters (none, grayscale, sepia, invert, vignette, posterize), front/back camera switching, live FPS overlay, and restoring the last-used settings.

### Origin
Started as a 3-day hiring assignment in February 2026. The original state is preserved at tag `v0-assignment` and in [docs/origin](docs/origin/assignment-writeup.md) (Korean).

### Roadmap
1. Rename and toolchain cleanup (in progress)
2. Jetpack Compose UI, filter engine as a module, photo capture, tests and frame-time benchmarks
3. Kotlin Multiplatform shared module + Compose Multiplatform iOS app (AVFoundation + Metal filters)
4. (Optional) Ktor server for sharing filter presets

### How it is built
Developed with AI coding agents under a *work order → verification* loop: every stage starts with a written work order and a verification checklist in [docs/](docs), and ends with the checklist filled in.

---
Anthony Jo · [anthony-jo.github.io](https://anthony-jo.github.io)
