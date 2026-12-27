# 작업지시서 08: iOS 코드 설명 주석 (2026-12-27)

> PR #14 병합 후 main(`e8a97c9`) 기준. 검증문서: [docs/verification/08-ios-comments.md](../verification/08-ios-comments.md)

## 목적
- iOS가 익숙하지 않은 Android 개발자가 iOS 쪽 코드를 읽고 이해할 수 있게 한다.
- 앱의 동작은 바꾸지 않는다.

## 할 일
1. Swift 앱(`iosApp/iosApp`)과 테스트(`iosApp/iosAppTests`)에 한국어 주석
   - `TintlyApp.swift` 맨 위에 읽는 순서, Kotlin과 다른 문법, 메모리 관리 설명
   - 클래스와 주요 함수마다 Android에서 대응하는 개념(CameraX, GLSurfaceView, OpenGL ES 등)
2. `shared/src/iosMain`의 Kotlin/Native 코드: 애플 API와 Swift 연결 설명
3. Metal 셰이더: `MetalShaderSource.kt`의 문서 주석에 GLSL과의 대응
4. 설정: `Info.plist`, `Config.xcconfig`, `InfoPlist.strings`, `shared/build.gradle.kts`의 iOS 부분

## 지킬 것
- 줄을 추가하기만 한다. 기존 코드와 영어 주석은 고치거나 지우지 않는다
- 셰이더 문자열 안에는 주석을 넣지 않는다 (앱이 컴파일하는 소스가 달라지므로)
- `project.pbxproj`는 Xcode가 저장할 때 주석을 지우므로 건드리지 않고, 요약을 `Config.xcconfig`에 적는다

## 완료 조건 (검증문서에서 하나씩 확인)
- [x] 기존 줄의 삭제·수정이 0건
- [x] 주석을 뺀 내용이 main과 같음
- [x] iOS 앱 빌드와 테스트 통과
- [x] 공통·Android 빌드와 테스트 통과
