# 작업지시서 05: Kotlin Multiplatform 전환과 iOS 앱 (2026-12-26)

> 로드맵 3단계. PR #4 병합 후 main(`93629a7`) 기준. 검증문서: [docs/verification/05-kmp-ios.md](../verification/05-kmp-ios.md)

## 목적
- 필터 정의·상태·화면을 Android와 iOS가 함께 쓰게 하고, 카메라와 GPU 렌더링만 플랫폼별로 둔다.
- 같은 필터가 두 플랫폼에서 같은 색을 내는 것을 테스트로 보인다.
- iPhone에서 미리보기, 필터 6종, 촬영·저장, 설정 복원이 되는 앱을 만든다.

## 결정 (2026-12-26 skjo 확정, 모두 추천안)
| # | 결정 | 확정 | 이유 | 다른 선택 |
| --- | --- | --- | --- | --- |
| 1 | iOS 최소 버전 | **iOS 16** | Xcode 27의 배포 대상은 15부터이고, 다음 Compose Multiplatform(1.14 알파)은 최소를 15로 올린다. 16이면 여유가 있다. 실제 확인은 iOS 27.3 기기 한 대라, 낮은 버전 동작은 보장이 아니라 빌드 설정이다 | 15(더 넓음), 18(좁지만 단순) |
| 2 | 첫 카메라·Metal 범위 | **6종 모두** (원본·흑백으로 먼저 연결) | 기존 필터 본문이 Metal에서 수정 없이 동작하는 것을 확인해, 6종으로 늘리는 추가 비용이 작다 | 1~2종만 먼저 |
| 3 | 의존성 주입 | **Hilt → Koin** | Hilt는 Android 전용이라 공통 코드에서 쓸 수 없다. 주입 대상이 3개(설정·사진 저장·버튼 이미지)라 옮기는 비용이 작고, Kotlin을 2.4.21에 묶는 원인도 사라진다 | Android는 Hilt 유지 + iOS는 직접 생성(두 방식 공존), 라이브러리 없이 양쪽 직접 생성 |

결정이 바뀌면 이 문서를 먼저 고친다.

## 미리 확인한 것 (2026-12-26, 저장소 밖 임시 프로젝트)
- Kotlin 2.4.21 + AGP 9.5.3 + Gradle 9.9.3 + Compose Multiplatform 1.13.0 + Koin 4.2.2 + DataStore 1.3.0 + lifecycle 2.11.0 조합으로 Android 라이브러리와 iOS 프레임워크(기기·시뮬레이터, 디버그·릴리스) 빌드 성공. Xcode 27.3
  - 공식 호환표는 Kotlin 2.4.21을 Xcode 26.4·Gradle 9.7.0까지만 적고 있다. 서명한 앱의 실기기 실행은 아직 확인하지 않았다
  - `KLIB loader: The same 'unique_name=…'` 경고가 5건 나온다. 의존성끼리의 중복이라 원인을 확인하고, 없앨 수 없으면 검증문서에 예외로 적는다
- 필터 6종의 GLSL 본문을 Metal 셰이더 안에 그대로 넣고(`vec3`→`float3` 같은 형 별칭만 추가) Mac GPU에서 64×64 이미지로 비교: 계산값과의 채널 차이 최대 1/255
- 시뮬레이터 단위 테스트에서는 `MTLCreateSystemDefaultDevice()`가 null이었다(원인 미확인). Metal 테스트를 어디서 돌릴지 05-B에서 정한다

## 구조
```
:filter-core  KMP (jvm, iosArm64, iosSimulatorArm64)
  FilterSpec · Filters · ShaderSource(GLSL + MSL) · FilterCarousel · FrameStats
:shared       KMP + Compose Multiplatform (android, iosArm64, iosSimulatorArm64)
  commonMain  CameraScreen · FilterPicker · CameraViewModel · SettingsRepository(DataStore) · Koin 모듈 · 문자열
              인터페이스: PhotoSaver, FilterThumbnailSource, 카메라 미리보기 슬롯
  androidMain CameraX + OpenGL ES, MediaStore, 권한   (지금 :app 코드를 옮김)
  iosMain     AVFoundation + Metal, Photos, 권한, MainViewController
:app          Android 앱 (Application, MainActivity, 매니페스트, 아이콘)
iosApp/       Xcode 프로젝트 (SwiftUI 진입점 + shared 프레임워크)
```

## 할 일
PR 세 개로 나눈다. 각 PR은 병합해도 Android 앱이 그대로 동작해야 한다.

