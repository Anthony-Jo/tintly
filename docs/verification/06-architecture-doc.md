# 검증문서 06: 아키텍처·디자인 패턴 문서

작업지시서: [docs/work-orders/06-architecture-doc.md](../work-orders/06-architecture-doc.md)

상태: ⏳ 확인 전 · ✅ 통과 · ❌ 실패

| # | 확인 항목 | 방법 | 결과 |
| --- | --- | --- | --- |
| 1 | 이름이 코드와 일치 | `docs/architecture.md`의 백틱 안 이름을 뽑아 Kotlin·Swift·Gradle 소스에서 검색 | ✅ 2026-12-27 백틱 안의 클래스·함수·모듈·파일 이름이 모두 소스에 있음 (기준 커밋 해시 제외) |
| 2 | 의존 방향 | Gradle 파일의 `project(...)` 의존성, `commonMain`의 import, Swift의 `import Shared` 확인 | ✅ 2026-12-27 `:app` → `:shared` → `:filter-core`, `commonMain`에 `android.`·`java.`·`javax.`·`platform.` import 없음. Swift 파일은 `Shared`만 참조하고, Kotlin 인터페이스 `IosGraphics`·`IosCameraEngine`을 구현함 |
| 3 | 흐름·스레드 | 필터 선택과 촬영·저장 경로를 화면에서 저장까지 코드로 따라가며 대조 | ✅ 2026-12-27 두 흐름을 Android·iOS 양쪽 코드로 따라가며 대조. 코드를 읽어 확인한 것이고 기기에서 새로 실행하지는 않음 |
| 4 | 수치 | 문서의 측정값이 검증문서 05의 값과 같은지 대조 | ✅ 2026-12-27 iPhone 약 30fps, 렌더 CPU 0.22~0.28ms, 색 차이 최대 1/255가 검증문서 05의 표와 같음 |
| 5 | 개선 계획 | 3가지가 가리키는 코드가 실제로 있는지, "계획·측정 전"으로 표시했는지 확인 | ✅ 2026-12-27 픽셀 복사(`CameraEngine`·`FilterRenderer`·`IosCameraPreview`·`CapturedFrame`), 셰이더 컴파일(`FilterRenderer.init`), 6번 디코딩(`MetalThumbnailSource` → `renderSquare`) 확인. 구현·측정 전이라고 표시 |
| 6 | 다이어그램 | Mermaid로 그려 문법 오류가 없고 글자가 읽히는지 확인 | ✅ 2026-12-27 Mermaid로 3개 모두 오류 없이 그려짐, 글자 겹침 없음. GitHub 화면은 PR에서 확인 |
| 7 | 링크 | 바뀐 문서의 상대 링크 대상 파일과 제목 앵커가 있는지 확인 | ✅ 2026-12-27 바뀐 문서 6개의 상대 링크와 앵커가 모두 있음 |
| 8 | 함께 고친 문서 | README 한/EN 요약과 링크, 출발점 문서 안내, 포트폴리오 노트 | ✅ 2026-12-27 README 한/EN, 출발점 문서 안내 한 줄, 포트폴리오 노트 반영 |
| 9 | 코드 변경 없음 | `git diff --stat main`에 `.md` 파일만 있음 | ✅ 2026-12-27 `.md` 파일만 바뀜. 그래서 빌드·테스트는 다시 돌리지 않음 |
