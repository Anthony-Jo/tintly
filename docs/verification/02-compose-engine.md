# 검증문서 02: Compose 전환, 필터 엔진 분리, 촬영·저장, 테스트

작업지시서: [docs/work-orders/02-compose-engine.md](../work-orders/02-compose-engine.md)
상태 표기: ✅ 확인 · ⏳ 대기 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 빌드·테스트 | `./gradlew assembleDebug test`, 경고 0건 | ✅ 2026-12-05 `clean` 후 `--warning-mode all --rerun-tasks`: BUILD SUCCESSFUL, Kotlin·Gradle·AGP 경고 0건. 테스트 38개 통과 (`:filter-core` 18, `:app` 20) |
| 2 | `:filter-core` 순수 Kotlin | `grep -r "import android" filter-core/` 결과 없음 | ✅ 결과 없음. `org.jetbrains.kotlin.jvm` 모듈이라 Android 클래스는 컴파일 자체가 안 됨 |
| 3 | 회귀 없음 | 실기기: 권한 → 프리뷰 → 필터 6종 → 전·후면 → FPS → 재실행 복원 | ✅ 아래 "실기기 회귀" 참고 |
| 4 | 촬영·저장 | 필터 2종 이상으로 촬영 → 갤러리 Pictures/Tintly 에 필터 적용 상태로 저장 | ✅ Sepia·Invert 촬영 → `/sdcard/Pictures/Tintly/Tintly_20261205_220720_275.jpg`, `…_220726_454.jpg` (1080×1440). MediaStore `relative_path=Pictures/Tintly/`, `is_pending=0`. 내려받아 확인: 위아래 바른 방향, 화면과 같은 필터 색. 화면에 "Pictures/Tintly에 저장됨" 표시 |
| 5 | 성능 | 필터별 평균 FPS·프레임 시간 표 (1단계 29~30fps 대비) | ✅ 6종 모두 29.8~29.9fps, 평균 33.4~33.5ms. 아래 "성능" 표 |
| 6 | 촬영 방식 비교 | readPixels vs ImageCapture+오프스크린 셰이더, 선택 이유 | ✅ (a) readPixels 선택. 아래 "촬영 방식" |
| 7 | README 스크린샷 | 무난한 장면, 방·화면 노출 없음, EXIF 제거 | ✅ 아래 "스크린샷" |

## 실기기 회귀 (2026-12-05, Galaxy Z Flip5 SM-F731N, Android API 37)
- 업그레이드 설치: 1단계 앱(SharedPreferences `last_filter=SEPIA`, `last_camera=1`) 위에 설치 → 첫 실행에서 DataStore로 옮겨져 Sepia·후면으로 시작, `shared_prefs/tintly_pref.xml` 삭제됨
- 권한: `pm revoke` 후 실행 → 시스템 권한 창 → 허용 → 프리뷰. `user-fixed`로 거부 고정 → 권한 안내 화면 → "설정으로 이동"이 앱 정보 화면을 엶
- 필터 6종: 필터 줄에서 다음 항목을 6번 눌러 None·Grayscale·Sepia·Invert·Vignette·Posterize 모두 전환, 가운데 스냅과 무한 스크롤 동작 유지, "필터: …" 표시 변경
- 전·후면: 전환 버튼 → 카메라 ID 1(전면) 사용, 다시 누르면 ID 0(후면) (`dumpsys media.camera`)
- FPS 표시: "29.9 FPS · 33.5 ms" 형식으로 0.5초마다 갱신
- 재실행 복원: 전면·Sepia 상태에서 강제 종료 → 재실행 시 전면 카메라·Sepia 복원 (DataStore `filter_id=sepia`, `camera_facing=FRONT`)
- 일시정지·복귀: 홈 → 복귀 2회, 프리뷰와 FPS 정상 재개 (GL 컨텍스트 재생성 후 카메라 재바인딩)
- 크래시 로그 없음 (`logcat -b crash`)

## 성능
측정 방법
- 렌더러(`FilterRenderer`)가 `onDrawFrame` 시작 시각 간격(프레임 시간)과 그리는 데 쓴 CPU 시간(`updateTexImage`~`glDrawArrays`, GPU 완료는 기다리지 않음)을 `FrameStats`(:filter-core)에 모아 5초마다 `TintlyPerf` 태그로 logcat에 남긴다. 필터를 바꾸면 창을 새로 시작한다.
- 후면 카메라, 미리보기 1080×1440, 장면을 고정하고 `adb shell input tap`으로 다음 필터를 누른 뒤 17초씩 두고, 필터마다 5초 창 3개(약 450프레임)를 합쳤다: `adb logcat -s TintlyPerf:I`
- 기기: Galaxy Z Flip5, 실내 조명, 충전 중

| 필터 | 프레임 | 평균 FPS | 평균 프레임 시간 (ms) | p95 프레임 시간 (ms) | 렌더 CPU 시간 (ms) |
| --- | --- | --- | --- | --- | --- |
| None | 448 | 29.8 | 33.5 | 41.4 | 1.06 |
| Grayscale | 449 | 29.9 | 33.4 | 40.7 | 1.05 |
| Sepia | 449 | 29.9 | 33.4 | 40.8 | 0.95 |
| Invert | 448 | 29.9 | 33.5 | 40.7 | 0.94 |
| Vignette | 448 | 29.8 | 33.5 | 40.4 | 1.01 |
| Posterize | 448 | 29.9 | 33.4 | 41.0 | 1.17 |

