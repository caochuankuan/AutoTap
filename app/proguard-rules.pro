# Keep Shizuku.newProcess(...) which is invoked via reflection in ShizukuAutomationBackend.
-keepclassmembers class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
-keep class moe.shizuku.server.** { *; }

# Keep Shizuku UserService, Root app_process daemon, and AIDL interface.
-keep class com.autotap.app.service.** { *; }
-keep class com.autotap.app.backend.PrivilegedUiEngine { *; }
