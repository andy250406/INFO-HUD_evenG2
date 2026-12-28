# G2 Info HUD

Even Realities G2의 576×288 화면 상단에 날씨, 날짜, 시간, 걸음수를 표시합니다. 좌우 컨테이너는 가장자리에서 12px, 위쪽은 12px 안으로 들여 배치했습니다. 테두리와 구분선을 생략해 화면 가운데와 아래쪽을 비워두었습니다.

| 왼쪽 | 가운데 | 오른쪽 |
| --- | --- | --- |
| 날씨 아이콘 | 날짜와 요일 또는 제목 - 가수 | 발자국 아이콘 |
| 섭씨 온도 | 24시간제 시각 | 오늘 걸음수 |

## 설치 및 배포

| 파일 | 용도 |
| --- | --- |
| [G2 Info HUD 플러그인 0.5.1 (.ehpk)](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.5.1/even-g2-info-hud-0.5.1.ehpk) | Even Hub 개발자 포털에 업로드 |
| [Android 보조 앱 0.3.0 (.apk)](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.5.1/g2-info-hud-android-0.3.0-debug.apk) | G2와 페어링한 Android 휴대폰에 직접 설치하는 테스트 빌드 |

### Even Hub에 플러그인 등록

Even Hub의 **Short description** 권장 문구는 `Everyday HUD for steps, weather, time, and music`입니다. 앱 아이콘을 요청하면 다음 PNG를 업로드합니다. [Even Hub 아이콘 (24×24 PNG)](assets/even-hub-icon.png)

