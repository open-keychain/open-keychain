# Documentation for ProGuard:
#   http://developer.android.com/guide/developing/tools/proguard.html
#   http://proguard.sourceforge.net/

-dontnote **

-keepattributes **

-keep class dev.jaonoctus.easykeychain.** { *; }

# The Parcelables of the OpenPGP and SSH APIs are sent to other apps in Intents, which carry the
# class name. Clients have their own copy of these classes and look them up by that name.
-keep class org.openintents.** { *; }

# mime4j looks up its MessageServiceFactory by name
-keepnames class org.apache.james.mime4j.**

# fix bug, see https://github.com/BelooS/ChipsLayoutManager/issues/31
-dontwarn com.beloo.widget.chipslayoutmanager.Orientation
