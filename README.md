# PackRelay

PackRelay는 Paper 서버에서 여러 개로 나뉜 리소스팩을 플레이어에게 순차 전송하는 플러그인입니다. 리소스팩 적용이 모두 완료되면 지정한 서버 명령어를 실행해 다른 플러그인과 연동할 수 있습니다.

## 주요 기능

- 여러 리소스팩 URL 순차 전송
- 리소스팩 적용 완료 추적
- 모든 팩 로드 완료 후 `ready-command` 실행
- 서버 재시작 없이 `/packrelay reload`로 설정 다시 불러오기
- `/packrelay resend`로 온라인 플레이어에게 리소스팩 재전송
- `resourcepack-parts` 폴더의 동일 파일명을 기준으로 SHA-1 자동 계산 시도

## 설치

1. 빌드된 `packRelay.jar`를 서버 `plugins` 폴더에 넣습니다.
2. 서버를 한 번 실행해 기본 `config.yml`을 생성합니다.
3. `plugins/PackRelay/config.yml`을 수정합니다.
4. 서버에서 `/packrelay reload`를 실행하거나 서버를 재시작합니다.

## 설정 예시

```yaml
resource-packs:
  enabled: true
  required: true
  send-delay-ticks: 40
  packs:
    - url: "https://example.com/idealcup-base.zip"
      sha1: ""
    - url: "https://example.com/idealcup-media-01.zip"
      sha1: ""

ready-command: "idealcup packready %player%"

messages:
  start-delay-ticks: 60
  start: "리소스팩 다운로드를 시작합니다."
```

## 설정 항목

- `resource-packs.enabled`: 리소스팩 전송 사용 여부입니다. `false`이면 리소스팩 전송 없이 `ready-command`를 바로 실행합니다.
- `resource-packs.required`: 클라이언트에서 리소스팩 적용을 필수로 요구할지 여부입니다.
- `resource-packs.send-delay-ticks`: 플레이어 접속 후 리소스팩 전송을 시작하기까지 기다릴 틱입니다.
- `resource-packs.packs`: 순차 전송할 리소스팩 목록입니다.
- `url`: 클라이언트가 다운로드할 리소스팩 URL입니다.
- `sha1`: 리소스팩 SHA-1 해시입니다. 비워두면 서버의 `resourcepack-parts` 폴더에서 같은 파일명을 찾아 자동 계산을 시도합니다.
- `ready-command`: 모든 리소스팩 로드 완료 후 콘솔에서 실행할 명령어입니다. `%player%`는 플레이어 이름으로 치환됩니다.
- `messages.start-delay-ticks`: 안내 메시지를 보내기 전 대기할 틱입니다.
- `messages.start`: 리소스팩 다운로드 시작 안내 메시지입니다.

## 명령어

- `/packrelay reload`: `config.yml`을 다시 불러옵니다.
- `/packrelay resend`: `config.yml`을 다시 불러오고 모든 온라인 플레이어에게 리소스팩을 다시 전송합니다.

두 명령어 모두 `packrelay.admin` 권한이 필요합니다.