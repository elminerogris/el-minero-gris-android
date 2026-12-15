# Reglas R8 / ProGuard para MinerGris (Gris Systems)

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Puente JavaScript <-> Android WebView (@JavascriptInterface)
-keepclassmembers class com.elminerogris.agente.MainActivity$EmgAndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep public class com.elminerogris.agente.MainActivity$EmgAndroidBridge { *; }

# Componentes declarados en AndroidManifest.xml y WorkManager
-keep public class com.elminerogris.agente.MainActivity { *; }
-keep public class com.elminerogris.agente.AgentService { *; }
-keep public class com.elminerogris.agente.BootReceiver { *; }
-keep public class com.elminerogris.agente.ServiceWatchdogReceiver { *; }
-keep public class com.elminerogris.agente.AgentWatchdogWorker { *; }
-keep public class com.elminerogris.agente.UpdateManager { *; }

# OkHttp3 / Okio (suprimir warnings opcionales de plataforma JVM)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
