# ManaLog: Room / WorkManager はライブラリ側のconsumer rulesで保持されます。
# WorkerはWorkManagerがリフレクションで生成するため保持します。
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# ML Kit は起動時に ComponentRegistrar の実装を名前で探し、引数なしのコンストラクタで作る。
# firebase-components の規則はクラス名しか守らず、R8 がコンストラクタを消すと ML Kit の部品が登録されない。
# その場合 Generation.getClient() が必ず失敗し、どの端末でも AI が使えなくなる（v1.4.5 までのリリース版で起きていた）。
# リリース APK に残っていることは .github/ci/check_release_apk.py で確かめる
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }

# 端末内 AI（ML Kit GenAI / AICore 連携）。AICore とのやり取りで使うクラスを縮小・名前変更から守る
# （ライブラリ側の consumer rules に足りないものがあってもリリース版で動くように、念のため保持する）
-keep class com.google.mlkit.genai.** { *; }
