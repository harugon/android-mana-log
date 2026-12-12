# ManaLog: Room / WorkManager はライブラリ側のconsumer rulesで保持されます。
# WorkerはWorkManagerがリフレクションで生成するため保持します。
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# 端末内 AI（ML Kit GenAI / AICore 連携）。AICore とのやり取りで使うクラスを縮小・名前変更から守る
# （ライブラリ側の consumer rules に足りないものがあってもリリース版で動くように、念のため保持する）
-keep class com.google.mlkit.genai.** { *; }
