# 검증문서 04: 필터 버튼 이미지와 앱 아이콘

작업지시서: [docs/work-orders/04-filter-buttons-icon.md](../work-orders/04-filter-buttons-icon.md)

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 빌드·테스트 | `./gradlew assembleDebug test`, 경고 0건 | ✅ 2026-12-06 `clean` 뒤 `assembleDebug test` 성공, 테스트 50개(`:filter-core` 25, `:app` 25) 통과, 경고 0건 |
| 2 | 필터 버튼 | 실기기에서 6개 버튼이 가을 사진 + 각 필터, 선택 정상 | ✅ 6개 버튼이 같은 사진에 각 필터(원본·흑백·세피아·반전·비네트·포스터)로 보임, 위아래 방향 정상. 첫 화면부터 사진이 보이고(스플래시 직후 프레임), 탭으로 6개 모두 선택·전환, 홈 → 복귀 뒤에도 그대로. 아래 "필터 버튼" 참고 |
| 3 | 앱 아이콘 | 홈·앱 목록·스플래시에 새 아이콘 | ✅ 앱 목록과 실행 애니메이션, 스플래시에 청록 배경 + 흰 카메라. 홈 화면에는 Tintly가 배치되어 있지 않아 따로 추가하지 않음(같은 런처 아이콘이 쓰임). 배경색 `#16697A` |
| 4 | 성능 | 필터별 FPS (약 30fps 유지) | ✅ 모든 필터 29.9fps, 평균 프레임 33.4~33.5ms. 아래 "성능" 표 |
| 5 | 라이선스 표기 | README Credits에 Pexels·Flaticon 출처 | ✅ README 끝 "출처 · Credits"(한/EN): "Camera icon by fjstudio – Flaticon" 링크, Vitaly Gariev의 Pexels 사진 링크 |
| 6 | README 스크린샷 | 새 버튼 노출, 개인정보 없음, 540px·EXIF 제거 | ✅ `docs/images/buttons-*.jpg` 6장, 540×1170, EXIF 없음. 아래 "스크린샷" 참고 |

## 구현 요약
- 사진: Pexels "Group of Friends Enjoying Autumn Outdoors"(Vitaly Gariev) 1280×720을 받아 x 355~1075의 720×720 정사각형(친구 넷의 얼굴이 모두 들어오는 범위)으로 자르고 256px JPEG로 저장, 메타데이터 없음(`app/src/main/res/drawable-nodpi/filter_sample_photo.jpg`, 약 17KB). 원본은 저장소에 넣지 않음. 사진이 16:9라 정사각형 안에 넷을 다 넣으면 양끝 두 사람은 얼굴 일부만 들어오고, 원형 버튼에서는 가운데 두 사람이 주로 보인다
- 처음 정한 Pexels 눈밭 사진(6617704)은 저장소 주인 결정으로 바꿨고, 커밋·푸시된 적 없음
- 버튼 이미지: `SamplePhotoThumbnailSource`가 앱 시작 때(ViewModel 생성 시 한 번) 사진을 디코드해 `SampleThumbnailRenderer`에 넘긴다. 이 렌더러는 자기 전용 EGL 컨텍스트(1×1 pbuffer)를 잠깐 만들어 사진을 `GL_TEXTURE_2D`로 올리고, 필터 6종을 192px 칸 6개짜리 아틀라스에 그린 뒤 `glReadPixels` 한 번으로 읽어 `ThumbnailAtlas.split`으로 나눈다. 미리보기 GL 스레드는 건드리지 않는다
- 셰이더: `ShaderSource.fragment(spec, input = IMAGE)`는 카메라용과 같은 필터 본문에 `sampler2D`만 다르다(테스트로 확인). 카메라용 텍스트는 1단계 그대로
- 제거: 03의 실시간 썸네일(카메라 프레임 아틀라스, PBO 비동기 읽기, 주기 갱신, 홈·피커 가시성에 따른 중지), `ThumbnailScheduler`와 테스트. `FilterRenderer`·`CameraPreview`·`TintlyApp`은 2단계(`dc9876d`)로 되돌리고, 셰이더 컴파일만 `GlPrograms`로 분리
- 실패 시: 렌더링이 실패하면 버튼은 단색 자리 표시를 유지하고 나머지 화면은 그대로(ViewModel 테스트)
- 테스트: `ThumbnailAtlasTest`(6칸 크기·위치, 칸별 픽셀 분리, 잘못된 입력), `FiltersTest`(이미지용 셰이더 = 같은 본문 + `sampler2D`), `SamplePhotoTest`(리소스가 256×256, 40KB 미만), `CameraViewModelTest`(시작 때 한 번만 로드, 6개 상태 반영, 실패 시 빈 상태)

