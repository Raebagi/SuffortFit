# 지원핏 API 명세

2026-12-16 · 현재 Spring MVC 컨트롤러 기준. 아래 경로는 서버 루트 기준이며 요청 본문은 별도 설명이 없으면 JSON이다.

## 접속과 세션

| 경로 | 사용 방법 |
|---|---|
| `GET /chat/policy` | 동의 안내 버전 문자열을 읽는다. |
| `POST /chat/sessions` | 예시 본문으로 상담을 만들면 201, 세션 UUID와 해당 경로 전용 `supportfit_chat` 쿠키를 받는다. |
| `DELETE /chat/{id}` | 소유한 상담과 종속 기록을 삭제한다. |
| `POST /api/v1/sessions` | 별도 토큰 방식으로 세션을 만들며 응답에 sessionId와 sessionToken이 포함된다. |
| `GET /api/v1/sessions/{id}` 및 `DELETE /api/v1/sessions/{id}` | 로컬에서 `Authorization: Bearer <sessionToken>`으로 조회·삭제한다. |

```json
{"consent":{"privacyVersion":"local-v1","accepted":true}}
```

웹 화면은 쿠키 방식을 사용한다. 토큰 방식 경로와 내부 검수 경로는 [외부 시연용 게이트웨이](../scripts/public-demo.cjs)에 공개하지 않는다. 세션 생성 → 조회 → 삭제는 다음처럼 시험할 수 있다.

```powershell
$base = 'http://127.0.0.14:18084'
$policy = Invoke-RestMethod "$base/chat/policy"
$body = @{ consent = @{ privacyVersion = $policy; accepted = $true } } | ConvertTo-Json
$id = Invoke-RestMethod "$base/chat/sessions" -Method Post -ContentType application/json -Body $body -SessionVariable demo
try {
    Invoke-RestMethod "$base/chat/$id/profile-summary" -WebSession $demo
    Invoke-RestMethod "$base/chat/$id/official-matches" -WebSession $demo -Method Post -ContentType application/json -Body '{}'
} finally {
    Invoke-RestMethod "$base/chat/$id" -WebSession $demo -Method Delete
}
```

## 상담별 경로

다음 두 표의 각 경로 앞에 `/chat/{id}`를 붙인다. 예를 들어 메시지 조회는 `GET /chat/{id}/messages`다.

| 메서드와 경로 | 요청과 결과 |
|---|---|
| GET /messages | 대화 내역을 조회한다. |
| POST /messages | `{"content":"직업 교육을 받고 싶어요"}`처럼 공백이 아닌 2,000자 이하 문장을 보낸다. 선택지 응답은 respondingTo에 질문 ID를 넣는다. 사용자 항목과 reply를 반환한다. |
| GET /profile-summary | 나이, 지역, 주거, 관심 분야와 만료 시각을 조회한다. |
| GET /age | profileVersion, years, state, ageBasis, ageAsOf, birthYear를 확인한다. |
| PATCH /age | expectedProfileVersion과 birthYear 또는 years·ageBasis·ageAsOf를 보낸다. |
| PATCH /region | expectedProfileVersion, region(ANSAN, OTHER, SKIP)을 보낸다. |
| PATCH /housing | expectedProfileVersion, answer로 거주 형태를 수정한다. |
| PATCH /interests | expectedProfileVersion, interests 배열로 최대 다섯 분야를 지정한다. |
| GET /official-matches | 검수된 공고의 후보와 판단 결과를 조회한다. |
| POST /official-matches | 빈 객체를 보내 현재 조건으로 평가하고 판단 이력을 기록한다. |
| GET /official-review-history | 과거 판정과 근거, 평가 시각, 재확인이 필요한지 나타내는 stale을 반환한다. |
| POST /official-rent-review | birthYear, skipYear, separateHousehold, ownsHome으로 월세 조건을 평가한다. |
| GET 또는 POST /official-rent-review/history | GET은 월세 질문 이력 조회, POST는 revision·field·value로 답변을 갱신한다. |
| GET /official-rent-review/snapshots | 월세 판단 이력을 조회한다. |
| PUT /interview-review/{field} | answer(YES, NO, UNKNOWN)와 revision으로 면접복장 질문에 답한다. |

