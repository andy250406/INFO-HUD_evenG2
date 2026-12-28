# G2 Info HUD

Even Realities G2의 576×288 화면 상단에 날씨, 날짜, 시간, 걸음수를 표시합니다. 좌우는 가장자리에서 18px, 위쪽은 12px 안으로 들여 배치했습니다. 테두리와 구분선을 생략해 화면 가운데와 아래쪽을 비워두었습니다.

| 왼쪽 | 가운데 | 오른쪽 |
| --- | --- | --- |
| 날씨 아이콘 | 날짜와 요일 | 발자국 아이콘과 오늘 걸음수 |
| 섭씨 온도 | 24시간제 시각 | |

## 휴대폰과 안경 연결

1. Android 10 이상 휴대폰에 보조 앱을 설치합니다. 앱에서 **걸음 측정 시작**을 누르고 신체 활동 권한을 허용합니다. Android 13 이상에서 알림을 허용하면 알림에서 측정을 중지할 수 있습니다.
2. 보조 앱에서 **연결 코드 복사**를 누릅니다. 같은 휴대폰의 Even 앱에서 G2 Info HUD 플러그인을 열고 연결 코드를 붙여넣은 뒤 **저장**합니다.
3. 플러그인의 **현재 위치 날씨 새로고침**을 누르고 위치 권한을 허용합니다. 날씨를 불러오면 약 15분마다 다시 확인합니다. 날씨 조회에는 인터넷 연결이 필요합니다.
4. 안경에서 두 번 탭하면 HUD를 닫습니다. 걸음 측정은 보조 앱의 **측정 중지** 또는 Android 알림에서 끕니다.

걸음수는 휴대폰 센서의 첫 측정값을 기준으로 현지 날짜별로 누적합니다. 연결된 동안 플러그인은 약 2초마다 값을 확인합니다. 처음 실행했거나 보조 앱을 중지한 동안의 걸음에는 휴대폰 센서의 활성 여부에 따라 차이가 생길 수 있습니다. 연결 지연 시 마지막 수치를 낮은 밝기로 표시하고, 해당 날짜에 받은 값이 없으면 `—`를 표시합니다.

안경 플러그인은 보조 앱에서 같은 휴대폰의 루프백 주소(`127.0.0.1:8765`)를 통해 걸음수만 받아옵니다. 날씨는 약 1km 단위로 반올림한 좌표를 [Open-Meteo](https://open-meteo.com/)에 전달해 확인합니다. 갤럭시 워치, 삼성 헬스, Health Connect의 기록은 이번 프로토타입의 범위에서 제외했습니다.

## 빌드 및 미리보기

### Even Hub 플러그인

Node.js 24를 권장합니다. Even App 2.2.10 이상과 G2 페어링이 필요합니다.

```sh
cd plugin
npm ci
npm run pack
```

패키지는 `plugin/even-g2-info-hud.ehpk`에 생성됩니다. 개발 서버에서 화면을 보려면 `npm run dev`를 실행하고 표시된 주소에 `/?demo=1`을 붙입니다. 이 모드의 날씨와 걸음수는 예시 값입니다. 실기기에서 개발 서버를 열려면 `npm run dev -- --host 0.0.0.0`으로 실행하고 같은 네트워크에서 `npx evenhub qr --url http://<개발-PC-IP>:5173`로 만든 QR을 Even 앱의 Developer Hub에서 스캔합니다.

### Android 보조 앱

Android Studio에서 `android/` 폴더를 열거나 JDK 17 이상과 Android SDK 35를 설치한 다음 빌드합니다.

```sh
cd android
./gradlew :app:assembleDebug
```

APK는 `android/app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다.

## 실기기에서 확인할 항목

- 화면 잠금 상태에서 걸은 뒤 안경에 수치가 표시되기까지 걸리는 시간
- 화면 잠금을 유지할 때 측정과 표시가 계속되는지, 절전 모드 및 Bluetooth 재연결 후 표시가 복구되는지
- Even App의 WebView가 설치 패키지와 개발 QR에서 휴대폰의 루프백 주소에 접근할 수 있는지
- 착용 중 상단 배치의 가독성과 HUD가 다른 G2 기능을 열었을 때의 동작

기반 프로젝트는 [Even_G2_PlugIn](https://github.com/andy250406/Even_G2_PlugIn) 및 [Even Hub minimal 템플릿](https://github.com/even-realities/evenhub-templates/tree/8cb01354f5ee914c5fab97d06e6d13b28eeb5815/minimal)입니다.
