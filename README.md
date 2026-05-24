# PackRelay

Paper 서버에서 리소스팩을 플레이어에게 전송하고, 모든 리소스팩 적용이 끝난 뒤 필요한 서버 명령어를 실행하는 보조 플러그인입니다.
여러 개로 나뉜 리소스팩도 한 번에 등록해 적용 완료 상태를 추적할 수 있습니다.

## 요구 사항

- Paper 1.21.x

## 명령어

관리 명령어는 OP 권한이 필요합니다.

| 명령어 | 설명 |
| --- | --- |
| `/packrelay reload` | `plugins/PackRelay/config.yml`을 다시 불러옵니다. |
| `/packrelay resend` | 설정을 다시 불러온 뒤 온라인 플레이어 전원에게 리소스팩을 다시 전송합니다. |
| `/packrelay manual <player>` | 해당 플레이어의 자동 리소스팩 전송을 중지하고 수동 다운로드 링크를 안내합니다. |

## 리소스팩 전송 흐름

1. 플레이어가 서버에 접속합니다.
2. 설정된 `send-delay-ticks`만큼 기다립니다.
3. `resource-packs.packs`에 등록된 리소스팩을 플레이어에게 전송합니다.
4. 각 리소스팩의 적용 상태를 `PlayerResourcePackStatusEvent`로 추적합니다.
5. 모든 리소스팩이 `SUCCESSFULLY_LOADED` 상태가 되면 `ready-command`를 콘솔에서 실행합니다.

리소스팩 전송이 실패하거나 거부되면 OP에게 실패 상태 메시지를 보냅니다.

## 설정

PackRelay는 플러그인이 켜질 때 기본 설정 파일을 저장합니다.
최초 실행 시 jar 안의 기본 `config.yml`이 `plugins/PackRelay/config.yml`로 생성됩니다.
이미 `plugins/PackRelay/config.yml`이 있으면 기존 파일을 덮어쓰지 않습니다.

현재 기본 생성 config는 다음과 같습니다.

```yaml
resource-packs:
  enabled: false
  required: true
  send-delay-ticks: 40
  packs:
    - url: ""

ready-command: ""

manual-download:
  urls:
    - ""
  message:
    - "자동 리소스팩 다운로드를 중지했습니다."
    - "아래 링크에서 직접 다운로드한 뒤 리소스팩을 적용해 주세요."
    - "%urls%"

messages:
  start-delay-ticks: 60
  start: "리소스팩 다운로드를 시작합니다."
```

### 설정 항목

- `resource-packs.enabled`: 리소스팩 전송 사용 여부입니다.
- `resource-packs.required`: 클라이언트에 리소스팩 적용을 필수로 요구할지 여부입니다.
- `resource-packs.send-delay-ticks`: 플레이어 접속 후 리소스팩 전송을 시작하기까지 기다릴 틱입니다.
- `resource-packs.packs`: 전송할 리소스팩 목록입니다.
- `url`: 클라이언트가 다운로드할 리소스팩 URL입니다.
- `ready-command`: 모든 리소스팩 적용 완료 후 콘솔에서 실행할 명령어입니다. `%player%`는 플레이어 이름으로 치환됩니다.
- `manual-download.urls`: 수동 다운로드 안내에 사용할 링크 목록입니다. 비워두면 `resource-packs.packs`의 URL을 대신 사용합니다.
- `manual-download.message`: `/packrelay manual <player>` 실행 시 플레이어에게 보낼 메시지입니다. `%player%`는 플레이어 이름, `%urls%`는 수동 다운로드 링크 목록으로 치환됩니다.
- `messages.start-delay-ticks`: 안내 메시지를 보내기 전 기다릴 틱입니다.
- `messages.start`: 리소스팩 다운로드 시작 안내 메시지입니다. 빈 값이면 보내지 않습니다.

## 설정 예시

```yaml
resource-packs:
  enabled: true
  required: true
  send-delay-ticks: 40
  packs:
    - url: "https://example.com/idealcup-base.zip"
    - url: "https://example.com/idealcup-media-01.zip"

ready-command: ""

manual-download:
  urls:
    - "https://example.com/idealcup-full.zip"
  message:
    - "자동 리소스팩 다운로드를 중지했습니다."
    - "아래 링크에서 직접 다운로드한 뒤 리소스팩을 적용해 주세요."
    - "%urls%"

messages:
  start-delay-ticks: 60
  start: "리소스팩 다운로드를 시작합니다."
```

## 수동 다운로드

리소스팩 용량이 커서 자동 다운로드에 실패하는 플레이어가 있으면 다음 명령어를 사용할 수 있습니다.

```text
/packrelay manual <player>
```

이 명령은 해당 플레이어의 PackRelay 자동 전송 대기 상태를 제거하고, PackRelay가 보낸 리소스팩 제거를 요청한 뒤 `manual-download.message`를 전송합니다.

## IdealCup 연동

IdealCup의 `lobby -> 리소스팩 적용 -> cinema 이동` 흐름과 연결하려면 `ready-command`에 다음 명령어를 넣습니다.

```yaml
ready-command: "idealcup packready %player%"
```

이렇게 설정하면 PackRelay가 모든 리소스팩 적용 완료를 확인한 뒤 콘솔에서 `/idealcup packready <플레이어이름>`을 실행합니다.
그러면 IdealCup이 해당 플레이어를 `locations.cinema` 위치로 이동시킵니다.

## 참고

- `resource-packs.enabled`가 `false`이면 리소스팩을 보내지 않습니다.
- 리소스팩 URL이 비어 있으면 해당 항목은 무시됩니다.
- 설정을 바꾼 뒤에는 `/packrelay reload` 또는 `/packrelay resend`를 실행하세요.
