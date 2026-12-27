# Keep original names while allowing R8 to shrink and optimize code.
-dontobfuscate

# Preserve wireless setup, including the NSD listeners and service callbacks.
-keep class io.github.june2358.seekerbattery.adbsetup.** { *; }

# Conscrypt 2.5.3 references these types only in its legacy Android socket adapters.
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl

# Fail if an excluded table ever becomes reachable.
-checkdiscard class org.bouncycastle.pqc.crypto.picnic.LowmcConstants* { *; }
