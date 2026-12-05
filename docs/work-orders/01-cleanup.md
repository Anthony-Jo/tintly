# 작업지시서 01: 이름 변경과 저장소 정리 (2026-12-05)

> 앱 이름: **Tintly** (2026-12-05 skjo 확정).
> 이 문서와 검증문서는 저장소 `docs/work-orders/01-cleanup.md`, `docs/verification/01-cleanup.md` 로 함께 커밋한다.

## 목적
채용 과제 저장소(Anthony-Jo/skjo.retrica)를 개인 프로젝트로 전환하기 위한 바닥 정리. 기능은 바꾸지 않는다.
이후 단계(Compose 전환 → KMP + iOS)가 올라설 수 있게 이름·패키지·빌드 도구를 정리한다.

## 현재 상태 (확인 완료)
- 커밋 2026-02-19~23, 마지막 커밋 38a6534
- 패키지·applicationId: `com.example.skjo.retrica`
- "retrica" 문자열이 있는 파일 20개 (Gradle 2, Manifest, Kotlin 15, strings.xml, themes.xml, README)
- AGP 8.3.1, Kotlin 1.9.22, Gradle 8.5, Hilt 2.50(kapt), compileSdk·targetSdk 34, jvmTarget 1.8
- `.gitignore` 없음, `local.properties` 커밋되어 있음

## 할 일
1. **출발점 보존**: 38a6534에 태그 `v0-assignment` 생성·푸시 (before/after 비교 근거)
2. **저장소 이름 변경**: `skjo.retrica` → `tintly` (GitHub rename, 기존 URL은 자동 리다이렉트). skjo가 직접 또는 승인 후 진행
3. **패키지 변경**: `com.example.skjo.retrica` → `io.github.anthonyjo.tintly`
   - namespace, applicationId, 디렉터리 이동, 모든 `package`/`import`
   - 테마 이름 `Theme.Retrica*` 등 리소스 이름도 변경
4. **문구 변경**: `app_name` 등 strings.xml에서 레트리카 제거. 앱 아이콘은 기본 아이콘 유지(회사 자산 아님 확인)
5. **저장소 위생**: 표준 Android `.gitignore` 추가, `local.properties` 를 추적에서 제거(`git rm --cached`)
6. **빌드 도구 최신화** (작업 시점의 최신 안정 버전을 공식 문서로 확인 후 적용)
   - Gradle·AGP·Kotlin 2.x, compileSdk·targetSdk 최신, jvmTarget 17
   - Version Catalog(`gradle/libs.versions.toml`) 도입
   - Hilt를 kapt → KSP로 전환
   - CameraX 최신 안정 버전
   - 이유: 다음 단계 Compose(Kotlin 2.x Compose 컴파일러 플러그인)와 KMP의 전제 조건
7. **README 재작성** (한/EN)
   - 첫 줄: "2026-02 채용 과제(3일)에서 출발한 개인 프로젝트" 한 줄. 회사 이름은 이 한 줄에만
   - 기존 제출 문서의 기술 선택 이유·데이터 흐름도·성능 최적화는 "출발점(v0-assignment)" 절로 옮김
   - 로드맵: 1 정리 → 2 Compose·필터 엔진 모듈·촬영 저장·테스트 → 3 KMP + iOS → 4 (선택) Ktor
   - Confluence 링크 제거
   - "AI 협업 방식" 절: 작업지시서 → 검증문서 → 구현 순서, docs/ 링크

## 하지 않을 것
- 기능·UI 변경, Compose 도입 (2단계)
- 히스토리 재작성(force push)

## 완료 조건 (검증문서에서 하나씩 확인)
- [ ] `git grep -i retrica` 결과가 README의 출발점 한 줄과 태그 설명뿐
- [ ] `./gradlew assembleDebug` 성공, 경고 중 새로 생긴 것 없음
- [ ] 실기기(Z Flip5 등)에서 실행: 권한 → 프리뷰 → 필터 6종 전환 → 전·후면 전환 → FPS 표시 정상, 마지막 필터·카메라 복원 정상
- [ ] 기존 설치본과 별개 앱으로 설치됨(applicationId 변경 확인)
- [ ] `v0-assignment` 태그가 원격에 있음
- [ ] `local.properties` 가 저장소에 없음
- [ ] 변경 전후 스크린샷 1장씩 docs/에 첨부
