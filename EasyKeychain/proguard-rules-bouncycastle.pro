-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }

# The provider finds many of its classes by name
-keepnames class org.bouncycastle.** { *; }

-dontwarn javax.naming.**
