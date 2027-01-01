# CI・リリース・配信

ビルドの自動確認から、リリースの作成、端末への配信までの手順です。アプリの紹介は [README](../README.md) にあります。

## CI

`.github/workflows/ci.yml` で、main への push・プルリクエストごと（と手動実行）に **単体テスト・画面テスト → Lint → 未署名リリースAPK** を作成し、検証専用の未署名APK（インストール不可）とテストレポート・スクリーンショットを Artifacts に保存します（リポジトリは読むだけ）。プルリクエストでは、ビルドの設定・縮小の規則・部品の版・`.github` を変えたときだけリリースAPKを作り、縮小で端末内AIの部品が消えていないかを確かめます。作業ブランチへの push だけでは動きません。

## リリース

リリース（GitHub Releases に APK・`SHA256SUMS.txt`・`update.json` を添付）は `.github/workflows/release.yml` が、次のいずれかで作成します。

- main への push：自動で作成します。バージョンは `1.4.<Release ワークフローの実行番号>`、タグは `v1.4.<実行番号>` です
- タグを push：`git tag v1.0.1 && git push origin v1.0.1`
- 手動実行：Actions → Release → Run workflow で「バージョン」に `1.0.1` などを入力

versionName はタグ（または入力したバージョン）、versionCode は 2025-01-01 00:00 UTC からの分数です（CI もリリースも同じ決め方なので、後から作ったものほど大きく、v1.3.0 までの版の上にも入れられます）。

リリースは下書きで作り、添付が3つそろってから公開します。公開済みの最新リリースより versionCode が小さいとき、APK の署名が下の証明書と違うとき、縮小で端末内AIの部品が消えているとき（`.github/ci/check_release_apk.py`）は公開しません。

## クラッシュ報告（任意）

リリースビルドで Sentry を使う場合は、手元の `local.properties` に `sentry.dsn` を設定するか、環境変数 `SENTRY_DSN` を渡します。両方ある場合は `local.properties` が優先されます。GitHub Actions では Settings → Secrets and variables → Actions → **Secrets** に `SENTRY_DSN` を登録します。未設定の場合と debug ビルドでは報告しません。

有効な場合、クラッシュ情報（例外やスタックトレース、端末・アプリの情報を含む）が Sentry に送られます。個人情報の自動送信とパフォーマンス計測は無効です。エラーの内容によってはデータが含まれる可能性があります。

## 自動アップデート

[cloudflare-worker-android-update-platform](https://github.com/harugon/cloudflare-worker-android-update-platform) の配信 Worker（Cloudflare Workers）から、GitHub Releases の最新版を自動で入れます（`updater` モジュール）。Worker はビルドをせず、このリポジトリの最新リリースを読んで中継するだけです。

- 使うには、リポジトリの Settings → Secrets and variables → Actions → **Variables** に `MANALOG_UPDATE_BASE_URL`（例：`https://<Worker の名前>.<サブドメイン>.workers.dev`。末尾に `/api/v1` などは付けません）を登録します。アプリは `GET <URL>/manalog.json` で最新版を確かめ、`GET <URL>/manalog.apk`（JSON の `downloadUrl`）でダウンロードします。手元のビルドでは `./gradlew assembleRelease -Pmanalog.updateBaseUrl=…` で渡します。
- URL を渡さないビルド、debug ビルドでは自動アップデートは動きません。
- 端末では、設定 → アップデート で「この提供元のアプリを許可」をオンにします。Worker がアクセストークン（`ACCESS_TOKEN`）を求める設定のときだけ、同じ画面でトークンを登録します（`Authorization: Bearer` で送ります）。
- **通信先は設定された配信コントローラーと Sentry のホストです。** `app/build.gradle.kts` がそれぞれのホストだけを許す `network_security_config.xml` を作り、ほかの宛先（ML Kit の利用状況ログ送信など）との HTTPS はすべて失敗します。Worker の `BASE_URL` も同じホストにしてください（`downloadUrl` が同じホストでないと拒否します）。
- 送るのは更新の確認とダウンロードのリクエストと（登録したときだけ）アクセストークンで、学習記録は送りません。端末側では、JSON の `versionCode` が今の版より大きいときだけ更新し、`sha256`・署名証明書が JSON に入っていれば照合し、APK 自身の署名がインストール済みの版と同じことも必ず確かめてから入れます。

## 署名鍵

v1.4.11 で署名鍵をローテーションし、v1.4.12 で旧鍵の Lineage 権限をすべて無効化しました。旧鍵は公開済みとして扱い、再利用しません。未移行の端末の旧署名版は信頼せず、移行済みの端末は新鍵で更新を続けてください。

正式リリースは GitHub Actions の Secrets（`RELEASE_KEYSTORE_BASE64`・`RELEASE_STORE_PASSWORD`・`RELEASE_KEY_ALIAS`・`RELEASE_KEY_PASSWORD`）と Variables（`MANALOG_SIGNING_LINEAGE_BASE64`・`MANALOG_SIGNING_CERT_SHA256`）を利用して署名します。最終 Lineage を維持し、秘密鍵・パスワードはコミットしないでください。

現在の証明書の SHA-256：`29:5D:F9:89:4D:6C:FC:CC:AB:EF:CB:87:B8:DC:55:69:0C:A8:DC:00:09:9F:CA:7B:AE:8E:33:9B:D0:73:3C:E5`
