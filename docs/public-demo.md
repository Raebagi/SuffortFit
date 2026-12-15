# 공개 시연

Share-Public.cmd를 실행한 뒤 표시되는 trycloudflare.com 주소를 사용한다. 재실행하면 주소가 바뀐다. 접속 암호 없이 누구나 방문할 수 있으므로 가상 정보만 입력한다. Stop-Public.cmd로 공유와 공개용 서버를 종료한다. 종료 시 이 서버의 임시 상담 데이터가 초기화된다.

정부24 자료는 기본 4건을 포함한다. 공공데이터포털의 행정안전부 대한민국 공공서비스(혜택) 정보 API 활용 신청 후 발급된 디코딩 인증키를 GOV24_SERVICE_KEY 환경 변수로 설정한다. 키를 코드나 화면에 넣지 않는다. 아래 명령은 프로젝트 폴더에서 실행한다.

1. node scripts/import-gov24.cjs
2. 공개 서버를 종료하고 .\gradlew.bat bootJar -I scripts/public-demo.gradle --offline 실행
3. Share-Public.cmd로 다시 공유

검색은 내려받은 자료 안에서 수행한다. 신청 기한과 자격은 원문에서 다시 확인한다. 공공서비스 목록은 안산시 검수 공고와 별도로 표시하며 자동 자격 판정을 하지 않는다.

https://www.data.go.kr/data/15113968/openapi.do
