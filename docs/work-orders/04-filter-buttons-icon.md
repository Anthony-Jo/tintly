# 작업지시서 04: 필터 버튼 이미지와 앱 아이콘 변경 (2026-12-06)

## 목적
skjo 요청: 하단 필터 버튼을 **정해진 사진(가을 공원의 친구 넷)에 각 필터를 적용한 이미지**로 바꾸고, 앱 아이콘을 새 카메라 아이콘으로 바꾼다.

## 사용 자산과 라이선스 (2026-12-06 확인)
| 용도 | 출처 | 라이선스 | 표기 |
| --- | --- | --- | --- |
| 필터 버튼 사진 | Pexels "Group of Friends Enjoying Autumn Outdoors" by Vitaly Gariev, https://www.pexels.com/photo/group-of-friends-enjoying-autumn-outdoors-36763393/ | Pexels License (무료, 상업 이용 가능, 표기 의무 없음, 사진 자체 재판매·단독 재배포 금지) | README Credits에 표기(권장) |
| 앱 아이콘 | Flaticon "Camera" by fjstudio, https://www.flaticon.com/free-icon/camera_10756618 | Flaticon License (무료, **출처 표기 필수**) | README Credits에 "Camera icon by fjstudio – Flaticon" 필수 |
- 처음 제안된 아이클릭아트 이미지(17251949)는 유료 스톡이라 사용하지 않는다
- 처음 정한 Pexels 눈밭 사진(6617704)은 skjo 결정으로 위 가을 사진으로 바꿨다 (2026-12-06, 저장소에는 넣지 않음)

## 할 일
1. **필터 버튼**
   - 사진을 정사각형(친구 넷이 들어오게 크롭)으로 자르고 작게(예: 256px) `app/src/main/res/drawable-nodpi/` 또는 assets에 둔다. 원본 고해상도 파일은 저장소에 넣지 않는다
   - 앱 시작 시 이 사진을 텍스처로 올려, 기존 필터 셰이더로 6종을 오프스크린에 한 번 그려 캐시 → 버튼 이미지로 사용 (필터 결과가 실제 필터와 정확히 같도록)
   - 03에서 만든 실시간 썸네일 갱신(카메라 프레임 기반, 주기 갱신)은 제거한다. 단색 자리 표시는 첫 렌더 전까지 유지
   - 원형 버튼 + 이름, 선택 테두리는 유지
2. **앱 아이콘**
   - Flaticon 아이콘(PNG 512 또는 SVG)을 받아 adaptive icon(foreground + 배경색)과 legacy mipmap으로 생성. 스플래시 아이콘도 맞춘다
   - 배경색은 앱 톤에 맞게 하나 고르고 검증문서에 기록
3. **README**: Credits 절 추가(한/EN), 갤러리 스크린샷을 새 버튼이 보이게 교체(공개 저장소 개인정보 규칙 유지)
4. **테스트**: 썸네일 갱신 스케줄 테스트는 제거 또는 교체, 정적 썸네일 생성(6종, 크기) 테스트 추가

## 하지 않을 것
- 필터 색감 변경, KMP·iOS (3단계, 보류 중)

## 완료 조건
- [ ] `./gradlew assembleDebug test` 성공, 경고 0건
- [ ] 실기기: 버튼 6개가 가을 사진에 각 필터가 적용된 모습, 선택·전환 정상
- [ ] 홈 화면·앱 목록에 새 아이콘, 스플래시 아이콘 일치
- [ ] FPS가 2단계 수준(약 30fps) 유지
- [ ] README Credits에 두 출처 표기, 스크린샷 교체
