# U-App loads components reflectively. Keep the optional SDK when present,
# without suppressing diagnostics for app classes or unrelated libraries.
-keep class com.umeng.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod


# WorkManager instantiates input mergers and Glance session workers by reflection.
# R8 full mode can retain the class name while removing the constructor.
-keep class * extends androidx.work.InputMerger {
    public <init>();
}
-keep class androidx.glance.session.SessionWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
