# 검증문서 03: 필터 썸네일 실시간 미리보기

작업지시서: [docs/work-orders/03-live-thumbnails.md](../work-orders/03-live-thumbnails.md)

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 빌드·테스트 | `./gradlew assembleDebug test`, 경고 0건 | ✅ 2026-12-06 `clean assembleDebug test` 성공, 테스트 50개(`:filter-core` 27, `:app` 23) 통과, 경고 0건 |
| 2 | 실시간 썸네일 | 실기기에서 6개 썸네일이 장면·필터를 반영, 장면 변경 시 갱신 | ⏳ |
| 3 | 성능 | 필터별 FPS 표 (2단계 29.8~29.9fps 대비) | ⏳ |
| 4 | 갱신 중지 | 홈으로 나갔을 때 썸네일 렌더 로그 멈춤 | ⏳ |
| 5 | 기본 아이콘 제거 | `git grep ic_launcher` → 런처 아이콘 정의만 | ✅ 매니페스트 아이콘, `mipmap-anydpi-v26` 정의, 배경 색, 스플래시 아이콘만 남음. `FilterType`·`:filter-core` 참조 없음 |
| 6 | README 스크린샷 | 새 썸네일 노출, 개인정보 없음, 540px·EXIF 제거 | ⏳ |

## 기록
- 2026-12-05 22:36 KST 중간 정리 (02:00 재개)
  - 완료: `:filter-core` `ThumbnailConfig`(750ms, 160px)·`ThumbnailScheduler`·필터별 자리 표시 색, 렌더러 오프스크린 아틀라스(960×160, FBO 1개), 필터 줄 원형 썸네일·자리 표시, 백그라운드·필터 줄 화면 밖에서 갱신 중지(`TintlyThumbs` 로그), 테스트 50개 통과(`:filter-core` 27, `:app` 23), 경고 0건
  - 실기기(Z Flip5, 키보드 장면): 6개 썸네일이 장면을 각 필터로 보여주고 위아래 방향 정상
  - 1차 측정(동기 `glReadPixels`): 썸네일 1회 8~15ms를 GL 스레드에서 기다려 29.1~30.1fps, p95 41~44ms. 2단계(29.8~29.9fps, p95 40.4~41.4ms)보다 약간 나빠짐
  - 수정: ES 3 `GL_PIXEL_PACK_BUFFER` + 펜스로 비동기 읽기, 비트맵 만들기는 별도 스레드. GL 스레드 비용 썸네일 1회당 약 0.5~2ms
  - 2차 측정(필터마다 5초 창 3개): 29.5~30.1fps, 평균 33.2~33.9ms, p95 40.0~44.3ms. 장면·조명이 2단계 측정 때와 달라 같은 조건의 2단계 빌드(main) 기준값이 필요
  - 남은 일: main 빌드로 같은 장면 기준 측정 → FPS 표, 홈 전환 시 로그 멈춤 확인, README 스크린샷 교체(540px, 상단 흐림, 메타데이터 없음), 이 문서 표 채우기, PR 생성(병합은 저장소 주인 확인 후)
- 2026-12-06 02:30 KST 재개
  - `clean assembleDebug test` 다시 실행: 성공, 테스트 50개 통과, 경고 0건 → 1번 완료
  - `git grep ic_launcher`: 매니페스트·`mipmap-anydpi-v26`·배경 색·스플래시 아이콘만 남음 → 5번 완료
  - 비교용 2단계 빌드: `origin/main`(`dc9876d`) APK를 별도 작업 폴더에서 빌드해 둠. 로컬 `main`은 `origin/main`보다 뒤처져 있어 기준으로 쓰지 않음
  - 실기기가 잠겨 있어(02:00~02:30 KST 확인) 3·4·6번은 보류: 같은 장면에서 main ↔ 현재 FPS 표, 홈 전환 시 `TintlyThumbs` 로그 멈춤, README 스크린샷 교체
