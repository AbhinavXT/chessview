# kotlinx.serialization: keep generated serializers and companions of @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.abhinavxt.chessview.**$$serializer { *; }
# Room: generated *_Impl classes are loaded reflectively by name.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
