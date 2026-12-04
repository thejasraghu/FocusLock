# FocusLock release shrinking rules.
# Hilt, Room, WorkManager and Compose ship their own consumer rules; these are extra safety nets.

# Keep the accessibility service and receivers referenced only from the manifest.
-keep class com.focuslock.app.service.FocusAccessibilityService { *; }
-keep class com.focuslock.app.receiver.** { *; }

# Room entities are read reflectively by generated code only, but keep names for readable crash logs.
-keep class com.focuslock.app.data.db.** { *; }

# Hilt workers are created by name through HiltWorkerFactory.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
