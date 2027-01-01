# まなログ（ManaLog）

今日も、少しだけ前へ。

選んだ学習アプリの利用時間を Android の「使用状況へのアクセス」から自動記録し、学習時間・学習日・連続達成日数を見える化する Android アプリです。学習状況に合わせて応援通知を送り、学習の習慣化を支援します。学習記録は端末内に保存します。設定したビルドでは、自動アップデートの通信と Sentry へのクラッシュ報告を行います。

- 仕様書：[docs/ManaLog_spec.md](docs/ManaLog_spec.md)（v1.24、改訂履歴あり）
- applicationId：`com.harugon.manalog.app`
- 対応OS：Android 17（API 37）以上

## アイコン

<img src="docs/icon/ManaLog_icon_design.png" width="96" alt="まなログのアイコン">

緑の角丸いっぱいに、応援キャラクター「ともしび」の顔。Adaptive Icon（前景・背景・テーマアイコン）としてベクターで実装しています。元データは `docs/icon/` にあります。

設定から5種類のアイコンを選べます（サンライズ・ゴールド・レジェンドは7/30/100日連続達成で解放）。

![アイコン一覧](docs/icon/icon_variants.png)

## 主な機能

- 学習アプリの自動計測（Activity 遷移の統合、画面消灯・ロックでの区切り、重複の和集合計算、日界での分割）
- 手動記録（追加・編集・削除）
- **勉強タイマー**（教科ごと。ポモドーロ／カウントダウン／ストップウォッチ。集中した時間だけを教科の記録として保存し、目標・連続日数・カレンダーに反映。動作中は Live Update で表示し、集中・休憩の終わりを音とバイブでお知らせ。アプリを閉じても時刻ベースで正確に進む）
- 1日の目標（日付別に保存、変更は翌日から適用）
- 学習グループ＝教科（例：「英語」＝Duolingo・AnkiDroid で10分、「数学」＝アプリなし・勉強タイマーで30分。グループ内のどのアプリでも合計、グループごとの目標・連続日数、達成条件を「合計」「すべてのグループ」から選択）
- 連続達成（ストリーク）・最長記録・累計
- 学習カレンダー（達成／学習あり・未達／未学習／未計測／休息日を色と記号で表示）
- 分析（**今週のふりかえり**＝先週の同じ期間との比較、過去7日間グラフ（1週間ずつさかのぼれる）、**学習の足あと**＝直近15週間のヒートマップ、週・月合計、アプリ別、実績バッジ、学習パターン）
- 応援通知（朝・未学習・目標未達・継続維持・再開・達成、静音時間・上限・間隔、1時間後に再通知）
- **学習リズムに合わせた通知**（直近4週間の学習記録から平日・休日別の「いつも勉強を始める時刻」を求め、その少し前に知らせる。いつもの時刻より前には催促しない、夜の継続維持は1時間空けば届く、勉強しない日が続くと自動で控えめに。使うのは端末内の学習記録だけ）
- 学習セッションの Live Update（`ProgressStyle`：ともしびが進捗バーの上を、今日の目標のゴールへ向かって歩く。残り時間はステータスバーにも表示）
- ホーム画面ウィジェット（ともしびが大きく出る。小/真四角/中、生成プレビュー）
- 応援キャラクター「ともしび」（息・まばたき・手ふりなどのしぐさ、達成時の一回転のお祝い。どの姿勢でも曲率のつながる線で描画）と、端末内の Gemini Nano による状況に合わせたひとこと（非対応端末ではテンプレート）
- **ホームはともしびの居場所**（育てた森を背景に、朝は起きてのび、昼は読書、夕方は散歩、夜はお茶とランタン。今日の学習が進むほど炎が輝く。勉強しない日があっても弱らない）
- **ともしびとのふれあい**（なでる・長押しでぷにっ・持ち上げて離すとぽよん・横にはじくところころ・手をタップでハイタッチ。指のほうを目で追う。タップすると跳ねる、続けてタップするとくすぐったがる・10回でくるっと回る）
- **ともしびといっしょに勉強**（集中中は隣で読書とノート、休憩中はお茶、一時停止中はうとうと、終わったらハイタッチ）
- **一匹がアプリに住む**（画面を切り替えると、ともしびが次の画面の居場所へ跳んでいく。出迎えたあとは、していたことの続きに戻る。しばらくさわらないと、まわりを眺めてうとうとする）
- **気づいて、考えて、待ってくれる**（タップするとこちらを見て、少し考えてから話す。誘ったあとは一歩近づいて返事を待ち、返事がなければ読書や散歩に戻る）
- **考えて話しかける相棒**（今日まだ勉強していなければ、いつもの時間に「少しだけ一緒に」と誘い、その場で5分のタイマーを始められる。断った日はもう誘わない。設定でオフにできる）
- **グラフを指して説明**（分析画面で、ともしびがグラフの横へ来て、いちばん長かった日・曜日・時間帯を指し棒で教える）
- **ともしびとの思い出**（出会ってからの日数と、はじめての学習・連続達成・累計時間などの節目を学習の森で振り返る。記録から求めるので、新しく保存するものはない）
- **どの画面にもともしび**（カレンダー、分析、設定、通知などで、画面やその日の結果に合ったひとことを添えて出迎える）
- **完了の手ごたえ**（「できた！」画面では、跳ぶ・着地する・分数が増える・スタンプを押す動きに合わせて触覚が鳴る。目標達成とタイマーの終わりは通知の振動でも分かる）
- **記録したあとの「できた！」画面**（ともしびが一緒に喜び、記録した分数・今日の目標・今週の並び・連続日数が順に増えるところを見せる。タップで飛ばせる）
- **はじめの一歩**（使い始めの14日間、ホームのチェックリストで「登録 → はじめての記録 → 目標達成 → 学習の森」まで案内。いつでも閉じられ、既存ユーザーには出さない）
- **やさしい初期設定**（各ステップでともしびが案内。目標は候補をタップで選べ、時間に合わせてアドバイスが変わる）
- **今日やること**（ホームの「今日の学習」のすぐ下に、前回と同じ始め方のボタンを1つ。学習アプリをひらく、または5分だけのタイマー）
- **まずは少しだけ**（ホームから5分・10分・25分のタイマーをワンタップで開始。いつものタイマー設定は変えない）
- **ホームの「今日の学習」カード**（進捗リング・時間・目標と、連続達成・最長・累計を1枚にまとめていちばん上に。見出しには時間帯のあいさつと日付）
- 操作の手ごたえ（進捗リング・バーがなめらかに伸びる、連続日数のカウントアップ、主な操作の触覚フィードバック、ホームを引っ張って更新。「アニメーションを削除」や触覚オフの設定に従う）
- ともしび育成・学習の森（累計学習時間で10段階に成長するともしび、10段階の森、時間帯・季節の演出、森を散歩するともしび、最長連続達成の記念アイテム、アイテム図鑑、成長演出、一日の中で表情が変わる育成ウィジェット、森の画像の保存・共有）
- タブレット・折りたたみ端末ではナビゲーションレールに切り替え
- CSV 出力、履歴削除、全データ初期化