추천 응답의 state는 RESULTS, NO_MATCH, NO_DATA 중 하나다. candidates의 notice.versionId로 상세를 열고, reasons의 각 문장에 대응하는 evidenceOrdinals 값을 상세 문단 번호와 비교한다. 번호가 없는 안내는 공식 원문에서 확인한다.

## 신청 준비

| 메서드와 경로 | 요청과 결과 |
|---|---|
| GET /prepared-notices | 준비 중인 공고와 제출·취소 기록, 서류·단계 진행률을 확인한다. |
| GET /versions/{version}/documents 또는 /versions/{version}/steps | 검수된 서류와 단계의 체크 상태를 조회한다. |
| PUT /versions/{version}/documents/{document} 또는 /versions/{version}/steps/{step} | prepared와 해당 항목의 revision으로 수정한다. |
| GET 또는 PUT /versions/{version}/submission | status와 revision을 조회하거나 변경한다. 초기 상태는 PREPARING, revision은 0이다. |
| GET /candidate-documents 및 GET /candidate-documents/{board}/{number} | 수집 후보의 준비 기록 목록 또는 특정 공고 항목을 조회한다. |
| PUT /candidate-documents | board, number, revision(본문 확인 시각), position, done으로 후보 서류를 체크한다. |
| GET /checklist 및 PUT /checklist/{item} | program 쿼리로 전용 체크리스트를 선택한다. 변경 시 done과 expectedVersion을 보낸다. /sample-checklist도 같은 동작을 지원한다. |

준비 상태는 PREPARING에서 SUBMITTED_BY_USER 또는 CANCELLED로 바꿀 수 있다. 제출 취소나 준비 재개는 PREPARING으로 돌아온다. 기관에 서류를 전송하지 않는다.

## 공고 조회와 검수

- `GET /api/v1/official-notices`로 목록을 조회하고 `GET /api/v1/official-notices/versions/{versionId}`에서 근거 문단, 서류, 단계, 기관 URL을 읽는다.
- `GET /api/v1/ansan-notices`는 query(최대 80자), board, page(1부터), candidatesOnly를 받는다. `GET /api/v1/ansan-notices/coverage`는 수집 범위를 제공한다.
- `GET /gov24.json`과 `GET /support-catalog.json`은 정적 자료다. 브라우저가 공공데이터포털 인증키를 전달하지 않는다.
- 내부 검수는 `X-Review-Key`와 함께 `GET /internal/discovery-candidates?state=...`로 목록을 읽고, 같은 경로의 PUT으로 검토 상태를 변경한다. `POST /internal/discovery-candidates/publish`로 검수한 공고를 게시한다.

## 오류와 재시도

- 웹 화면은 메시지 전송 시 UUID 형식의 Idempotency-Key 헤더를 사용한다. 통신 장애로 결과가 불확실하면 같은 본문과 키로 재시도한다. 같은 키로 내용을 바꾸거나 오래된 수정 버전을 보내면 409가 발생할 수 있다.
- 입력 오류는 400, 조회할 수 없는 항목은 404, 요청 한도 초과는 429다. Retry-After가 있으면 해당 초만큼 대기한다. 공식 출처 장애에 따른 503을 빈 추천으로 표시하지 않는다.
- 모델 장애 시 기본 안내를 제공한 답변에는 modelUnavailable을 표시한다. 모델 연결 장애와 공식 출처 조회 실패는 구분한다.

## 검수 버전 관리

`GET /chat/{session}/official-review-history`는 해당 상담에서 마친 월세·면접복장 공고 판단을 최근 순서로 반환한다. 각 항목의 status와 reasons는 판단 당시 값이며, 답변·프로필·공고가 변경되면 stale이 true가 된다. 월세 전용 조회 경로도 유지한다.

검수 게시 요청의 선택 필드 `ageRange`는 원문에서 확인한 만 나이 최솟값·최댓값(모두 포함)과 기준일을 `{"min":19,"max":34,"asOf":"2026-07-01"}` 형식으로 받는다. 동일 기준일의 확인된 만 나이가 있어야 비교한다. 주거 조건도 있으면 두 조건을 모두 평가하며, 전체 지원 요건이 미확인인 공고는 두 조건을 충족해도 추가 확인이 필요하다.