### 05-A. 공유 모듈로 옮기기 (Android 동작 변화 없음)
1. `:filter-core`를 KMP로 바꾸고 테스트를 `commonTest`로 옮긴다
2. `:shared`를 만들고 화면·ViewModel·설정 저장을 `commonMain`으로 옮긴다. 문자열(한/EN)과 버튼 사진은 Compose 리소스로
3. Hilt를 Koin으로 바꾸고 Hilt·KSP를 제거한다
4. 기존 설정이 유지되도록 DataStore 파일 위치와 1단계 설정 이전을 그대로 둔다
5. `System.arraycopy`, `java.io.IOException`, `javax.inject` 등 JVM 전용 코드를 공통 코드로 바꾼다

### 05-B. iOS 미리보기와 Metal 필터
1. `iosApp` Xcode 프로젝트: 번들 ID `io.github.anthonyjo.tintly`, 최소 iOS 16, 앱 아이콘(기존 아이콘, 배경 `#16697A`), 카메라 권한 문구(한/EN)
2. `ShaderSource`에 MSL 출력을 추가한다. 필터 본문은 하나만 두고 GLSL·MSL 머리말만 다르게 한다
3. `AVCaptureSession`(BGRA) → `CVMetalTextureCache` → Metal로 화면에 그린다. Android와 같은 3:4 비율, 세로 방향, 전면 카메라 좌우 반전 여부도 Android와 맞춘다
4. 원본·흑백으로 처음부터 끝까지 연결한 뒤 나머지 4종을 켠다
5. 버튼 이미지 6개를 같은 셰이더로 그린다
6. 전·후면 전환, FPS 표시, 권한 거부 화면, 백그라운드에서 카메라 정지
7. 카메라가 없는 시뮬레이터에서는 버튼 사진을 미리보기 입력으로 쓴다

### 05-C. iOS 촬영·저장과 마무리
1. 화면에 그린 결과를 JPEG로 만들어 사진 앱에 저장한다. 권한은 "사진 추가만"
2. 마지막 필터·카메라 복원
3. 필터별 FPS·프레임 시간을 iPhone 14 Pro에서 Android와 같은 방식(5초 창 3개)으로 측정한다
4. README(한/EN): 로드맵 3단계, 구조, iOS 스크린샷, iOS 빌드 방법

## 지킬 것
- 저장소는 공개다. Apple ID, 팀 ID, 기기 식별자(UDID), 인증서·프로비저닝 파일을 커밋하지 않는다. 팀 ID는 `.gitignore`에 넣은 로컬 xcconfig에 두고 예시 파일만 커밋한다
- 스크린샷에 개인정보가 보이지 않게 한다
- Kotlin 2.4.21을 유지한다. Hilt를 없앤 뒤의 버전 올리기는 별도 PR로 한다
- PR마다 `docs/portfolio-notes.md`에 항목을 추가한다

## 하지 않을 것
- 새 필터, 필터 색 변경, 동영상, 확대·초점 조절
- App Store·TestFlight 배포, 유료 개발자 계정이 필요한 기능
- Ktor 서버(4단계), CI 구성

## 위험과 대응
| 위험 | 대응 |
| --- | --- |
| 옮기는 중 Android 회귀 | 05-A에 iOS 코드를 섞지 않고, Z Flip5에서 기존 항목을 다시 확인 |
| 비네트의 `smoothstep(outer, inner, d)`는 큰 값이 먼저라 GLSL·MSL 규격에서 결과가 정해져 있지 않음 | Mac GPU에서는 같았다. iPhone에서도 비교하고, 다르면 결과가 같은 식으로 바꾼다 |
| Compose 화면 위에 Metal 뷰를 겹칠 때 터치·겹침 순서 문제 | 05-B의 첫 작업(원본·흑백)에서 바로 확인 |
| 무료 Apple 계정은 설치한 앱의 서명이 짧게 유지됨 | 확인할 때 다시 설치한다. 배포는 이번 범위가 아니다 |

## 완료 조건 (검증문서에서 하나씩 확인)
- [x] Android: 빌드·테스트 성공, 실기기에서 기존 기능과 FPS(29.8~29.9) 유지, 기존 설정 보존 (Z Flip5 대신 Galaxy A32·A8·A34에서 확인. 속도는 A32·A8에서 이전 빌드와 비교)
- [x] `commonMain`에 Android·iOS 전용 import 없음
- [x] iPhone: 미리보기, 필터 6종, 전·후면 전환, 촬영·저장, 권한 거부, 설정 복원 동작
- [x] 같은 입력 이미지에서 Android·iOS 필터 결과의 채널 차이가 2/255 이하 (실기기 4대 기준. Android 에뮬레이터는 포스터의 순백색에서 벗어나며 검증문서에 기록)
- [x] iPhone 필터별 FPS 표 기록, 평균 29fps 이상
- [x] 저장소에 팀 ID·Apple ID·UDID 없음
- [x] README 갱신, 포트폴리오 노트 추가
