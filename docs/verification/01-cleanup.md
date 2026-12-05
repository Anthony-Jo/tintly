# 검증문서 01: 이름 변경과 저장소 정리

작업지시서: [docs/work-orders/01-cleanup.md](../work-orders/01-cleanup.md)
상태 표기: ✅ 확인 · ⏳ 대기 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 회사 이름이 코드·리소스에 남지 않음 | `git grep -n -i retrica` → README 출발점 한 줄, docs/만 허용 | ⏳ |
| 2 | 디버그 빌드 성공 | `./gradlew assembleDebug` | ⏳ |
| 3 | 실기기 동작 | 권한 → 프리뷰 → 필터 6종 전환 → 전·후면 전환 → FPS 표시, 재실행 시 마지막 필터·카메라 복원 | ⏳ |
| 4 | 별개 앱으로 설치 | `adb shell pm list packages | grep tintly` | ⏳ |
| 5 | 출발점 태그 | `git ls-remote --tags origin v0-assignment` → 38a6534 | ⏳ |
| 6 | local.properties 미추적 | `git ls-files local.properties` 결과 없음 | ⏳ |
| 7 | 변경 전후 스크린샷 | docs/images/ 에 before/after 1장씩 | ⏳ |

## 기록
- (검증 중 발견한 문제와 판단을 날짜와 함께 적는다)