1. Even Realities 계정으로 개발자 포털에 로그인합니다. 처음이면 새 앱을 만들고 이름을 **G2 Info HUD**, 패키지 ID를 `io.github.andy250406.g2infohud`로 설정한 뒤 위의 `.ehpk`를 첫 빌드로 업로드합니다. 같은 앱의 새 버전은 기존 앱의 **Builds**에 업로드합니다. [Even Hub 개발자 포털](https://hub.evenrealities.com/) · [공식 시작 가이드](https://hub.evenrealities.com/docs/getting-started/overview)
2. **본인과 테스터만 설치**하려면 빌드를 Beta로 지정하고 설치할 계정에 테스터 초대를 보냅니다. 초대를 수락한 계정으로 휴대폰의 **Even Realities 앱 → Me → Beta tester → Install**에서 설치합니다. 본인 계정으로 테스트할 때도 그 계정의 테스터 권한을 확인하세요. [Even Hub 공식 베타 배포 안내](https://github.com/even-realities/everything-evenhub/blob/main/plugins/everything-evenhub/skills/build-and-deploy/SKILL.md)
3. **일반 사용자에게 공개**하려면 포털의 **Builds → 해당 빌드의 Private 표시 → Submit for review**에서 심사를 요청합니다. 심사와 공개 게시를 마치면 사용자는 Even Realities 앱의 Even Hub에서 플러그인을 설치할 수 있습니다. [Even Hub 공식 배포 안내](https://github.com/even-realities/everything-evenhub/blob/main/plugins/everything-evenhub/skills/build-and-deploy/SKILL.md)

개발 중 내 기기에서 먼저 확인하려면 아래 [빌드 및 미리보기](#빌드-및-미리보기)의 개발용 QR 방법을 사용할 수 있습니다.

### Android 보조 앱 설치

1. G2와 페어링한 **Android 10 이상** 휴대폰에서 위의 `.apk`를 내려받고 다운로드 목록에서 열어 설치합니다. Android가 설치 출처 권한을 요청하면 APK를 열고 있는 브라우저나 파일 앱에 대해 **이 출처 허용**을 켭니다.
2. **G2 Info HUD** 보조 앱을 열고 [휴대폰과 안경 연결](#휴대폰과-안경-연결)에 따라 필요한 권한을 설정합니다. 보조 앱에서 연결 코드를 복사한 뒤, 같은 휴대폰의 **Even Realities 앱**에서 HUD 플러그인을 열어 붙여넣으면 연결됩니다.

## 휴대폰과 안경 연결

1. 삼성 헬스 걸음수를 사용하려면 삼성 헬스와 Health Connect 연결 설정에서 **걸음수 공유(쓰기)**를 허용합니다. 다른 앱이 Health Connect에 저장하는 걸음 기록도 사용할 수 있습니다.
2. Android 10 이상 휴대폰에 Android 보조 앱을 설치합니다. Android 13 이하에서는 Health Connect 앱 설치 또는 업데이트가 필요할 수 있습니다.
3. 보조 앱에서 **Health Connect 연결**을 누르고 **걸음수 읽기**를 허용합니다. 권한 화면에 **백그라운드 읽기**가 표시되면 함께 허용합니다.
4. 보조 앱에서 **Even 앱 연결 코드 복사**를 누른 다음, 같은 휴대폰의 Even 앱에서 G2 Info HUD 플러그인을 열고 연결 코드를 붙여넣은 뒤 **저장**합니다. 이전 버전에서 사용한 코드는 유지됩니다.
5. 곡 표시를 쓰려면 보조 앱에서 **음악 표시 켜기 · 알림 접근 허용**을 누르고 Android 설정에서 **G2 Info HUD 음악 표시**에 대한 접근을 허용합니다. 재생 앱이 Android 미디어 세션에 공개한 정보를 날짜 자리에 한 줄의 **제목 - 가수**로 표시합니다. 가로 576px의 절반(288px) 안에서 제목부터 말줄임하고, 가수 이름만으로도 공간이 부족하면 가수도 줄입니다. 재생이 멈추면 날짜가 돌아옵니다.
6. Android 보조 앱에서 **날씨 자동 갱신 켜기**를 누르고 위치 권한을 **항상 허용**으로 설정합니다. 대략적인 위치 권한이면 충분합니다. 날씨 갱신에는 인터넷 연결과 Google Play 서비스가 필요합니다.

보조 앱은 Health Connect에서 **휴대폰의 현지 시각 기준 자정부터 현재까지** 저장된 걸음수의 합계를 HUD가 연결되어 있을 때 약 1초마다 조회합니다. 보조 앱만 열려 있으면 조회 간격을 늘리고 둘 다 닫혀 있으면 조회를 쉽니다. Health Connect가 요청을 제한하면 잠시 기다렸다가 다시 시도합니다. 여러 앱의 기록이 겹치면 Health Connect의 집계 및 데이터 출처 우선순위를 적용합니다. 안경이 표시하는 수치는 삼성 헬스 등 기록 앱이 Health Connect에 데이터를 공유한 시점에 따라 달라집니다. 보조 앱에서 추가로 걷기 측정을 시작할 필요가 없습니다.

플러그인은 같은 휴대폰의 루프백 주소(`127.0.0.1:8765`)에서 연결 코드로 인증하여 약 1초마다 최신 합계와 재생 정보를 확인합니다. 기록이 아직 없으면 `—`를 표시합니다. 백그라운드 읽기를 지원하지 않거나 해당 권한을 허용하지 않은 경우에는 보조 앱을 열어 갱신할 수 있습니다. 갱신이 지연되면 이전 합계를 낮은 밝기로 표시합니다. 보조 앱에서 **걸음수 동기화 중지**와 **날씨 자동 갱신 끄기**를 각각 선택할 수 있습니다. 안경에서 두 번 탭하면 HUD를 닫습니다.

걸음수와 곡 정보는 휴대폰 밖의 서버로 전송하지 않습니다. 음악 표시에는 Android 미디어 세션의 제목과 가수만 사용합니다.

## HUD 설정과 날씨

Even 앱에서 플러그인을 열고 **HUD 설정**에서 날짜/제목 - 가수, 시간, 걸음수, 걸음 아이콘, 날씨 아이콘, 온도 크기를 각각 **아주작게 / 작게 / 보통 / 크게**로 선택할 수 있습니다. 변경은 미리보기와 안경 화면에 반영되며 자동 저장됩니다.

오른쪽 상단의 **Language**에서 한국어(기본), 영어, 일본어를 고르면 설정 화면과 HUD의 날짜·시간 표기가 함께 바뀝니다. 날짜는 전체 날짜(요일 생략), 월·일·요일, 일·요일의 세 가지 표시 항목과 숫자 또는 텍스트 형식을 조합할 수 있습니다. 시간은 기본 24시간제 또는 오전·오후 표시를 넣거나 뺀 12시간제로 선택할 수 있으며, 한국어와 일본어에서는 시·분 단위 표기도 선택할 수 있습니다. 날짜와 시간에는 휴대폰의 현지 시각을 사용합니다.

Android WorkManager가 약 30분마다 네트워크에 연결된 상태에서 백그라운드 작업을 실행합니다. Android 절전 정책에 따라 실제 실행은 늦어질 수 있습니다. 보조 앱은 Fused Location의 균형 전력 모드에서 최근 5분 내 위치를 우선 사용하고, 없으면 그 시점에 위치를 확인합니다. 좌표는 소수점 둘째 자리로 반올림한 뒤 Open-Meteo에 전달하며 로컬에 저장하지 않습니다.

Open-Meteo에는 JMA Seamless 모델의 시간별 기온과 WMO 날씨 코드 6시간치를 요청해 휴대폰에 저장합니다. HUD에는 현재 시각에 해당하는 기온과 날씨 아이콘만 표시합니다. 조회에 실패해도 남아 있는 유효한 예보를 사용하며, 현재 시간대의 캐시가 없으면 대시로 표시합니다. 플러그인은 기존 로컬 연결에서 캐시값을 받고, 표시값이 바뀔 때만 날씨 패널을 다시 전송합니다. [Open-Meteo API](https://open-meteo.com/en/docs)

## 빌드 및 미리보기

### Even Hub 플러그인

Node.js 24를 권장합니다. Even App 2.2.10 이상과 G2 페어링이 필요합니다. 일반 사용자는 Even Hub에 게시된 플러그인을 설치하며, Android 보조 앱은 별도로 설치합니다.

```sh
cd plugin
npm ci
npm run pack
```

패키지는 `plugin/even-g2-info-hud.ehpk`에 생성됩니다. 개발 서버에서 화면을 보려면 `npm run dev`를 실행하고 표시된 주소에 `/?demo=1`을 붙입니다. 이 모드의 날씨와 걸음수는 예시 값입니다. 실기기에서 개발 서버를 열려면 `npm run dev -- --host 0.0.0.0`으로 실행하고 같은 네트워크에서 `npx evenhub qr --url http://<개발-PC-IP>:5173`로 만든 QR을 Even 앱의 Developer Hub에서 스캔합니다.

### Android 보조 앱

Android Studio에서 `android/` 폴더를 열거나 JDK 17 이상과 Android SDK 36를 설치한 다음 빌드합니다.

```sh
cd android
./gradlew :app:assembleDebug
```

APK는 `android/app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다.

## 실기기에서 확인할 항목

- 설치 전에 이미 기록된 오늘 걸음수가 첫 연결에서 표시되는지
- 삼성 헬스에서 새 기록을 Health Connect에 공유한 뒤 안경까지 반영되는 데 걸리는 시간
- 화면을 잠그거나 Even 앱으로 전환해도 Health Connect 백그라운드 읽기가 유지되는지
- 사용하는 음악 앱에서 곡과 가수 표시, 곡 전환 및 일시 정지 후 날짜 복원이 동작하는지
- Even App의 WebView가 설치 패키지와 개발 QR에서 휴대폰의 루프백 주소에 접근할 수 있는지
- 착용 중 상단 배치의 가독성과 HUD가 다른 G2 기능을 열었을 때의 동작

기반 프로젝트는 [Even_G2_PlugIn](https://github.com/andy250406/Even_G2_PlugIn) 및 [Even Hub minimal 템플릿](https://github.com/even-realities/evenhub-templates/tree/8cb01354f5ee914c5fab97d06e6d13b28eeb5815/minimal)입니다.
