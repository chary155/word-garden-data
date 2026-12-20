# 새봄이 단어 정원 앱

- `web/app.html` — 앱이 보여 주는 프로그램. 앱은 켤 때 이 파일의 새 버전(`app-version`)이 있으면 받아서 바로 바꿉니다. 단어 데이터는 읽을 수 없는 형태로만 들어 있습니다.
- `android/` — 위 파일을 띄우는 안드로이드 앱 틀.
- `build.sh`, `../.github/workflows/build-apk.yml` — GitHub Actions에서 APK를 만듭니다. 매번 임시 서명 키를 쓰고 저장하지 않습니다.
- `release/saebom-word-garden.apk` — 만들어진 APK.
