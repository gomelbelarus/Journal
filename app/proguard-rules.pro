# Keep only manifest entrypoints for Android runtime; obfuscate internal members & packages
-keep class my.journal.MainActivity { public <init>(); }
-keep class my.journal.tile.JournalTileService { public <init>(); }
-keep class my.journal.update.InstallReceiver { public <init>(); }

# Aggressive R8 obfuscation & repackaging (hides internal package names and source files)
-repackageclasses ''
-allowaccessmodification
-renamesourcefileattribute ""

# Strip debug/info log calls from release bytecode
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static boolean isLoggable(java.lang.String, int);
}

# ZXing: генерация QR-кода в PNG-отчёте
-dontwarn com.google.zxing.**
