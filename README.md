# G2 Info HUD

Even Realities G2의 576×288 화면 상단에 날씨, 날짜, 시간, 걸음수를 표시합니다. 좌우 컨테이너는 가장자리에서 12px, 위쪽은 12px 안으로 들여 배치했습니다. 테두리와 구분선을 생략해 화면 가운데와 아래쪽을 비워두었습니다.

| 왼쪽 | 가운데 | 오른쪽 |
| --- | --- | --- |
| 날씨 아이콘 | 날짜와 요일 또는 제목 - 가수 | 발자국 아이콘 |
| 섭씨 온도 | 24시간제 시각 | 오늘 걸음수 |

## 안경에서 조작하기

- **한 번 탭**하면 현재 시간만 첫 줄 가운데에 표시합니다. 다시 탭하면 날씨와 온도, 날짜 또는 재생 중인 곡, 걸음수와 아이콘이 돌아옵니다. 시간 크기와 표기 설정은 그대로 적용됩니다.
- **위 또는 아래로 스와이프**하면 기존 상단 표시를 유지하면서 가운데에 시간별 예보를 최대 6행으로 표시합니다. 시간만 표시하는 모드에서도 사용할 수 있습니다. 어느 방향으로든 다시 스와이프하거나 5초가 지나면 닫힙니다.
- 각 행은 현지 시각(24시간제), 날씨 아이콘, 기온, 강수 확률(%), 강수량(mm) 순서입니다. ‘현재’는 지금 속한 한 시간 구간의 예보입니다. 누락된 값은 `—`로 표시합니다.
- **두 번 탭**하면 HUD를 닫습니다.
- 시간만 보는 동안에도 연결된 보조 앱과의 동기화는 계속됩니다. 임시 표시 상태는 저장하지 않으며 새로 실행하면 전체 화면으로 시작합니다.

## 설치 및 배포

플러그인 **0.8.4**와 Android 보조 앱 **0.5.4**를 함께 사용하세요. 보조 앱은 아래 두 APK 중 하나만 설치하면 됩니다. 삼성 헬스 심박수를 최대 10분 동안 표시하려면 양쪽을 업데이트해야 합니다.

| 다운로드 | 용도 |
| --- | --- |
| [G2 Info HUD 플러그인 0.8.4 (.ehpk)](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.8.4/even-g2-info-hud-0.8.4.ehpk) | Even Hub 개발자 포털의 기존 앱에 새 빌드로 업로드 |
| [Android Basic 0.5.4 (.apk)](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.8.3/g2-info-hud-android-0.5.4-samsung-basic.apk) **권장** | 걸음수, 삼성 헬스 심박수, 날씨 연동. 알림 접근 없이 사용하며 곡명과 가수는 표시하지 않음 |
| [Android 전체판 0.5.4 (.apk)](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.8.3/g2-info-hud-android-0.5.4-samsung-debug.apk) | Basic 기능과 재생 중인 곡명·가수 표시. 알림 접근이 필요하며 Play 프로텍트가 설치를 차단할 수 있음 |

### Android 보조 앱 설치

