# 작업지시서 09: Android·공통 코드 설명 주석 (2026-12-27)

> PR #15 병합 후 main(`9b3a313`) 기준. 검증문서: [docs/verification/09-android-comments.md](../verification/09-android-comments.md)

## 목적
- 코드만 봐서는 이유를 알기 어려운 곳에 짧은 한국어 주석을 단다. 앱의 동작은 바꾸지 않는다.
- 읽는 사람이 Kotlin에 익숙하므로 [작업지시서 08](08-ios-comments.md)의 iOS만큼 자세히 쓰지 않는다.

## 할 일
1. `androidMain`: OpenGL ES·EGL·PBO, SurfaceTexture와 CameraX 연결, GL 스레드, 일시정지 순서
2. `commonMain`: 플랫폼 경계, Koin 연결, 상태를 바꾸는 순서
3. `:filter-core`: 필터 계산식의 의미, OES 텍스처와 GLSL의 제약
4. `AndroidManifest.xml`: OpenGL ES 3.0이 필요한 이유

## 지킬 것
- 줄을 추가하기만 한다. 기존 코드와 영어 주석은 고치거나 지우지 않는다
- 셰이더 문자열 안에는 주석을 넣지 않는다
- Kotlin 문법, 이름만 봐도 아는 코드, 이미 영어 주석에 있는 내용은 설명하지 않는다

## 완료 조건 (검증문서에서 하나씩 확인)
- [x] 기존 줄의 삭제·수정이 0건
- [x] 주석을 뺀 내용이 main과 같음
- [x] Android·iOS 빌드와 테스트 통과
