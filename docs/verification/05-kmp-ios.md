# 검증문서 05: Kotlin Multiplatform 전환과 iOS 앱

작업지시서: [docs/work-orders/05-kmp-ios.md](../work-orders/05-kmp-ios.md)

상태: ⏳ 확인 전 · ✅ 통과 · ❌ 실패. 결과에는 날짜와 실제 수치를 적는다.
기기: Galaxy Z Flip5, iPhone 14 Pro(iOS 27.3), 시뮬레이터 iPhone 18 Pro(iOS 27.3). Xcode 27.3

## 05-A. 공유 모듈로 옮기기
| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| A1 | Android 빌드·테스트 | `./gradlew clean :app:assembleDebug` 와 전체 Android·JVM 테스트. 테스트 수가 지금(50개)보다 줄지 않음 | ✅ 2026-12-26 `clean` 뒤 `:app:assembleDebug`와 전체 테스트 성공. Android·JVM 테스트 52개(`:filter-core` 25, `:shared` 27) 통과, 전환 전 50개 |
| A2 | iOS 쪽 테스트 | `:filter-core`·`:shared`의 `iosSimulatorArm64Test` 성공 | ✅ 2026-12-26 40개 통과 (`:filter-core` 25, `:shared` 15). 공통 테스트가 두 플랫폼에서 같이 돈다 |
| A3 | 빌드 경고 | 새 경고 0건. 없앨 수 없는 의존성 경고는 원인과 함께 아래에 기록 | ✅ Kotlin·Gradle·AGP 경고 0건. iOS 테스트를 링크할 때만 Kotlin/Native 캐시 안내가 나온다. 아래 "빌드 경고" 참고 |
| A4 | 공통 코드 경계 | `commonMain`에서 `android.`, `java.`, `javax.`, `platform.` import 검색 결과 없음 | ✅ `filter-core`·`shared`의 `commonMain` 모두 결과 없음 |
| A5 | Hilt 제거 | `git grep -iE "hilt\|dagger\|ksp"` 결과가 docs와 변경 이력 설명뿐 | ✅ docs를 빼면 README 로드맵 0단계 설명 한 줄만 남음 |
| A6 | 셰이더 불변 | 기존 `FiltersTest`의 GLSL 글자 단위 비교 통과 | ✅ JVM과 iOS 시뮬레이터 양쪽에서 통과 |
| A7 | 설정 보존 | Z Flip5: 병합 전 빌드에서 포스터·전면 선택 → 새 빌드로 덮어 설치 → 그대로 복원 | ✅ 2026-12-26 Galaxy A32(Android 13)에서 전환 전 빌드로 포스터·전면 선택 → 덮어 설치 → 포스터·전면 카메라 복원. Z Flip5 대신 연결된 실기기로 확인. 에뮬레이터(API 34)도 같음 |
| A8 | Android 회귀 | Z Flip5: 권한 허용·거부, 필터 6종, 무한 스크롤, 전·후면 전환, 촬영·저장, 홈 복귀, 버튼 이미지, 한/EN 문구 | ✅ 2026-12-26 Galaxy A32에서 필터 6종, 필터 줄 밀기, 전·후면 전환, 세피아 촬영·저장(1080×1440), 홈 복귀 3회, 권한 거부 → 설정 열기 → 허용 후 미리보기, 한국어 문구 정상. 크래시 0건. 영어 문구는 에뮬레이터에서 확인 |
| A9 | Android 성능 | 필터별 FPS·프레임 시간(04와 같은 방식), 29.8~29.9fps 수준 유지 | ⏳ Galaxy A32에서는 전환 전후가 같음(아래 표). 29.8~29.9fps 기준은 Z Flip5 측정값이라 이 폰으로는 확인하지 못함 |