1. G2와 페어링한 **Android 10 이상** 휴대폰에서 사용할 APK를 선택합니다. 두 파일 모두 개발용 서명으로 빌드했으며 같은 패키지 ID를 사용하므로 동시에 설치할 수 없습니다.
2. **음악 정보가 필요 없거나 전체판 설치가 차단되면** Google Play 프로텍트를 켠 상태에서 [Basic APK](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.8.3/g2-info-hud-android-0.5.4-samsung-basic.apk)를 설치하세요. Basic은 음악 재생 중에도 날짜를 표시합니다.
3. **곡명과 가수가 필요하면** [전체판 APK](https://raw.githubusercontent.com/andy250406/INFO-HUD_evenG2/downloads-v0.8.3/g2-info-hud-android-0.5.4-samsung-debug.apk)를 선택하세요. 전체판에는 재생 정보를 가져오기 위한 Android 알림 접근 서비스가 포함되어 있어 설치 단계에서 차단될 수 있습니다. 앱 안에서 음악 표시를 끄더라도 이 서비스 선언은 남습니다.
4. 설치 후 보조 앱을 열고 [휴대폰과 안경 연결](#휴대폰과-안경-연결)에 따라 권한을 설정하고 Even 앱에 연결 코드를 입력하세요.

> [!WARNING]
> Play 프로텍트를 끄면 휴대폰 전체의 유해 앱 검사 기능이 약해집니다. 보호 기능을 유지하고 Basic을 사용하는 것을 권장합니다. 전체판 설치를 위해 보호 기능을 일시적으로 비활성화하기로 했다면 먼저 [배포 파일의 SHA-256 체크섬](https://github.com/andy250406/INFO-HUD_evenG2/blob/downloads-v0.8.3/SHA256SUMS.txt)을 확인하고, **설치 성공 여부와 관계없이 시도 직후 Play 프로텍트를 다시 켜세요.** 기기와 보안 정책에 따라 어느 버전이든 설치가 제한될 수 있습니다.

### Even Hub에 플러그인 등록

Even Hub의 **Short description** 권장 문구는 `Everyday HUD for steps, weather, time, and music`입니다. 앱 아이콘을 요청하면 다음 PNG를 업로드합니다. [Even Hub 아이콘 (24×24 PNG)](assets/even-hub-icon.png)

1. Even Realities 계정으로 개발자 포털에 로그인합니다. 처음이면 새 앱을 만들고 이름을 **G2 Info HUD**, 패키지 ID를 `io.github.andy250406.g2infohud`로 설정한 뒤 위의 `.ehpk`를 첫 빌드로 업로드합니다. 같은 앱의 새 버전은 기존 앱의 **Builds**에 업로드합니다. [Even Hub 개발자 포털](https://hub.evenrealities.com/) · [공식 시작 가이드](https://hub.evenrealities.com/docs/getting-started/overview)
2. **본인과 테스터만 설치**하려면 빌드를 Beta로 지정하고 설치할 계정에 테스터 초대를 보냅니다. 초대를 수락한 계정으로 휴대폰의 **Even Realities 앱 → Me → Beta tester → Install**에서 설치합니다. 본인 계정으로 테스트할 때도 그 계정의 테스터 권한을 확인하세요. [Even Hub 공식 베타 배포 안내](https://github.com/even-realities/everything-evenhub/blob/main/plugins/everything-evenhub/skills/build-and-deploy/SKILL.md)
3. **일반 사용자에게 공개**하려면 포털의 **Builds → 해당 빌드의 Private 표시 → Submit for review**에서 심사를 요청합니다. 심사와 공개 게시를 마치면 사용자는 Even Realities 앱의 Even Hub에서 플러그인을 설치할 수 있습니다. [Even Hub 공식 배포 안내](https://github.com/even-realities/everything-evenhub/blob/main/plugins/everything-evenhub/skills/build-and-deploy/SKILL.md)

개발 중 내 기기에서 먼저 확인하려면 아래 [빌드 및 미리보기](#빌드-및-미리보기)의 개발용 QR 방법을 사용할 수 있습니다.

### 미디어 정보와 Google Play 배포 참고 사항

[Android의 활성 미디어 세션 조회](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/media/java/android/media/session/MediaSessionManager.java)에는 알림 접근 허용 또는 [시스템 전용 권한](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/core/res/AndroidManifest.xml)인 `MEDIA_CONTENT_CONTROL`이 필요합니다. 현재 전체판은 알림 본문을 처리하지 않고 미디어 세션에서 곡명과 가수를 읽습니다. [Spotify App Remote](https://github.com/spotify/android-sdk/blob/master/app-remote-lib/README.md)처럼 재생 앱이 직접 제공하는 API는 별도 연동과 사용자 승인을 거치면 사용할 수 있습니다. 이번 버전에는 개별 서비스 연동이 포함되지 않습니다.

음악을 포함해 배포하려면 배포용 키로 서명한 AAB를 준비해 [Google Play 내부 테스트](https://support.google.com/googleplay/android-developer/answer/9845334?hl=ko)로 먼저 검증하세요. 공개 전에는 Health Connect, 백그라운드 위치 및 포그라운드 서비스 사용 목적, 데이터 보안과 개인정보처리방침을 Play Console에 정확히 기재하세요. [Play 프로텍트 관련 검토 요청](https://support.google.com/googleplay/android-developer/contact/protectappeals)도 가능합니다. 배포 서명이 개발용 APK와 다르면 기존 앱 위에 바로 업데이트할 수 없습니다.

## 휴대폰과 안경 연결

1. 삼성 헬스 걸음수를 사용하려면 삼성 헬스와 Health Connect 연결 설정에서 **걸음수 공유(쓰기)**를 허용합니다. 다른 앱이 Health Connect에 저장하는 걸음 기록도 사용할 수 있습니다.
2. Android 10 이상 휴대폰에 Android 보조 앱을 설치합니다. Android 13 이하에서는 Health Connect 앱 설치 또는 업데이트가 필요할 수 있습니다.
3. 보조 앱에서 **Health Connect 연결**을 누르고 **걸음수 읽기**를 허용합니다. 권한 화면에 **백그라운드 읽기**가 표시되면 함께 허용합니다.
4. 보조 앱에서 **Even 앱 연결 코드 복사**를 누른 다음, 같은 휴대폰의 Even 앱에서 G2 Info HUD 플러그인을 열고 연결 코드를 붙여넣은 뒤 **저장**합니다. 이전 버전에서 사용한 코드는 유지됩니다.
5. **전체판 전용** · 곡 표시를 쓰려면 보조 앱에서 **음악 표시 켜기 · 알림 접근 허용**을 누르고 Android 설정에서 **G2 Info HUD 음악 표시**에 대한 접근을 허용합니다. 재생 앱이 Android 미디어 세션에 공개한 정보를 날짜 자리에 한 줄의 **제목 - 가수**로 표시합니다. 가로 576px의 절반(288px) 안에서 제목부터 말줄임하고, 가수 이름만으로도 공간이 부족하면 가수도 줄입니다. 재생이 멈추면 날짜가 돌아옵니다.
6. Android 보조 앱에서 **날씨 자동 갱신 켜기**를 누르고 위치 권한을 **항상 허용**으로 설정합니다. 대략적인 위치 권한이면 충분합니다. 날씨 갱신에는 인터넷 연결과 Google Play 서비스가 필요합니다.

보조 앱은 Health Connect에서 **휴대폰의 현지 시각 기준 자정부터 현재까지** 저장된 걸음수의 합계를 HUD가 연결되어 있을 때 약 1초마다 조회합니다. 보조 앱만 열려 있으면 조회 간격을 늘리고 둘 다 닫혀 있으면 조회를 쉽니다. Health Connect가 요청을 제한하면 잠시 기다렸다가 다시 시도합니다. 여러 앱의 기록이 겹치면 Health Connect의 집계 및 데이터 출처 우선순위를 적용합니다. 안경이 표시하는 수치는 삼성 헬스 등 기록 앱이 Health Connect에 데이터를 공유한 시점에 따라 달라집니다. 보조 앱에서 추가로 걷기 측정을 시작할 필요가 없습니다.

플러그인은 같은 휴대폰의 루프백 주소(`127.0.0.1:8765`)에서 연결 코드로 인증하여 약 1초마다 최신 합계와 재생 정보를 확인합니다. 기록이 아직 없으면 `—`를 표시합니다. 백그라운드 읽기를 지원하지 않거나 해당 권한을 허용하지 않은 경우에는 보조 앱을 열어 갱신할 수 있습니다. 갱신이 지연되면 이전 합계를 낮은 밝기로 표시합니다. 보조 앱 상단에서 연결할 때 쓴 버튼으로 **Health Connect 동기화 중지**를 선택할 수 있습니다. 날씨 자동 갱신은 별도로 끌 수 있습니다.

걸음수와 곡 정보는 휴대폰 밖의 서버로 전송하지 않습니다. 음악 표시에는 Android 미디어 세션의 제목과 가수만 사용합니다.

## HUD 설정과 날씨

Even 앱에서 플러그인을 열고 **HUD 설정**에서 날짜/제목 - 가수, 시간, 걸음수, 걸음 아이콘, 날씨 아이콘, 온도, **시간별 예보 글씨** 크기를 각각 **아주작게 / 작게 / 보통 / 크게**로 선택할 수 있습니다. 변경은 미리보기와 안경 화면에 반영되며 자동 저장됩니다.

**시간별 예보 글씨**는 예보 목록의 시각, 기온, 강수 확률, 강수량에 함께 적용됩니다. 기본값은 보통입니다. 저장된 예보가 있으면 크기를 바꾸는 즉시 5초간 목록이 나타납니다. 상단 HUD와 예보 아이콘의 크기는 그대로 유지됩니다.

보조 앱은 휴대폰의 기본 언어를, 플러그인은 Even 앱 내 WebView에서 제공하는 언어(`navigator.language`)를 따릅니다. WebView 언어는 Even 앱에서 직접 선택한 언어와 다를 수 있습니다. 한국어·영어·일본어 외에는 영어를 사용합니다. 각 화면 오른쪽 상단 **Language**에서 별도 설정하거나 자동 선택으로 되돌릴 수 있습니다. 이전에 저장한 언어는 유지됩니다. 플러그인 언어에 따라 HUD의 날짜·시간 표기도 함께 바뀝니다. 날짜는 전체 날짜(요일 생략), 월·일·요일, 일·요일의 세 가지 표시 항목과 숫자 또는 텍스트 형식을 조합할 수 있습니다. 시간은 기본 24시간제 또는 오전·오후 표시를 넣거나 뺀 12시간제로 선택할 수 있으며, 한국어와 일본어에서는 시·분 단위 표기도 선택할 수 있습니다. 날짜와 시간에는 휴대폰의 현지 시각을 사용합니다.

Android WorkManager가 약 30분마다 네트워크에 연결된 상태에서 백그라운드 작업을 실행합니다. Android 절전 정책에 따라 실제 실행은 늦어질 수 있습니다. 보조 앱은 Fused Location의 균형 전력 모드에서 최근 5분 내 위치를 우선 사용하고, 없으면 그 시점에 위치를 확인합니다. 좌표는 소수점 둘째 자리로 반올림한 뒤 Open-Meteo에 전달합니다.

보조 앱 상단 **동기화 현황**에는 Health Connect 상태와 오늘 걸음수, 날씨 갱신 상태, 마지막으로 예보를 받은 위치와 시각, 1시간 간격의 예보를 최대 6개 표시합니다. Android Geocoder에서 지역명을 확인할 때 네트워크 서비스가 사용될 수 있으며, 이름을 얻지 못하면 반올림한 좌표를 표시합니다. 마지막 예보의 좌표와 지역명만 앱 내부에 보관하고 날씨 갱신을 끄면 삭제합니다. 위치와 지역명은 플러그인에 전달하지 않습니다.

Even Hub SDK 0.0.16의 `getAppLocation`으로도 휴대폰 위치를 조회할 수 있습니다. 같은 위치와 모델을 사용하면 예보는 동일합니다. 플러그인 실행 중에만 조회하면 사용 빈도에 따라 전력 소모가 줄 수 있지만, WebView가 정지하면 갱신이 늦어질 수 있습니다. 이 프로젝트는 상시 표시를 위해 Android에서만 갱신합니다. 실제 소비 전력은 기기에서 측정해야 합니다.

보조 앱 0.5.0부터 [Open-Meteo](https://open-meteo.com/en/docs)에 JMA Seamless와 Best Match를 한 번에 요청합니다. 기온, 날씨 코드, 강수량은 JMA를 우선 사용하고, JMA가 제공하지 않는 강수 확률은 Best Match에서 가져옵니다. 강수량에는 비와 눈 등이 포함됩니다. 강수량과 확률은 API 시각 기준 직전 1시간의 값이므로 7개 시점을 요청해 6개 구간으로 저장합니다. 예를 들어 14시 행은 14시의 기온과 날씨, 14시부터 15시까지의 강수량과 확률을 표시합니다.

기존 버전에서 업데이트했다면 첫 갱신 전에는 강수 정보가 비어 있을 수 있습니다. 안경에서 스와이프해도 별도의 위치 조회나 외부 요청은 발생하지 않습니다. 평소에는 현재 기온과 날씨 아이콘만 표시합니다. 조회에 실패해도 남아 있는 유효한 예보를 사용하며, 현재 시간대의 캐시가 없으면 대시로 표시합니다. 플러그인은 기존 로컬 연결에서 캐시값을 받고, 표시값이 바뀔 때만 날씨 패널을 다시 전송합니다. [Open-Meteo API](https://open-meteo.com/en/docs)

## 빌드 및 미리보기

### Even Hub 플러그인

Node.js 24를 권장합니다. Even App 2.2.10 이상과 G2 페어링이 필요합니다. 일반 사용자는 Even Hub에 게시된 플러그인을 설치하며, Android 보조 앱은 별도로 설치합니다.

```sh
cd plugin
npm ci
node --experimental-strip-types --test tests/*.test.mjs
npm run pack
```

패키지는 `plugin/even-g2-info-hud.ehpk`에 생성됩니다. 개발 서버에서 화면을 보려면 `npm run dev`를 실행하고 표시된 주소에 `/?demo=1`을 붙입니다. 이 모드의 날씨와 걸음수는 예시 값입니다. 미리보기 영역을 클릭하거나 위아래로 밀면 예보를 열고 닫을 수 있습니다. 실기기에서 개발 서버를 열려면 `npm run dev -- --host 0.0.0.0`으로 실행하고 같은 네트워크에서 `npx evenhub qr --url http://<개발-PC-IP>:5173`로 만든 QR을 Even 앱의 Developer Hub에서 스캔합니다.

### Android 보조 앱

Android Studio에서 `android/` 폴더를 열거나 JDK 17 이상과 Android SDK 36를 설치한 다음 빌드합니다.

```sh
cd android
./gradlew :app:assembleDebug :app:assembleBasic :app:lintDebug :app:lintBasic
```

전체 기능 테스트 APK는 `android/app/build/outputs/apk/debug/app-debug.apk`, 음악을 제외한 버전은 `android/app/build/outputs/apk/basic/app-basic.apk`에 생성됩니다.

## 실기기에서 확인할 항목

- 시간 아래 점이 없는지, 한 번 탭으로 시간 단독 표시와 전체 표시를 전환할 수 있는지, 두 번 탭으로 HUD가 닫히는지 확인합니다. 입력용 텍스트 영역은 날씨 이미지 뒤에 있습니다.
- 언어 자동 선택, 수동 변경, 앱 재실행 후 유지 여부, 앱에서 동기화 중지 후 날씨 유지 여부를 확인합니다.
- 설치 전에 이미 기록된 오늘 걸음수가 첫 연결에서 표시되는지
- 삼성 헬스에서 새 기록을 Health Connect에 공유한 뒤 안경까지 반영되는 데 걸리는 시간
- 화면을 잠그거나 Even 앱으로 전환해도 Health Connect 백그라운드 읽기가 유지되는지
- 사용하는 음악 앱에서 곡과 가수 표시, 곡 전환 및 일시 정지 후 날짜 복원이 동작하는지
- Even App의 WebView가 설치 패키지와 개발 QR에서 휴대폰의 루프백 주소에 접근할 수 있는지
- 착용 중 상단 배치의 가독성과 HUD가 다른 G2 기능을 열었을 때의 동작

기반 프로젝트는 [Even_G2_PlugIn](https://github.com/andy250406/Even_G2_PlugIn) 및 [Even Hub minimal 템플릿](https://github.com/even-realities/evenhub-templates/tree/8cb01354f5ee914c5fab97d06e6d13b28eeb5815/minimal)입니다.

## 삼성 헬스 직접 연동과 개발 빌드

[삼성 헬스 Data SDK](https://developer.samsung.com/health/data/overview.html)에서 받은 `samsung-health-data-api-1.1.0.aar`를 `android/app/libs/`에 넣고 Android 보조 앱을 빌드합니다. 이 파일은 저장소에 포함하지 않습니다. SDK가 없는 빌드에서는 삼성 헬스 직접 연동을 사용할 수 없습니다. 테스트 기기 또는 배포용 앱은 삼성의 SDK 접근 승인 요건을 충족해야 합니다.

위 0.5.4 APK에는 직접 연동 기능이 포함되어 있습니다. 개발용 APK에서 삼성 헬스 오류 2003이 표시되면 테스트 기기의 삼성 헬스 데이터 읽기 개발자 모드가 필요합니다.

보조 앱에서 걸음수 출처를 **Samsung Health**로 변경하고 연결합니다. 심박수는 별도로 읽기를 허용합니다. 삼성 헬스의 오늘 걸음수 집계와 최신 저장 심박수를 읽습니다. 워치가 삼성 헬스에 데이터를 공유한 뒤 갱신되며, 안경이 연결된 동안 약 5초 간격으로 심박수를 조회합니다. HUD는 측정 시각이 10분 이내인 가장 최신 심박수를 표시합니다. 10분 이내에 해당하는 기록이 없거나 읽기 권한이 없으면 `— bpm`을 표시합니다. 플러그인 **건강 지표**에서 **걸음수만**, **걸음수 + 심박수**, **심박수만** 중 선택할 수 있습니다.