## ビルド

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 単体テスト＋Robolectricによる画面描画テスト
./gradlew lintDebug
```

- JDK 17 以上、Android SDK（compileSdk 36）が必要です。`local.properties` に `sdk.dir` を設定してください。
- 画面描画テストのスクリーンショットは `app/build/screenshots/` に出力されます。

## CI / リリース（GitHub Actions）

`.github/workflows/ci.yml` で、main への push・プルリクエストごと（と手動実行）に **単体テスト・画面テスト → Lint → 未署名リリースAPK** を作成し、検証専用の未署名APK（インストール不可）とテストレポート・スクリーンショットを Artifacts に保存します（リポジトリは読むだけ）。プルリクエストでは、ビルドの設定・縮小の規則・部品の版・`.github` を変えたときだけリリースAPKを作り、縮小で端末内AIの部品が消えていないかを確かめます。作業ブランチへの push だけでは動きません。

リリース（GitHub Releases に APK・`SHA256SUMS.txt`・`update.json` を添付）は `.github/workflows/release.yml` が、次のいずれかで作成します。

- main への push：自動で作成します。バージョンは `1.4.<Release ワークフローの実行番号>`、タグは `v1.4.<実行番号>` です
- タグを push：`git tag v1.0.1 && git push origin v1.0.1`
- 手動実行：Actions → Release → Run workflow で「バージョン」に `1.0.1` などを入力

versionName はタグ（または入力したバージョン）、versionCode は 2025-01-01 00:00 UTC からの分数です（CI もリリースも同じ決め方なので、後から作ったものほど大きく、v1.3.0 までの版の上にも入れられます）。

リリースは下書きで作り、添付が3つそろってから公開します。公開済みの最新リリースより versionCode が小さいとき、APK の署名が下の証明書と違うとき、縮小で端末内AIの部品が消えているとき（`.github/ci/check_release_apk.py`）は公開しません。

### クラッシュ報告（任意）

リリースビルドで Sentry を使う場合は、手元の `local.properties` に `sentry.dsn` を設定するか、環境変数 `SENTRY_DSN` を渡します。両方ある場合は `local.properties` が優先されます。GitHub Actions では Settings → Secrets and variables → Actions → **Secrets** に `SENTRY_DSN` を登録します。未設定の場合と debug ビルドでは報告しません。

有効な場合、クラッシュ情報（例外やスタックトレース、端末・アプリの情報を含む）が Sentry に送られます。個人情報の自動送信とパフォーマンス計測は無効です。エラーの内容によってはデータが含まれる可能性があります。

### 自動アップデート

[cloudflare-worker-android-update-platform](https://github.com/harugon/cloudflare-worker-android-update-platform) の配信 Worker（Cloudflare Workers）から、GitHub Releases の最新版を自動で入れます（`updater` モジュール）。Worker はビルドをせず、このリポジトリの最新リリースを読んで中継するだけです。

- 使うには、リポジトリの Settings → Secrets and variables → Actions → **Variables** に `MANALOG_UPDATE_BASE_URL`（例：`https://<Worker の名前>.<サブドメイン>.workers.dev`。末尾に `/api/v1` などは付けません）を登録します。アプリは `GET <URL>/manalog.json` で最新版を確かめ、`GET <URL>/manalog.apk`（JSON の `downloadUrl`）でダウンロードします。手元のビルドでは `./gradlew assembleRelease -Pmanalog.updateBaseUrl=…` で渡します。
- URL を渡さないビルド、debug ビルドでは自動アップデートは動きません。
- 端末では、設定 → アップデート で「この提供元のアプリを許可」をオンにします。Worker がアクセストークン（`ACCESS_TOKEN`）を求める設定のときだけ、同じ画面でトークンを登録します（`Authorization: Bearer` で送ります）。
- **通信先は設定された配信コントローラーと Sentry のホストです。** `app/build.gradle.kts` がそれぞれのホストだけを許す `network_security_config.xml` を作り、ほかの宛先（ML Kit の利用状況ログ送信など）との HTTPS はすべて失敗します。Worker の `BASE_URL` も同じホストにしてください（`downloadUrl` が同じホストでないと拒否します）。
- 送るのは更新の確認とダウンロードのリクエストと（登録したときだけ）アクセストークンで、学習記録は送りません。端末側では、JSON の `versionCode` が今の版より大きいときだけ更新し、`sha256`・署名証明書が JSON に入っていれば照合し、APK 自身の署名がインストール済みの版と同じことも必ず確かめてから入れます。

