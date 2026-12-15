# 지원핏 시스템 설계

2026-12-16 · 학교 시연용 구성

## 요청이 처리되는 경로

```mermaid
flowchart LR
    Browser[브라우저] -->|로컬 접속| App[Spring Boot]
    Browser -->|공개 시연| Tunnel[Cloudflare 임시 터널]
    Tunnel --> Gateway[Node.js 공개 경로 제한]
    Gateway --> Demo[별도 Spring Boot 시연 서버]
    Demo --> DemoDB[(시연용 H2)]
    App --> DB[(로컬 H2)]
    App --> Model[로컬 Ollama]
    Demo --> Model
```

브라우저와 서버 사이의 [API](api-spec.md)는 Spring MVC가 처리한다. 두 실행 환경은 같은 애플리케이션을 별도 프로세스로 실행하며 상담 데이터는 공유하지 않는다. 정적 HTML·CSS·JavaScript와 기본 제도 자료는 JAR에 포함된다. 게시판 수집 파일은 프로젝트 폴더에서 따로 읽는다.

## 상담과 추천

| 처리 단계 | 담당 코드 | 설계 기준 |
|---|---|---|
| 동의와 세션 | ConsultationSessionService, ChatController | 동의 버전과 시각을 저장하고 세션 소유자를 확인한다. |
| 정보 확인 | SelfIntroduction, ChatAgeProfile, RegionProfile | 발언에서 추출한 후보를 사용자에게 다시 묻는다. 거주 지역과 공고에서 요구하는 주민등록 조건은 구분한다. |
| 메시지 처리 | ChatTurnService, GuidedFollowUp, NoticeQuestions | 질문의 대상과 직전 답변을 확인하고, 고정 질문·공고 안내·자유 대화를 구분한다. |
| 공고 비교 | OfficialMatches, EligibilityTree, RentNoticeReview, InterviewGuidance | 검수 규칙과 사업별 질문으로 상태를 계산한다. |
| 근거와 재평가 | OfficialNoticeCatalog, ReviewSnapshots | 공고 버전과 사유를 보관하고 이전 판단이 유효한지 확인한다. |
| 준비 기록 | DocumentPreparation, ApplicationTrackingController | 세션과 버전별로 서류, 단계, 제출 기록을 관리한다. |

모델은 질문 주제를 구분하고 제도 후보를 고르거나 짧은 대화 답변을 생성한다. [SupportConversation](../src/main/java/com/daelim/supportfit/consultation/SupportConversation.java)은 제도 선택 결과가 자료의 범위 안에 있는지 검사한다. 추천된 제도의 설명과 공식 링크는 보유 자료에서 가져온다. AI 응답은 기관의 심사 결과가 아니다.

## 판정과 접수 상태

일반 규칙은 근거 문단이 있는 조건만 평가한다. ALL은 하나라도 불일치하면 실패하고, ANY는 하나라도 충족하면 통과한다. 남은 조건을 확정할 수 없거나 검수 범위가 불완전하면 추가 확인을 안내한다. 월세는 별도 거주와 주택 소유를, 면접복장은 주민등록과 연간 대여 횟수 등을 추가로 확인한다.

접수 상태는 공고의 기간과 확인 이력에서 판단한다. 예산 소진형 공고는 자격이 맞더라도 기관 확인이 필요할 수 있다. 마감된 공고를 아래에 별도로 모으고, 진행 중인 공고의 조건 불일치는 다른 그룹으로 표시한다.

## 출처별 갱신 방식

| 데이터 | 입력과 갱신 | 사용 범위 |
|---|---|---|
| 검수 공고 | 초기 SQL과 내부 검수 게시. 변경 내용은 새 버전으로 관리 | 조건 판정, 문단 근거, 준비 목록 |
| 안산시 고시·공고 후보 | 기본 설정에서 시작 2분 뒤 첫 수집, 완료 후 24시간 간격 | 검토 대기 목록. 게시 전에는 검수 공고에 포함하지 않는다. |
| 안산시 게시판 검색 | 별도 수집 명령이 만든 파일을 앱에서 다시 읽는다. 파일 변경 확인 간격은 1분이다. | 제목 검색과 본문 조건 비교. 자동 발췌에는 오류가 있을 수 있다. |
| 정부·경기도 안내 | support-catalog.json | 관심 분야별 안내와 AI의 후보 자료 |
| 정부24 | gov24.json 기본 자료와 인증키를 이용한 수동 갱신 | 키워드 검색 및 원문 이동 |

세부 수집 명령은 [개발 및 데이터 수집 안내](development.md), 저장 관계는 [ERD](erd.md)에서 확인한다.

## 동시 요청과 장애

상담별 메시지 처리 중 세션을 잠근다. 전송 키로 재시도를 식별하고, 프로필·준비 상태 변경은 전달받은 버전을 비교한다. 한 상담 요청에서 모델 호출 시간은 합계 14초로 제한한다. 모델을 사용할 수 없을 때에는 기본 상담 경로를 사용한다. 수집 실패와 조건에 맞는 결과가 없는 경우를 구분하며, 이전 검수 자료가 있으면 유지한다.
