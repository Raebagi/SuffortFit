# 지원핏 데이터 구조

2026-12-16 · [H2 스키마](../src/main/resources/schema.sql)의 27개 테이블을 기준으로 한다. [초기 데이터](../src/main/resources/data.sql)는 서버 시작 시 불러온다. 기본 실행에서는 서버가 종료되면 변경 내용이 사라진다.

## 주요 관계

```mermaid
erDiagram
    data_source ||--o{ program : provides
    program ||--o{ program_version : versions
    program_version ||--o{ evidence_chunk : contains
    program_version ||--o{ eligibility_node : defines
    program_version ||--o{ program_document : requires
    program_version ||--o{ program_step : orders
    consultation_session ||--o{ message : stores
    consultation_session ||--o{ profile_fact : confirms
    consultation_session ||--o{ official_review_snapshot : records
    program_version ||--o{ official_review_snapshot : explains
    consultation_session ||--o{ application : tracks
    program_version ||--o{ application : identifies
    consultation_session ||--o{ document_preparation : checks
    program_document ||--o{ document_preparation : identifies
    consultation_session ||--o{ step_preparation : checks
    program_step ||--o{ step_preparation : identifies
```

## 테이블 사전

열 이름은 SQL 순서다. 자료형, 외래 키, 인덱스, 검사 제약의 원본은 위 스키마에서 확인한다.


### 공고와 심사 기준

| 테이블 | 용도 | 열 |
|---|---|---|
| `data_source` | 공고를 제공하는 기관과 수집 활성 여부 | `id`, `name`, `base_url`, `enabled`, `last_successful_sync_at`, `created_at`, `updated_at` |
| `ingestion_run` | 출처별 수집 결과와 오류 코드 | `id`, `source_id`, `started_at`, `finished_at`, `status`, `processed_count`, `failed_count`, `error_code`, `created_at`, `updated_at` |
| `program` | 외부 공고 식별자와 현재 버전 연결 | `id`, `source_id`, `external_id`, `current_version_id`, `created_at`, `updated_at` |
| `program_version` | 검수 상태·신청 기간·공식 URL을 담은 공고 버전 | `id`, `program_id`, `version_number`, `content_hash`, `title`, `agency`, `category`, `summary`, `benefit_text`, `raw_text`, `official_url`, `application_url`, `period_type`, `start_date`, `end_date`, `starts_at`, `ends_at`, `timezone`, `period_raw_text`, `verification_status`, `requirements_complete`, `last_verified_at`, `period_checked_at`, `period_check_result`, `period_attempted_at`, `created_at` |
| `evidence_chunk` | 버전별 근거 문단과 순서 | `id`, `program_version_id`, `ordinal`, `text`, `created_at` |
| `eligibility_node` | 그룹 및 개별 조건의 부모 관계와 근거 | `id`, `program_version_id`, `parent_id`, `ordinal`, `node_type`, `field_key`, `operator`, `value_json`, `evidence_chunk_id`, `created_at` |
| `program_document` | 검수된 준비 서류와 설명 | `id`, `program_version_id`, `name`, `description`, `required`, `evidence_chunk_id`, `created_at` |
| `program_step` | 공식 신청 단계 및 순서 | `id`, `program_version_id`, `ordinal`, `title`, `description`, `url`, `evidence_chunk_id`, `created_at` |
| `region` | 지역 코드와 상위 지역 | `code`, `parent_code`, `name`, `created_at`, `updated_at` |
| `program_region` | 공고 버전과 적용 지역의 연결 | `program_version_id`, `region_code`, `created_at` |

### 상담·판정·검수와 신청 준비