### 구현 요약
- `:filter-core`는 KMP(jvm, iosArm64, iosSimulatorArm64). 소스는 폴더만 옮겼고 내용은 그대로다
- `:shared`를 새로 만들어 화면·ViewModel·설정 저장을 `commonMain`으로, CameraX·OpenGL ES·MediaStore를 `androidMain`으로 옮겼다. `:app`에는 `Application`, `MainActivity`, 매니페스트, 아이콘만 남는다
- 플랫폼 경계: `CameraPreviewSlot`(미리보기 화면), `PreviewCallbacks`(FPS·촬영 결과), `PreviewController`(셔터), `PhotoSaver`, `FilterThumbnailSource`, `DataStore`. 05-B에서 iOS는 이것들만 구현하면 된다
- Hilt는 컴파일할 때 연결을 검사하지만 Koin은 실행할 때 찾으므로, 전체 연결을 만들어 보는 `KoinModulesTest`를 추가했다
- 공통 코드에는 `String.format`이 없어 FPS 표시용 `oneDecimal`을 만들고 테스트했다. 모든 언어에서 소수점이 점(.)인 것은 전과 같다
- 테스트 이름 두 개에서 쉼표를 뺐다(Kotlin/Native가 허용하지 않음). 검사 내용은 같다
- Gradle 메모리를 2GB에서 6GB로 늘렸다(Kotlin/Native 링크)

### 빌드 경고
- iOS 테스트를 링크할 때 `warning: could not open '…/.konan/…-cache.a(….o)'`가 여러 줄 나온다. Kotlin/Native가 내려받은 표준 라이브러리 캐시의 디버그 정보를 찾지 못한다는 안내로, 우리 코드의 경고가 아니고 테스트 결과에도 영향이 없었다. Android 빌드에는 나오지 않는다
- 사전 확인 때 나온 `KLIB loader … unique_name` 경고는 이 구성에서는 나오지 않았다

### 에뮬레이터 확인 (2026-12-26, Pixel 3a API 34)
- 필터 6종을 눌러 전환, 필터 줄 밀기 뒤 가운데 스냅, 버튼 사진 6종 표시
- 전·후면 전환, 세피아로 촬영 → `Pictures/Tintly`에 1080×1440 JPEG, 색과 방향 정상
- 홈 → 복귀 3회, 강제 종료 뒤 재실행 시 세피아 복원
- 권한 거부 → 안내 화면 → 설정 열기 → 허용 후 복귀하면 미리보기
- 앱 언어를 한국어로 바꾸면 "필터: Sepia", "사진 촬영", "카메라 전환"

### 전환 전후 성능 (2026-12-26, Galaxy A32, 후면 카메라, 필터마다 5초 창 3개)
| 필터 | 전환 전 FPS | 전환 후 FPS | 전환 전 렌더 CPU ms | 전환 후 렌더 CPU ms |
| --- | --- | --- | --- | --- |
| None | 23.95~23.97 | 23.94~23.96 | 2.17~2.70 | 2.74~2.78 |
| Grayscale | 23.95~24.07 | 22.31~23.95 | 2.71~2.73 | 2.67~2.76 |
| Sepia | 23.94~23.95 | 23.96~23.98 | 2.42~2.64 | 2.70~2.75 |
| Invert | 23.94~23.98 | 23.95~24.01 | 2.58~2.75 | 2.70~2.73 |
| Vignette | 23.95~23.97 | 23.94~23.97 | 2.70~2.73 | 2.71~2.74 |
| Posterize | 23.94~23.96 | 23.94~24.02 | 2.72~2.77 | 2.62~2.73 |

- 전환 후 흑백의 창 하나가 22.31fps였고(p95 68.5ms) 앞뒤 창은 23.9fps였다. 원인은 확인하지 않았다
- 후면 카메라가 전환 전에도 24fps였다. 같은 때 전면은 29.5fps였으므로 어두운 장면의 노출 때문으로 보이지만 확인한 것은 아니다

