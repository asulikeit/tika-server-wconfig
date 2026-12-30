# tika-server-wconfig

Java 21, Spring Boot 4.2.1, Apache Tika 4.3.0 기반 PDF 텍스트 추출 서버입니다.

### 준비
- JDK 21과 Spring Boot 4.2.1이 지원하는 Maven (`java -version`, `mvn -version`으로 확인)
- OCR을 사용할 때만: PATH에서 실행되는 Tesseract(`tesseract --version`)와 `eng.traineddata`, `kor.traineddata`

Tesseract가 없어도 서버 기동과 일반 PDF 추출은 동작합니다.

### 빌드와 실행
    git clone https://github.com/asulikeit/tika-server-wconfig.git
    cd tika-server-wconfig
    mvn clean package
    java -jar target/tika-server-wconfig-0.2.0-SNAPSHOT.jar

### 설정
- `src/main/resources/user.properties`: `parse.config.tessdata` (기본값 `/usr/share/tesseract-ocr/tessdata`)
- `src/main/resources/application.properties`: 로그 레벨 (루트 `INFO`, `kr.rootuser` `DEBUG`)

`application.properties`의 활성 속성은 `logging.level.root`, `logging.level.kr.rootuser` 두 개입니다. 둘 다 `logging.level.<로거 이름>` 형식이라 키와 값을 그대로 유지했으며, 레거시 키(`logging.file`, `logging.path`, `server.context-path`)는 없습니다. Spring Boot 4.2.1 설정 메타데이터와의 대조는 아직 하지 않았습니다.

언어 데이터 경로가 다르면 실행 인자로 재정의합니다.

    java -jar target/tika-server-wconfig-0.2.0-SNAPSHOT.jar --parse.config.tessdata=/실제/경로/tessdata

### 사용법
    curl -i -G 'http://localhost:8080/tika/pdf' \
      --data-urlencode 'file=/home/user/Documents/ORG.pdf'

    curl -i -G 'http://localhost:8080/tika/scanpdf' \
      --data-urlencode 'file=/home/user/Documents/SCAN.pdf' \
      --data-urlencode 'lang=eng+kor'

- `lang`을 생략하거나 비우면 `eng+kor`입니다. 일반 PDF에서는 사용하지 않습니다.
- 언어 식별자는 영문자, 숫자, `_`만 허용하며 `+`로 연결합니다. 모든 언어의 `.traineddata`가 필요합니다.
- URL을 직접 작성할 때는 `lang=eng%2Bkor`를 사용합니다. 인코딩하지 않은 `+`는 공백이 되어 실패합니다.
- 응답 본문은 UTF-8 문자열입니다.

### 응답 상태
- `200`: 추출 성공
- `400`: `file` 누락 또는 파일을 열 수 없음 (경로와 권한 확인)
- `204`: PDF 파싱 실패, 잘못된 언어 값, tessdata 경로나 언어 데이터 문제, OCR 실행 실패 (원인은 서버 로그 확인)

### 주의
`file`은 서버의 로컬 경로를 그대로 사용하며 경로 제한이 없습니다. 신뢰할 수 있는 환경에서만 사용하고, 서버 프로세스의 파일 읽기 권한을 제한하세요.

### 테스트
    mvn clean package                      # 기본 테스트 (Tesseract 불필요)
    mvn clean verify -Pocr-integration     # 실제 OCR 테스트

배포가 허용된 NanumGothic(SIL OFL) 글꼴을 `src/test/resources/fonts/NanumGothic-Regular.ttf`에 라이선스 파일과 함께 두면 테스트 PDF와 OCR 이미지가 이 글꼴을 사용합니다. 파일이 없으면 일반 PDF 테스트는 글꼴을 내장하지 않고, OCR 테스트는 시스템 한글 글꼴을 사용합니다.

OCR 테스트에는 Tesseract, `eng`/`kor` 데이터, 한글 글꼴이 필요합니다. 테스트 데이터 경로는 `pom.xml`에 등록된 일반적인 설치 위치에서 자동으로 선택합니다. 그 외의 위치라면 `-Dtest.tessdata=/실제/경로/tessdata`를 추가합니다.
 
