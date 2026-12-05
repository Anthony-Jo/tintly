# 검증문서 01: 이름 변경과 저장소 정리

작업지시서: [docs/work-orders/01-cleanup.md](../work-orders/01-cleanup.md)
상태 표기: ✅ 확인 · ⏳ 대기 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 회사 이름이 코드·리소스에 남지 않음 | `git grep -n -i retrica` → README 출발점 한 줄, docs/만 허용 | ✅ README 출발점 한 줄과 docs/(작업지시서·검증문서)만 남음 (2026-12-05) |
| 2 | 디버그 빌드 성공 | `./gradlew assembleDebug` | ✅ BUILD SUCCESSFUL (Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21, JDK 21 = Android Studio JBR). 경고 2건: `window.statusBarColor`(API 35부터 deprecated, SDK 37로 올리며 새로 생김), `adapterPosition`(기존 코드). 빌드를 막지 않아 수정 안 함 |
| 3 | 실기기 동작 | 권한 → 프리뷰 → 필터 6종 전환 → 전·후면 전환 → FPS 표시, 재실행 시 마지막 필터·카메라 복원 | ✅ 2026-12-05 Galaxy Z Flip5(SM-F731N, Android API 37): 권한 취소 후 실행 → 권한 창 → 허용 → 프리뷰, 필터 6종(None·Grayscale·Sepia·Invert·Vignette·Posterize) 전환, 후면 → 전면 전환, FPS 29~30 표시, 강제 종료 후 재실행 시 Posterize·전면 카메라 복원. 크래시 로그 없음 |
| 4 | 별개 앱으로 설치 | `adb shell pm list packages | grep tintly` | ✅ `package:io.github.anthonyjo.tintly` 로 설치됨(targetSdk 37) |
| 5 | 출발점 태그 | `git ls-remote --tags origin v0-assignment` → 38a6534 | ✅ `refs/tags/v0-assignment^{}` → 38a6534fbc8c |
| 6 | local.properties 미추적 | `git ls-files local.properties` 결과 없음 | ✅ `git ls-files local.properties` 결과 없음 |
| 7 | 변경 전후 스크린샷 | docs/images/ 에 before/after 1장씩 | ✅ after: [docs/images/after-stage1.png](../images/after-stage1.png) (Z Flip5, Grayscale, 540×1320, 메타데이터 제거). before: [docs/origin/assignment-writeup.md](../origin/assignment-writeup.md)의 과제 제출 스크린샷 |

## 기록
- 2026-12-05 빌드 도구 최신화 (작업 시점 Maven 메타데이터·Gradle 공식 버전 기준 최신 안정판)
  - Gradle 9.9.3 (wrapper 새로 추가: gradlew, gradlew.bat, gradle-wrapper.jar), AGP 9.5.3, compileSdk·targetSdk 37, Java·jvmTarget 17
  - Kotlin 2.4.21: 최신은 2.5.0이지만 Hilt 2.61의 kotlin-metadata-jvm이 2.4까지만 읽어 KSP 처리 실패("Metadata version 2.5.0, maximum supported 2.4.0"). Hilt가 2.5를 지원하면 올린다
  - KSP 2.3.15, Hilt 2.61 (kapt → KSP), CameraX 1.7.0, coroutines 1.11.0, core-ktx 1.19.1, appcompat 1.8.0, material 1.14.0, constraintlayout 2.2.2, lifecycle 2.11.1, activity 1.13.0, androidx.test junit 1.3.0, espresso 3.7.0
  - `gradle/libs.versions.toml` 도입. AGP 9 내장 Kotlin을 쓰므로 앱 모듈의 `org.jetbrains.kotlin.android` 플러그인은 빼고 루트에서 버전 고정만 한다
  - 제거: `android.enableJetifier`(support 라이브러리 의존 없음), kapt용 `--add-opens` jvmargs, `ndkVersion`(네이티브 코드 없음), `buildFeatures.shaders`(`src/main/shaders` 없음, 셰이더는 res/raw에서 런타임 컴파일)
  - 기능·UI 코드는 바꾸지 않음
