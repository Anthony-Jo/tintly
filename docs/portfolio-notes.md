# 포트폴리오 노트

이력서·포트폴리오에 옮길 내용을 PR마다 하나씩 적는다. 최신 항목이 위에 온다. 아직 끝나지 않은 일은 "계획"으로만 쓴다.

## PR #8 · iOS 촬영·저장 (2026-12)
- 사용자에게 보이는 변화: iOS에서 필터가 적용된 사진을 찍어 사진 앱에 저장. 빠르게 저장될 때 화면이 뿌옇게 남던 버그 수정(Android 포함)
- 기술 포인트:
  - 미리보기와 같은 Metal 셰이더로 카메라 원본 해상도(1440×1920) 프레임을 다시 그려 저장
  - 사진 보관함은 읽지 않고 추가 권한만 요청
- 수치: iPhone 14 Pro 측정 예정
- 스크린샷: docs/images/ios-saved.jpg, docs/images/ios-vignette.jpg (시뮬레이터)
- 이력서 반영: 필요 (iPhone 확인 후)

## PR #7 · iOS 미리보기와 Metal 필터 (2026-12)
- 사용자에게 보이는 변화: 같은 화면과 필터 6종을 쓰는 iOS 앱이 생김. iPhone 14 Pro에서 미리보기·필터·카메라 전환을 확인했고 사진 저장은 계획
- 기술 포인트:
  - 필터 셰이더 본문 하나를 OpenGL ES와 Metal 양쪽에서 컴파일해, 필터를 한 번만 정의
  - 공통 기준값과 GPU 결과를 픽셀 단위로 비교하는 테스트를 두 플랫폼에 추가
- 수치: iPhone 14 Pro와 Galaxy A32에서 필터 6종 모두 기준값과 최대 1/255 차이. iPhone 원본 필터 30fps. Android·JVM 테스트 56개, iOS 시뮬레이터 44개 + Metal 2개
- 스크린샷: 없음 (05-C에서 추가)
- 이력서 반영: 필요

## PR #6 · 공유 모듈로 옮기기: KMP + Compose Multiplatform (2026-12)
- 사용자에게 보이는 변화: 없음 (Android 동작 그대로)
- 기술 포인트:
  - 화면·상태·설정 저장을 Kotlin Multiplatform 공통 모듈로 옮기고, 카메라와 GPU 렌더링만 플랫폼별 인터페이스 뒤로 분리
  - Android 전용 Hilt를 Koin으로 교체하고, 의존성 연결을 확인하는 테스트로 컴파일 시점 검사를 보완
- 수치: Android·JVM 테스트 52개, 같은 공통 코드로 iOS 시뮬레이터 테스트 40개 통과. Android 9~17 실기기 3종(Galaxy A8·A32·A34)에서 동작 확인, A32·A8에서 전환 전후 속도 차이 없음
- 스크린샷: 없음
- 이력서 반영: 필요 (iOS 앱은 아직 계획)

## PR #5 · 3단계(KMP + iOS) 작업지시서와 검증문서 (2026-12)
- 사용자에게 보이는 변화: 없음 (문서만)
- 기술 포인트: 계획 단계. 공유 모듈 구조, Metal 필터, 두 플랫폼 색 비교 기준을 정함
- 수치: 없음
- 스크린샷: 없음
- 이력서 반영: 불필요

## PR #4 · 필터 버튼 이미지와 앱 아이콘 변경 (2026-12)
- 사용자에게 보이는 변화: 필터 버튼이 같은 사진에 각 필터를 적용한 모습으로 보이고, 새 앱 아이콘이 적용됨
- 기술 포인트: 전용 EGL 컨텍스트에서 필터 6종을 아틀라스 한 장에 그리고 한 번에 읽어, 미리보기 렌더링에 영향 없이 실제 셰이더와 같은 버튼 이미지를 생성
- 수치: 테스트 50개, 필터 6종 모두 29.9fps, 평균 프레임 33.4~33.5ms (Galaxy Z Flip5)
- 스크린샷: docs/images/buttons-none.jpg, buttons-grayscale.jpg, buttons-sepia.jpg, buttons-invert.jpg, buttons-vignette.jpg, buttons-posterize.jpg
- 이력서 반영: 필요

## PR #3 · 필터 썸네일을 실시간 미리보기로 (2026-12)
- 사용자에게 보이는 변화: 필터 줄에서 지금 카메라 장면에 각 필터를 적용한 모습을 바로 비교 (PR #4에서 고정 사진 방식으로 바뀜)
- 기술 포인트: 동기 `glReadPixels`가 GL 스레드를 8~15ms 막던 문제를 픽셀 버퍼(PBO)와 펜스를 쓴 비동기 읽기로 바꿔 썸네일 1회 비용을 평균 1.39ms로 줄임
- 수치: 테스트 50개, 필터별 29.7~30.0fps (썸네일 추가 전 29.8~29.9fps)
- 스크린샷: docs/images/thumbs-none.jpg 외 5장
- 이력서 반영: 필요 (기능은 PR #4에서 교체됐으므로 성능 개선 사례로만)

## PR #2 · Compose 전환, 필터 엔진 분리, 촬영·저장 (2026-12)
- 사용자에게 보이는 변화: 필터가 적용된 사진을 촬영해 갤러리에 저장. 마지막 필터·카메라 복원
- 기술 포인트:
  - XML·RecyclerView UI를 Jetpack Compose 단일 Activity로 전환하고 상태를 하나의 StateFlow로 통합
  - 필터 정의를 Android 의존이 없는 순수 Kotlin 모듈로 분리하고, 셰이더 출력이 바뀌지 않았음을 테스트로 고정
- 수치: 테스트 38개, 필터 6종 모두 29.8~29.9fps, 프레임당 렌더 약 1ms (Galaxy Z Flip5)
- 스크린샷: docs/images/stage2-saved.jpg, docs/images/stage2-capture-sepia.jpg
- 이력서 반영: 필요

## PR #1 · Tintly로 이름 변경과 저장소 정리 (2026-12)
- 사용자에게 보이는 변화: 앱 이름이 Tintly로 바뀜. 기능 변화 없음
- 기술 포인트: AGP 9·Kotlin 2.4·Version Catalog로 빌드 도구를 최신화하고 Hilt를 kapt에서 KSP로 전환
- 수치: 29~30fps 유지 (Galaxy Z Flip5)
- 스크린샷: docs/images/after-stage1.png
- 이력서 반영: 불필요
