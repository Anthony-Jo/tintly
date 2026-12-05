# 검증문서 03: 필터 썸네일 실시간 미리보기

작업지시서: [docs/work-orders/03-live-thumbnails.md](../work-orders/03-live-thumbnails.md)

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 빌드·테스트 | `./gradlew assembleDebug test`, 경고 0건 | ⏳ |
| 2 | 실시간 썸네일 | 실기기에서 6개 썸네일이 장면·필터를 반영, 장면 변경 시 갱신 | ⏳ |
| 3 | 성능 | 필터별 FPS 표 (2단계 29.8~29.9fps 대비) | ⏳ |
| 4 | 갱신 중지 | 홈으로 나갔을 때 썸네일 렌더 로그 멈춤 | ⏳ |
| 5 | 기본 아이콘 제거 | `git grep ic_launcher` → 런처 아이콘 정의만 | ⏳ |
| 6 | README 스크린샷 | 새 썸네일 노출, 개인정보 없음, 540px·EXIF 제거 | ⏳ |

## 기록
