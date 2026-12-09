# Release builds drop every Log.v, Log.d and Log.i call, the app's and its libraries', so a debug log that names
# a track or quotes lyrics cannot ship. Warnings and errors stay. The checkReleaseLogs task fails the release
# build if one of the three survives.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