## 앱 아이콘
- Flaticon "Camera"(fjstudio) PNG 512를 흰색 글리프로 바꿔 사용
- 배경색: 진한 청록 `#16697A`. 앱 화면이 검정·흰색 위주라 검정 배경이면 다크 홈 화면에서 묻히고, 필터 앱의 "색" 느낌을 주면서 흰 글리프 대비가 충분한 색으로 골랐다
- adaptive icon: 108dp 전경 PNG(mdpi~xxxhdpi), 글리프 48dp로 66dp 안전 영역 안. `monochrome` 레이어도 같은 글리프(Android 13 테마 아이콘)
- legacy(API 25 이하): `mipmap-*/ic_launcher.webp`(둥근 사각형), `ic_launcher_round.webp`(원), Play 스토어용 512px PNG
- 스플래시: `Theme.SplashScreen.IconBackground`, 같은 전경 + `windowSplashScreenIconBackgroundColor` 청록, 배경은 앱의 검정

## 성능
- 방법: 03과 같은 방식. `TintlyPerf` 5초 창, 필터마다 탭 후 1초 기다렸다가 16초 수집(5초 창 3개), 후면 카메라, 미리보기 1080×1440, 실내 조명, 충전 중, 키보드 장면 고정, 화면 켜짐 유지(`svc power stayon true`, 끝나고 `false`로 되돌림, `mStayOn=false` 확인)
- 빌드: `ui-filter-buttons-icon`(`b1bdd27`과 같은 코드)

| 필터 | FPS | 평균 프레임 ms | p95 ms | 렌더 CPU ms |
| --- | --- | --- | --- | --- |
| None | 29.9 | 33.4 | 39.6~40.1 | 1.09 |
| Grayscale | 29.9 | 33.5 | 40.4~42.5 | 1.07 |
| Sepia | 29.9 | 33.5 | 39.2~40.5 | 1.05 |
| Invert | 29.9 | 33.4 | 40.5~40.6 | 1.09 |
| Vignette | 29.9 | 33.4 | 40.1~41.1 | 1.08 |
| Posterize | 29.9 | 33.4 | 40.6~41.6 | 1.11 |

- 2단계(29.8~29.9fps)·03(29.7~30.0fps)과 같은 수준. 버튼 이미지는 시작 때 한 번만 그리므로 프레임마다 드는 추가 작업이 없다

## 필터 버튼
- 첫 실행 화면과 버튼 줄을 원본 해상도로 확대해 확인: 원본은 사진 그대로, 흑백·세피아·반전은 뚜렷하게 다르고, 비네트는 가장자리가 어둡고, 포스터는 색 단계가 줄어든 모습(작은 원에서는 차이가 작음)
- 실행 직후 스플래시 다음 첫 프레임에 이미 버튼 사진이 보였다. 홈 → 복귀 뒤에도 버튼과 FPS(29.9) 정상

## 스크린샷
- 장면: 03과 같은 키보드 장면(이번에는 키보드 모서리와 책상이 함께 보임)
- 처리: 상태 표시줄(위 100px)·내비게이션 바(y 2440 아래)를 잘라내고, 미리보기 위쪽 띠(y 100~420)를 가우시안 블러, FPS·필터 표시는 uiautomator 좌표대로 원래 픽셀을 다시 얹음. 너비 540px(540×1170), Pillow로 JPEG 새로 저장
- 확인: 6장 모두 눈으로 확인. 읽을 수 있는 화면·글자(키캡 제외)·방 없음, 필터 표시 잘림 없음. 버튼 속 인물은 라이선스를 확인한 Pexels 사진. EXIF 없음(JFIF 헤더만)
- 03의 `thumbs-*.jpg`는 03 검증문서 기록용으로 남겨 둠(README에서는 더 쓰지 않음)

## 기록
- 2026-12-06
  - 자산 다운로드: Pexels 사진, Flaticon PNG 512 모두 로그인 없이 받음
  - 커밋: 아이콘(`aa61996`) → 버튼 이미지(`b1bdd27`) → 작업지시서 사진 변경·README Credits(`f55c250`) → 이 문서·README 스크린샷
  - 실기기 처음에 잠겨 있어 잠금 해제를 한 번 요청, 해제 뒤 2~4번·6번 확인
