# 작업지시서 02: Compose 전환, 필터 엔진 분리, 촬영·저장, 테스트 (2026-12-05)

> 저장소 Anthony-Jo/tintly · 1단계(PR #1) 병합 후 main 기준. 저장소에는 `docs/work-orders/02-compose-engine.md`, `docs/verification/02-compose-engine.md`로 커밋한다.

## 목적
- Android 앱을 Compose 기반으로 바꾸고, 필터 정의를 플랫폼과 무관한 모듈로 분리한다.
- 3단계(KMP + iOS)에서 필터 정의·상태를 그대로 공유 모듈로 옮길 수 있게 경계를 미리 긋는다.
- 실제 쓸 수 있는 카메라 앱이 되도록 촬영·저장을 넣고, 성능을 수치로 남긴다.

## 할 일
1. **모듈 분리**
   - `:filter-core` (순수 Kotlin, Android 의존 없음): `FilterSpec`(id, 이름 키, 셰이더 소스 또는 파라미터), 필터 목록, 파라미터 범위 검증
   - `:app`: UI와 CameraX, GL 렌더러
   - 기준: `:filter-core`는 3단계에서 `commonMain`으로 그대로 옮길 수 있어야 함
2. **UI를 Compose로 전환**
   - MainActivity·SplashActivity → 단일 Activity + Compose 화면. 스플래시는 SplashScreen API
   - 카메라 프리뷰(GLSurfaceView)는 `AndroidView`로 감싼다
   - 필터 선택: `LazyRow` + 스냅(기존 무한 스크롤 동작 유지), 전·후면 전환, FPS 표시
   - ViewBinding·XML 레이아웃·RecyclerView 제거, 1단계 경고(statusBarColor, adapterPosition) 해소
3. **상태 관리**: LiveData → `StateFlow` 하나의 UiState, SharedPreferences → DataStore
4. **촬영·저장**: 셔터 버튼 → 현재 필터가 적용된 사진을 MediaStore(Pictures/Tintly)에 저장, 저장 완료 표시
   - 방식은 구현 전에 비교해 검증문서에 기록: (a) GL 프레임 readPixels (b) ImageCapture 결과에 같은 셰이더를 오프스크린 적용
5. **테스트·측정**
   - 단위 테스트: `:filter-core`(목록·검증), ViewModel(필터 선택·복원·카메라 전환)
   - Compose UI 테스트: 필터 선택 시 표시 이름 변경, 권한 거부 화면
   - 성능: 필터별 평균 프레임 시간·FPS를 실기기에서 측정해 표로 기록(측정 방법도 문서화)

## 하지 않을 것
- KMP·iOS 도입 (3단계), 새 필터 대량 추가, 서버 연동
- 필터 결과(색감) 변경. 셰이더 출력은 1단계와 같아야 한다

## 완료 조건 (검증문서에서 확인)
- [ ] `./gradlew assembleDebug test` 성공, 빌드 경고 0건
- [ ] `:filter-core`에 Android import 없음
- [ ] 실기기: 1단계 검증 3번 항목 모두 그대로 통과 (회귀 없음)
- [ ] 촬영한 사진이 갤러리에 필터 적용 상태로 저장됨 (필터 2종 이상 확인)
- [ ] 필터별 FPS 표가 1단계 수치(29~30fps)보다 나빠지지 않음
- [ ] README 로드맵 2단계 ✅, 스크린샷은 무난한 장면으로 (공개 저장소)
