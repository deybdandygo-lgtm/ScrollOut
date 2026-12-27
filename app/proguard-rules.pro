# ScrollOut R8 / ProGuard keep rules
# Supplements AAR consumer rules from Room, WorkManager, DataStore, Lifecycle, and Compose.

# Preserve source file names and line numbers for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room Database, generated implementation, DAOs, and Entities
-keep class com.personal.LessScreen.data.local.LessScreenDatabase { *; }
-keep class com.personal.LessScreen.data.local.LessScreenDatabase_Impl { *; }
-keep class com.personal.LessScreen.data.local.entity.** { *; }
-keep class com.personal.LessScreen.data.local.dao.** { *; }

# WorkManager workers instantiated reflectively by WorkManager
-keep class com.personal.LessScreen.core.worker.DailySummaryWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Android manifest entry points (defensive keep alongside AAPT2-generated rules)
-keep class com.personal.LessScreen.LessScreenApp { *; }
-keep class com.personal.LessScreen.MainActivity { *; }
-keep class com.personal.LessScreen.core.blocker.ShieldActivity { *; }
-keep class com.personal.LessScreen.core.blocker.AppBlockerService { *; }