### 署名鍵

v1.4.11 で署名鍵をローテーションし、v1.4.12 で旧鍵の Lineage 権限をすべて無効化しました。旧鍵は公開済みとして扱い、再利用しません。未移行の端末の旧署名版は信頼せず、移行済みの端末は新鍵で更新を続けてください。

正式リリースは GitHub Actions の Secrets（`RELEASE_KEYSTORE_BASE64`・`RELEASE_STORE_PASSWORD`・`RELEASE_KEY_ALIAS`・`RELEASE_KEY_PASSWORD`）と Variables（`MANALOG_SIGNING_LINEAGE_BASE64`・`MANALOG_SIGNING_CERT_SHA256`）を利用して署名します。最終 Lineage を維持し、秘密鍵・パスワードはコミットしないでください。

現在の証明書の SHA-256：`29:5D:F9:89:4D:6C:FC:CC:AB:EF:CB:87:B8:DC:55:69:0C:A8:DC:00:09:9F:CA:7B:AE:8E:33:9B:D0:73:3C:E5`

## 構成

```
app/src/main/java/com/harugon/manalog/
├── data/local        Room（エンティティ・DAO・DB）
├── data/prefs        DataStore（設定）
├── data/usage        使用状況アクセス・イベント取得・アプリ一覧
├── data/repository   リポジトリ
├── domain/logic      イベント処理・区間演算・集計・ストリーク・通知判定（Android非依存）
├── domain/usecase    同期処理・CSV出力
├── worker            WorkManager（定期取得・再通知）
├── notification      通知表示・再通知アクション
├── haptics           完了の触覚（譜面と再生）
└── ui                Compose画面（onboarding / home / timer / calendar / analytics / settings / apps / groups / forest / mascot）
    └── common        画面共通の部品（カード・統計タイル・お知らせ・日付の配色・進捗リング・動きと触覚・時計表記・手動記録ダイアログなど）
```

