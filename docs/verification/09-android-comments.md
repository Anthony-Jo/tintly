# 검증문서 09: Android·공통 코드 설명 주석

작업지시서: [docs/work-orders/09-android-comments.md](../work-orders/09-android-comments.md)

상태: ⏳ 확인 전 · ✅ 통과 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 추가만 함 | `git diff --numstat origin/main`에서 코드·설정 파일의 삭제 줄 수가 0 | ✅ 2026-12-27 16개 파일에 50줄 추가, 삭제 0줄 |
| 2 | 주석 외 차이 없음 | 문자열을 구분하면서 주석을 뺀 뒤 main과 비교. `AndroidManifest.xml`은 XML 내용으로 비교 | ✅ 2026-12-27 16개 파일 모두 같음. 셰이더 문자열도 그대로 |
| 3 | Android·공통 빌드·테스트 | Mac에서 `./gradlew :app:assembleDebug :filter-core:allTests :shared:allTests` | ⏳ |
| 4 | iOS 빌드·테스트 | 공통 코드가 바뀌므로 Mac에서 `xcodebuild test`(시뮬레이터) | ⏳ |

실행되는 코드가 같으므로 실기기 확인과 성능 측정은 다시 하지 않는다.