## 05-B. iOS 미리보기와 Metal 필터
| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| B1 | iOS 빌드 | `xcodebuild`로 시뮬레이터·기기 빌드 성공. 최소 버전 iOS 16 확인 | ✅ 2026-12-26 시뮬레이터(Debug)와 기기용(Debug·Release, 서명 없이) 빌드 성공. 만들어진 앱의 `MinimumOSVersion` 16.0 |
| B2 | 서명·설치 | iPhone 14 Pro에 설치·실행. 앱 이름·아이콘 확인 | ✅ 2026-12-26 iPhone 14 Pro(iOS 27.3)에 서명한 릴리스 빌드 설치·실행. 처음 한 번은 폰에서 개발자 앱 신뢰가 필요. 이름·아이콘은 시뮬레이터에서 확인 |
| B3 | 필터 색 | 같은 256px 이미지를 6종으로 그려 Android·iOS 픽셀 비교, 채널 차이 2/255 이하. 필터별 최대 차이를 표로 기록 | ✅ 2026-12-26 iPhone 14 Pro와 Galaxy A32 모두 6종이 기준값(`FilterReference`)과 1/255 이하라 서로 2/255 이하다. Android 에뮬레이터는 포스터의 순백에서만 실패. 아래 표와 설명 참고 |
| B4 | 미리보기 | iPhone: 방향·비율 정상, 전면 좌우 반전이 Android와 같음, 필터 6종 전환 | ✅ 2026-12-26 iPhone에서 방향·비율, 필터 6종 전환, 전면 좌우 반전 정상 (skjo 확인) |
| B5 | 버튼 이미지 | 6개 버튼이 같은 사진에 각 필터로 보임, 위아래 정상 | ✅ 2026-12-26 iPhone에서 버튼 사진과 같은 색으로 바뀜 (skjo 확인). 버튼 6개의 모습과 위아래는 시뮬레이터에서 확인 |
| B6 | 화면 겹침·터치 | 미리보기 위의 버튼·글자가 보이고 모두 눌림, 필터 줄 스크롤·스냅 정상 | ✅ 2026-12-26 iPhone에서 필터 버튼, 필터 줄 밀기·스냅, 카메라 전환 동작 (skjo 확인) |
| B7 | 권한 | 처음 요청 → 거부 화면 → 설정에서 허용 후 복귀 | ⏳ iPhone에서 첫 요청 허용, 껐던 권한을 다시 켜면 미리보기 진입 확인 (skjo). "설정으로 이동"이 Tintly 설정을 바로 여는지는 iPhone 확인이 남음. 시뮬레이터에서는 요청 창 → 거부 화면 → 허용 후 미리보기, 버튼은 설정 앱 첫 화면을 엶 |
| B8 | 백그라운드 | 홈으로 나가면 카메라 정지(초록 표시등 꺼짐), 복귀 시 재개. 5회 반복에 크래시 없음 | ✅ 2026-12-26 iPhone에서 홈 왕복 5회, 카메라 표시 꺼짐과 재개 정상 (skjo 확인) |
| B9 | 시뮬레이터 | 카메라 없이 실행해도 사진 입력으로 화면과 필터 확인 가능 | ✅ 2026-12-26 iPhone 18 Pro 시뮬레이터(iOS 27.3)에서 버튼 사진이 미리보기로 나오고 필터 전환·FPS 표시 동작 |
| B10 | Android 영향 없음 | A1 다시 통과 | ✅ 2026-12-26 `:app:assembleDebug` 성공, Android·JVM 테스트 56개(`:filter-core` 29, `:shared` 27), iOS 시뮬레이터 44개(29 + 15) 통과, Kotlin·Gradle 경고 0건 |

### 구현 요약
- 필터 본문은 하나다. `MetalShaderSource`가 GLSL 자료형 이름만 Metal에 맞춰 주고, 같은 본문을 앱 시작 때 컴파일한다
- 카메라와 Metal은 Swift(`iosApp`), 화면·상태·설정·권한 흐름은 Kotlin이다. 경계는 `IosCameraEngine`·`IosGraphics` 두 인터페이스
- 렌더링을 Swift에 둔 이유: Metal의 화면 버퍼는 프레임마다 바로 돌려줘야 하는데, Kotlin/Native는 가비지 컬렉션 때까지 들고 있을 수 있어 미리보기가 멈출 위험이 있다
- 카메라는 1920×1440(4:3), 30fps, sRGB로 고정하고 전면만 좌우 반전한다. 실제 기기 확인은 B4
- 셔터는 아직 저장하지 않고 실패 안내가 나온다(05-C)
- Metal 테스트는 앱 안에서 도는 XCTest(`iosAppTests`)로 정했다. 여기서는 Metal 장치를 정상으로 얻는다

