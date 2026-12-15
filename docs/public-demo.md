# 지원핏 실행과 외부 시연

2026-12-16 · Windows에서 저장소 루트를 기준으로 실행한다. 발표용 PC가 서버라면 해당 PC가 켜져 있고 네트워크에 연결돼 있어야 한다. 시연 중에는 절전 모드로 전환되지 않도록 한다.

## 실행 방식 선택

| 목적 | 시작 | 종료 | 로컬 연결 |
|---|---|---|---|
| 개인 개발 | [Start-SupportFit.cmd](../Start-SupportFit.cmd) | 실행 창에서 Ctrl+C | 127.0.0.14:18084 |
| 비밀번호가 있는 외부 시연 | [Share-Demo.cmd](../Share-Demo.cmd) | [Stop-Demo.cmd](../Stop-Demo.cmd) | 127.0.0.12:18081 |
| 로그인 없이 외부 시연 | [Share-Public.cmd](../Share-Public.cmd) | [Stop-Public.cmd](../Stop-Public.cmd) | 127.0.0.13:18082 |

Gradle의 기본 bootRun 주소는 localhost:8080이다. 외부 컴퓨터에서는 위 로컬 주소 대신 실행 창에서 새로 발급된 HTTPS 주소를 사용한다.

## 처음 설치하거나 코드를 변경한 경우

JDK 17, Node.js 20 이상과 cloudflared를 준비한다. 처음 빌드할 때는 Gradle 의존성 다운로드가 필요하다. 아래 명령은 프로젝트 폴더의 PowerShell에서 실행한다. 이미 시연 중이면 해당 서버의 종료 전에 임시 기록 삭제 여부를 확인한다.

```powershell
java -version
node --version
cloudflared --version
.\gradlew.bat bootJar
.\gradlew.bat bootJar -I scripts/public-demo.gradle
```

첫 빌드는 로컬·암호 시연용 JAR를 만들고 두 번째 빌드는 로그인 없는 공유용 `build/libs/SupportFit-Public.jar`를 만든다. 두 공유 실행 파일은 기존 JAR를 사용하므로 변경할 때 다시 빌드한다.

AI 대화를 시연할 때는 Ollama를 실행하고 `ollama pull qwen3:8b`로 모델을 준비한다. 전체 안산 게시판 검색을 시연하려면 [게시판 자료 수집 절차](development.md)를 따른다. Git에 포함되지 않은 캐시가 없으면 검색 범위가 제한된다.

## 발표 전후 점검

1. 필요한 공유 방식 하나를 선택한다. 로그인 없는 방식에서는 주소를 아는 누구나 접근할 수 있다. [공개 범위와 개인정보 처리](privacy-operations.md)를 먼저 확인한다.
2. 서버와 터널 실행 창을 모두 유지한다. 암호 방식은 사용자명 demo와 실행 시 생성된 비밀번호를 사용한다. 임시 URL과 비밀번호는 재실행 시 달라진다.
3. 휴대폰 데이터망이나 새 브라우저에서 주소를 연다. 생성 직후 주소가 인식되지 않으면 잠시 기다린 뒤 다시 확인한다. 주소가 등록되기 전에 반복해서 재시작하면 확인할 주소가 계속 바뀐다.
4. [5분 발표 흐름](user-flow.md)을 따라 정부24 검색, 면접복장 추가 질문, 근거 문단, 신청 준비, 마감 목록을 확인한다.
5. 발표가 끝나면 시연 상담을 삭제하고 선택한 방식에 맞는 종료 파일을 실행한다. 해당 시연 서버의 메모리 기록이 초기화된다. 공유 주소가 더 이상 열리지 않는지도 확인한다.

로그인 없는 공유 전용 자동 확인은 Chrome과 playwright-core가 필요하다. 실제 발급받은 주소를 환경 변수에 넣고 실행한다. 테스트용 상담을 만들고 삭제한다.

```powershell
$env:SUPPORTFIT_TEST_URL = Read-Host '공개 시연 HTTPS 주소'
node scripts/public-smoke.cjs
```

## 정부24 목록 갱신

기본 4건은 [gov24.json](../src/main/resources/static/gov24.json)에 포함돼 있다. [행정안전부 공공서비스 정보 API](https://www.data.go.kr/data/15113968/openapi.do)의 활용 승인을 받은 경우 디코딩 인증키를 GOV24_SERVICE_KEY 환경 변수로 설정한다. 인증키는 브라우저 코드나 Git에 저장하지 않는다.

```powershell
node scripts/import-gov24.cjs
```

[가져오기 스크립트](../scripts/import-gov24.cjs)는 목록을 페이지 단위로 요청하고 정부24 공식 도메인의 상세 링크를 선별한다. 정상적으로 읽은 뒤 파일을 교체한다. 실패하면 이전 자료를 유지한다. 갱신 뒤 사용하는 JAR를 다시 빌드하고 서버를 시작한다. 화면은 저장된 자료 중 검색 결과를 최대 30건까지 보여 준다. 실시간 접수 여부는 해당 기관 원문에서 확인한다.
