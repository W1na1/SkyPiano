# ---- kotlinx.serialization 保留规则 ----
# 保护 Song / Note / RemoteSheet / RemoteIndex 等 @Serializable 模型，
# 防止 R8 混淆后无法读写本地已保存的曲谱 JSON 与在线索引。
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.skypiano.model.**$$serializer { *; }
-keepclassmembers class com.skypiano.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.skypiano.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
