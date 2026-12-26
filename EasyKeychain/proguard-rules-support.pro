# Room creates the generated *_Impl database classes by reflection through their default
# constructor. The rule shipped with the Room version WorkManager pulls in only keeps the class,
# and R8 in full mode (the default) then removes the constructor it sees no caller for:
#   java.lang.RuntimeException: Failed to create an instance of class androidx.work.impl.WorkDatabase
# which crashed the release build on startup, in WorkManager's initializer.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
