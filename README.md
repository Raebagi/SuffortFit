# SupportFit (지원핏)

**내 상황을 설명하면, 필요한 정보를 추가로 확인하고 정부·지자체 지원제도 탐색부터 신청 준비까지 돕는 AI 웹 서비스.**

> “경기도 안산시에 사는 25살 남자예요. 받을 수 있는 지원이 있을까요?”
>
> “말씀하신 나이는 만 나이인가요?”, “현재 자취하면서 월세를 내고 있나요?”

사용자가 확인한 정보를 공식 공고의 조건과 비교해 지원제도, 추천 이유, 추가 확인 사항, 신청 기한과 준비 서류를 보여준다. 지원 대상 확정과 실제 접수 결과는 담당 기관에서 결정한다.

## 주요 기능 계획

- 자연어 자기소개에서 지역·연령·주거·취업 정보를 추출하고 사용자에게 확인받기
- 후보 제도의 자격 판단에 필요한 정보만 순서대로 추가 질문하기
- 공식 공고를 검색하고 조건 충족 가능·추가 확인 필요·조건 불일치를 구분하기
- 추천 근거, 원문 링크, 접수 상태, 마지막 확인 시각 제공하기
- 제도별 준비 서류와 신청 단계 체크리스트, 공식 신청 링크 제공하기
- 상담 정보 수정·삭제와 추천 재평가 지원하기

## 현재 상태

H2에서 익명 상담, 프로필 확인, 공식 공고 탐색과 신청 준비를 실행할 수 있다. 자기소개에서 안산 거주 표현과 나이를 읽어 확인을 요청한다. 확인한 지역과 선택한 관심 분야로 공식 공고 후보를 좁히고 접수 상태와 자격 판단을 따로 표시한다. 지역 선택은 안산시와 그 외 지역을 구분하는 탐색 범위다.

- 청년월세 상담은 출생연도, 별도 거주, 주택 소유 여부를 순서대로 확인한다. 완료한 판단은 당시의 근거와 공고 버전으로 보관하며 상담 정보나 공고가 변경되면 다시 확인하도록 표시한다. 서버는 월세 공고의 신청 기간을 주기적으로 대조한다. [안산시 청년월세 공고](https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1667910)
- 청년취업 면접복장 무료대여는 면접 일정, 회사 정보, 구직인증번호와 예산 확인을 안내한다. 체크 상태는 상담별로 저장한다. 현재 두 제도 모두 수동으로 선별했으며 대화 처리는 로컬 규칙을 사용한다. [안산시 일자리센터 신청 안내](https://www.ansan.go.kr/www/common/bbs/selectPageListBbs.do?bbs_code=B0627)

| 구분 | 구성 |
|---|---|
| 현재 | Java 17, Spring Boot 4.1.2, Gradle Wrapper, Spring MVC, Spring JDBC, H2 |
| 설계 제안 | Bean Validation, Spring Data JPA, PostgreSQL, Flyway |
| 미정 | 프런트엔드 기술, AI 제공자·모델, 배포 환경, 첫 공식 데이터 제공처 |

## 문서

| 문서 | 내용 |
|---|---|
| [요구사항 정의서](docs/requirements.md) | 서비스 범위, 기능·비기능 요구사항, 인수 기준 |
| [시스템 설계서](docs/design.md) | 구성, AI 역할, 조건 평가, 수집·갱신 |
| [API 명세서](docs/api-spec.md) | 엔드포인트, 요청·응답, 오류, 세션 보안 |
| [ERD 및 데이터 사전](docs/erd.md) | Mermaid ERD, 테이블, 관계, 제약조건 |
| [화면·대화 흐름](docs/user-flow.md) | 화면별 동작과 추가 질문 시나리오 |
| [개인정보·운영 정책 초안](docs/privacy-operations.md) | 최소 수집, 보존·삭제, 장애 대응 |
| [구현 계획 및 검증](docs/implementation-plan.md) | 단계별 작업, 완료 기준, 결정할 항목 |

## 로컬 실행

JDK 17을 설치하고 JAVA_HOME을 설정한다. 최초 실행에는 Gradle과 의존성 다운로드가 필요하다.

```powershell
# Windows PowerShell
.\gradlew.bat test
.\gradlew.bat bootRun
```

```bash
# macOS / Linux
./gradlew test
./gradlew bootRun
```

실행 후 PowerShell에서 다음 요청으로 상담을 시작할 수 있다. 로컬 안내 버전은 `local-v1`이다.

```powershell
Invoke-RestMethod -Method Post -Uri 'http://localhost:8080/api/v1/sessions' -ContentType 'application/json' -Body '{"consent":{"privacyVersion":"local-v1","accepted":true}}'
```

로컬 DB는 별도 설치 없이 실행되며 앱을 종료하면 데이터가 초기화된다.

## MVP 범위

중앙정부·경기도·안산시의 개인 대상 지원을 우선 탐색 범위로 삼되, 실제 제공 범위는 확보한 데이터 출처에 한정한다. 처음부터 전국 모든 제도를 빠짐없이 찾는다고 표시하지 않는다. 로그인, 서류 원본 업로드, 자동 신청·대리 제출, 기관의 심사 결과 자동 조회는 후속 범위다.
