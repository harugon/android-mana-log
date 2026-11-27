# ManaLog: Room / WorkManager はライブラリ側のconsumer rulesで保持されます。
# WorkerはWorkManagerがリフレクションで生成するため保持します。
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