## 書体

アプリ内の文字は [M PLUS Rounded 1c](https://fonts.google.com/specimen/M+PLUS+Rounded+1c)（Copyright 2016 The Rounded M+ Project Authors、[SIL Open Font License 1.1](app/src/main/assets/licenses/MPLUSRounded1c-OFL.txt)）です。アプリの大きさを抑えるため、JIS 第1・第2水準の文字に絞った Medium と Bold を `app/src/main/res/font/` に入れています。

## スクリーンショット

| ホーム | カレンダー | 分析（ふりかえり） | 学習の足あと | ダークモード |
|---|---|---|---|---|
| ![ホーム](docs/screenshots/02_home.png) | ![カレンダー](docs/screenshots/04_calendar.png) | ![分析](docs/screenshots/06_analytics.png) | ![足あと](docs/screenshots/52_analytics_heatmap.png) | ![ダーク](docs/screenshots/09_home_dark.png) |

| 勉強タイマー | タイマー動作中 | 終了して記録 | 「できた！」画面 | タイマーの Live Update |
|---|---|---|---|---|
| ![タイマー](docs/screenshots/40_timer.png) | ![動作中](docs/screenshots/41_timer_running.png) | ![記録](docs/screenshots/44_timer_finish.png) | ![できた](docs/screenshots/54_record_done.png) | ![通知](docs/screenshots/42_timer_live_update.png) |

| 学習セッション（Live Update） | ウィジェット |
|---|---|
| ![Live Update](docs/screenshots/11_live_update.png) | ![ウィジェット](docs/screenshots/12_widget.png) |

| 応援キャラクター「ともしび」 | 達成した日のホーム |
|---|---|
| ![ともしび](docs/screenshots/16_mascot_moods.png) | ![達成](docs/screenshots/15_home_done.png) |

![タブレット](docs/screenshots/14_tablet_home.png)

### ともしび育成・学習の森

| ホームの育成カード | 学習の森 | アイテム図鑑 | レベルアップ |
|---|---|---|---|
| ![育成カード](docs/screenshots/26_home_growth.png) | ![学習の森](docs/screenshots/28_forest.png) | ![図鑑](docs/screenshots/30_collection.png) | ![レベルアップ](docs/screenshots/33_level_up.png) |

| ともしびの成長（Lv.1〜10） | ともしびの動き（上から、タップ・くすぐり・お祝い・歩く） |
|---|---|
| ![成長](docs/screenshots/20_tomoshibi_levels.png) | ![動き](docs/screenshots/53_tomoshibi_motion.png) |

| ともしびの過ごし方（上から、読書・ノート・お茶・うたた寝・ハイタッチ待ち・起床） | さわったとき（上から、なでる・つぶす・持ち上げる・着地・転がる・ハイタッチ・くすぐり・駆け寄る・輝き） |
|---|---|
| ![過ごし方](docs/screenshots/54_tomoshibi_habits.png) | ![さわる](docs/screenshots/55_tomoshibi_touch.png) |

| 森の発展（Lv.1〜10） | 時間帯 | 季節 |
|---|---|---|
| ![森](docs/screenshots/21_forest_stages.png) | ![時間帯](docs/screenshots/22_forest_time_of_day.png) | ![季節](docs/screenshots/23_forest_seasons.png) |

| 初回案内（既存ユーザー） | ウィジェット |
|---|---|
| ![初回案内](docs/screenshots/25_growth_intro.png) | ![ウィジェット](docs/screenshots/37_widget_tomoshibi.png) |

### 使い始めとふれあい

| 初期設定（目標とアドバイス） | はじめての日のホーム | はじめの一歩の進み具合 |
|---|---|---|
| ![初期設定](docs/screenshots/46_onboarding_goal.png) | ![はじめての日](docs/screenshots/47_home_first_day.png) | ![はじめの一歩](docs/screenshots/50_home_guide_progress.png) |

| ともしびを続けてタップ | 「5分だけ」とタイマーの相棒 | 学習リズムに合わせた通知 |
|---|---|---|
| ![くすぐったい](docs/screenshots/48_mascot_tickle.png) | ![5分だけ](docs/screenshots/49_timer_quick_start.png) | ![学習リズム](docs/screenshots/51_notification_rhythm.png) |

（Robolectric 上で実アプリを起動して撮影したものです。データはテスト用のサンプルです）