| 테이블 | 용도 | 열 |
|---|---|---|
| `consultation_session` | 동의 시각·만료 시각·토큰 해시와 프로필 버전 | `id`, `token_hash`, `profile_version`, `privacy_version`, `consented_at`, `expires_at`, `created_at` |
| `sample_checklist` | 전용 체크리스트의 버전 | `session_id`, `program_key`, `version` |
| `sample_checklist_done` | 전용 체크리스트에서 완료한 항목 | `session_id`, `program_key`, `item_key` |
| `message` | 발화와 처리 상태·후속 질문 문맥·모델 장애 여부 | `id`, `session_id`, `role`, `notice_version_id`, `guided_state`, `model_unavailable`, `content`, `processing_status`, `created_at` |
| `chat_turn_request` | 재전송 키와 원래 사용자 메시지·답변의 연결 | `session_id`, `request_key`, `responding_to`, `user_id`, `reply_id` |
| `application` | 공고 버전별 준비·사용자 제출 기록·취소 상태 | `id`, `session_id`, `program_version_id`, `status`, `revision`, `explicitly_started` |
| `profile_fact` | 프로필 필드별 값·확인 여부·근거 메시지 | `id`, `session_id`, `field_key`, `value_json`, `state`, `source_message_id`, `confirmed_at`, `created_at`, `updated_at` |
| `rent_notice_answers` | 청년월세 질문의 응답과 건너뛰기 | `session_id`, `revision`, `birth_year`, `skip_year`, `separate_household`, `owns_home` |
| `official_review_snapshot` | 공고 판정 당시의 상태·사유·프로필 버전 | `session_id`, `revision`, `profile_version`, `notice_version`, `result_status`, `reasons`, `evaluated_at` |
| `interview_answer` | 면접복장 신청 조건별 답변 | `session_id`, `field_key`, `answer`, `revision` |
| `notice_discovery_candidate` | 검수 대기 또는 게시한 수집 후보 | `source_id`, `external_id`, `title`, `official_url`, `review_state`, `revision`, `first_seen_at`, `last_seen_at` |
| `document_preparation` | 개별 서류 준비 상태 | `session_id`, `document_id`, `prepared`, `revision` |
| `step_preparation` | 개별 신청 단계 완료 상태 | `session_id`, `step_id`, `prepared`, `revision` |
| `chat_send_window` | 상담별 분당 전송 횟수 | `session_id`, `started_at`, `sends` |

### 안산 게시판 검색과 후보 서류

| 테이블 | 용도 | 열 |
|---|---|---|
| `ansan_notice_index` | 안산시 게시판의 제목 검색용 목록 | `board`, `notice_number`, `published_on`, `title`, `search_title`, `collected_at` |
| `ansan_body` | 본문 확인 시각과 후보 분류·조건·서류 발췌 | `source_board`, `source_number`, `source_title`, `checked_at`, `candidate`, `evidence`, `conditions_json`, `document_items` |
| `candidate_document_check` | 수집 후보의 확인 시각과 서류 순서별 체크 기록 | `session_id`, `board`, `notice_number`, `revision`, `position_no` |

## 변경과 삭제

- 한 상담에서 같은 프로필 필드는 한 행으로 관리한다. 프로필 버전과 공고 버전을 판정 이력에 함께 남겨 과거 결과와 현재 정보를 비교한다.
- 공고의 현재 버전이 바뀌어도 이전 버전의 근거와 준비 항목은 이전 버전에 연결한다. 근거 문단 번호는 공고 버전 안에서 해석한다.
- `application`의 상담·공고 버전 쌍은 유일하다. 서류와 단계의 체크 기록은 각각 항목 ID와 상담 ID로 연결한다. 사용자 제출 기록으로 기관 승인 여부를 추정하지 않는다.
- 상담 삭제 시 상담을 참조하는 종속 데이터는 연쇄 삭제한다. 공고, 수집 이력, 게시판 데이터는 상담과 독립적으로 관리한다.
- 정부·경기도 안내와 정부24 목록은 정적 JSON 파일이다. 이 자료를 검수 공고 버전이나 상담 기록으로 계산하지 않는다.
