# 검증문서 02: Compose 전환, 필터 엔진 분리, 촬영·저장, 테스트

작업지시서: [docs/work-orders/02-compose-engine.md](../work-orders/02-compose-engine.md)
상태 표기: ✅ 확인 · ⏳ 대기 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 빌드·테스트 | `./gradlew assembleDebug test`, 경고 0건 | ⏳ |
| 2 | `:filter-core` 순수 Kotlin | `grep -r "import android" filter-core/` 결과 없음 | ⏳ |
| 3 | 회귀 없음 | 실기기: 권한 → 프리뷰 → 필터 6종 → 전·후면 → FPS → 재실행 복원 | ⏳ |
| 4 | 촬영·저장 | 필터 2종 이상으로 촬영 → 갤러리 Pictures/Tintly 에 필터 적용 상태로 저장 | ⏳ |
| 5 | 성능 | 필터별 평균 FPS·프레임 시간 표 (1단계 29~30fps 대비) | ⏳ |
| 6 | 촬영 방식 비교 | readPixels vs ImageCapture+오프스크린 셰이더, 선택 이유 | ⏳ |
| 7 | README 스크린샷 | 무난한 장면, 방·화면 노출 없음, EXIF 제거 | ⏳ |

## 기록