### 빌드 경고 (iOS)
- `libicu … was built for newer 'iOS-simulator' version (18.5) than being linked (16.0)`: Compose Multiplatform이 함께 주는 라이브러리의 시뮬레이터용 파일에서 한 번 나온다. 기기용 빌드에는 없다
- `Metadata extraction skipped, no AppIntents.framework dependency found`: App Intents를 쓰지 않는다는 Xcode 안내

## 05-C. iOS 촬영·저장과 마무리
| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| C1 | 촬영·저장 | iPhone: 세피아·반전 등 2종 이상 저장, 사진 앱에서 필터·방향·크기 확인 | ⏳ |
| C2 | 사진 권한 | 추가 전용 권한만 요청. 거부하면 실패 안내가 나오고 앱은 계속 동작 | ⏳ |
| C3 | 설정 복원 | 앱을 완전히 종료 후 재실행 → 마지막 필터·카메라 | ⏳ |
| C4 | iOS 성능 | 릴리스 빌드, 필터마다 5초 창 3개. 평균 29fps 이상 | ⏳ |
| C5 | 메모리 | 5분 미리보기와 촬영 20회 동안 메모리가 계속 늘지 않음 | ⏳ |
| C6 | 공개 저장소 | 팀 ID·Apple ID·UDID·프로비저닝 파일이 커밋 이력에 없음 | ⏳ |
| C7 | README·스크린샷 | 한/EN 갱신, iOS 스크린샷에 개인정보·EXIF 없음 | ⏳ |

## iOS 성능 표 (C4에서 채움)
| 필터 | FPS | 평균 프레임 ms | p95 ms | 렌더 CPU ms |
| --- | --- | --- | --- | --- |
| None | | | | |
| Grayscale | | | | |
| Sepia | | | | |
| Invert | | | | |
| Vignette | | | | |
| Posterize | | | | |

## 필터 색 비교 표 (B3에서 채움)
기준값(`FilterReference`) 대비 최대 채널 차이(/255). 입력은 두 플랫폼이 같은 256px 이미지다.

| 필터 | iOS 시뮬레이터 (Metal) | Android 에뮬레이터 (OpenGL ES) | iPhone 14 Pro | Galaxy A32 |
| --- | --- | --- | --- | --- |
| None | 0 | 0 | 0 | 0 |
| Grayscale | 1 | 1 | 1 | 1 |
| Sepia | 1 | 1 | 1 | 1 |
| Invert | 0 | 0 | 0 | 0 |
| Vignette | 0 | 1 | 0 | 1 |
| Posterize | 0 | **32** | 0 | 0 |

- 에뮬레이터의 포스터 차이는 입력이 정확히 255인 채널에서만 생긴다(768개 모두 255 → 223). GPU가 255를 1.0보다 아주 조금 작게 읽으면 `floor(c * 8)`이 한 단계 내려가기 때문이다. 나머지 입력값은 모두 맞다
- Galaxy A32(Mali-G52)에서는 생기지 않아 `FilterColourTest`가 통과한다. 다른 GPU에서도 생기지 않는다고는 말할 수 없다. 테스트 기준(1/255)은 그대로 두었고, 에뮬레이터에서는 이 테스트가 실패한다

## 기록
- 2026-12-26 사전 확인 (저장소 밖 임시 프로젝트, 완료 조건에는 넣지 않음)
  - 라이브러리 조합 빌드 성공: Android 라이브러리 + iOS 프레임워크 4종, 첫 빌드 8분 21초(내려받기 포함)
  - 필터 본문 6종을 Metal에서 실행: 계산값 대비 최대 차이 원본·반전·비네트·포스터 0, 흑백·세피아 1 (/255). Mac GPU 결과이며 iPhone은 B3에서 확인
  - iPhone 14 Pro 페어링, 개발자 모드, Xcode 개발용 지원 파일 준비 확인. 서명·설치는 B2에서 확인
- 2026-12-26 iPhone 14 Pro 릴리스 빌드에서 원본 29.98~30.01fps, 반전 29.97~30.01fps. 나머지 4종은 C4에서 측정