- 1단계(29~30fps)와 같다. 카메라가 30fps로 프레임을 주고 렌더링은 프레임당 약 1ms라 필터 사이 차이가 없다. 병목은 카메라 프레임 속도다.
- 전면 카메라(Sepia): 29.8fps, 평균 33.5ms
- 어두운 장면에서는 카메라 자동 노출이 프레임 속도를 26fps 안팎까지 낮춘다(측정 전 어두운 장면에서 26.3fps, p95 = 평균). 필터와 무관하다.

## 촬영 방식
| | (a) GL 프레임 `glReadPixels` | (b) `ImageCapture` + 같은 셰이더 오프스크린 적용 |
| --- | --- | --- |
| 결과 색 | 화면에 그린 픽셀 그대로 (미리보기와 같음) | 같은 셰이더지만 `sampler2D` 변형이 필요하고, 정지 사진 파이프라인(노이즈 처리·HDR)이 달라 미리보기와 색이 다를 수 있음 |
| 해상도 | 미리보기 크기 (Z Flip5 1080×1440) | 센서 최대 (12MP, 4000×3000) |
| 구현 | 렌더러에 수십 줄 | ImageCapture 유스케이스, EXIF 회전·전면 좌우반전, 큰 텍스처(GL 최대 크기 확인), FBO, 별도 셰이더 경로 |
| 메모리·지연 | 약 6MB, 다음 프레임에서 한 번 읽기 | 12MP RGBA 약 48MB ×2, 셔터 지연 수백 ms |

선택: (a). 이번 단계 목표는 "보이는 그대로 저장"과 필터 색 불변이라 미리보기와 같은 결과가 보장되는 쪽을 택했다. 흐름: 셔터 → 다음 프레임에서 `glReadPixels` → 위아래 뒤집기(`CapturedFrame`) → JPEG 95 → MediaStore `Pictures/Tintly`(Android 10+는 `IS_PENDING`, 9 이하는 파일 + 미디어 스캔). 고해상도가 필요해지면 (b)를 별도 단계로 넣는다.

## 스크린샷
- `docs/images/stage2-{none,grayscale,sepia,invert,vignette,posterize}.jpg`: 같은 장면(노트북 키보드)에서 필터만 바꾼 앱 화면, `stage2-saved.jpg`: 셔터 직후 저장 표시, `stage2-capture-sepia.jpg`: 실제 저장된 사진
- 장면은 저장소 주인이 정함. 첫 장면(글씨 많은 과자 통·포장지)과 노트북 화면이 켜져 대화 내용이 읽히는 장면은 쓰지 않았다. 최종 장면은 키보드 위주이고 위쪽에 노트북 화면 아래 가장자리(독 아이콘)가 초점 밖으로 걸린다
- 처리: 상태 표시줄·내비게이션 바를 잘라내고, 미리보기 위쪽 띠(독 부분, 화면 좌표 y 100~400)를 흐리게 처리한 뒤 FPS·필터 표시는 원래 글자를 다시 얹음. 너비 540px, JPEG로 새로 저장해 메타데이터 없음(EXIF·PNG 텍스트 확인)
- 촬영 사진은 기기 갤러리(Pictures/Tintly)에 남아 있다

## 기록
- 2026-12-05 버전 (작업 시점 Maven 메타데이터 기준 최신 안정판)
  - Compose BOM 2026.12.00 (ui 1.13.1, material3 1.5.0), activity-compose 1.13.0, lifecycle-runtime/viewmodel-compose 2.11.1, core-splashscreen 1.2.0, datastore-preferences 1.3.0, Robolectric 4.18.1, kotlinx-coroutines-test 1.11.0
  - Kotlin 2.4.21 유지: Hilt 최신이 여전히 2.61이고 Kotlin 2.5 메타데이터를 읽지 못함
  - compileSdk 37 → 37.2 (`release(37) { minorApiLevel = 2 }`): Compose 1.13이 37.1 이상을 요구. targetSdk는 37 그대로
  - 제거: appcompat, material(View), constraintlayout, livedata, activity-ktx(activity-compose가 포함), camera-view, camera-extensions, espresso, ViewBinding
- 구조
  - `:filter-core`: `FilterSpec`(id, 이름 키, 셰이더 본문, `{{key}}` 파라미터와 범위 검증), `Filters`, `ShaderSource`, `FilterCarousel`(무한 스크롤 위치 계산), `CameraSettings`, `FrameStats`
  - `:app`: `MainActivity`(SplashScreen API, edge-to-edge) → `TintlyApp`(권한) → `CameraScreen`(상태 없는 Compose 화면, 프리뷰는 슬롯) + `CameraPreview`(`AndroidView` 안의 GLSurfaceView, CameraX 바인딩) + `CameraViewModel`(`StateFlow<CameraUiState>`) + DataStore·MediaStore
- 필터 색 불변: 셰이더 문자열을 1단계 `GLRenderer`에서 그대로 옮겼고, `FiltersTest`가 생성된 GLSL을 1단계 문자열과 글자 단위로 비교한다
- 발견·수정: `{{key}}` 정규식의 닫는 `}}`를 JVM은 받아들이지만 Android ICU 정규식은 거부해 첫 실행에서 크래시. `\}\}`로 이스케이프(3단계 KMP에서도 안전)
- 1단계 매니페스트에 `android:icon`이 없어 기본 아이콘으로 보이던 것을 고침
- Compose UI 테스트는 Robolectric으로 JVM에서 돌아 `./gradlew test`에 포함된다. 빈 `ComponentActivity`는 테스트 규칙(`ComposeHostRule`)이 Robolectric 패키지 관리자에 등록한다
