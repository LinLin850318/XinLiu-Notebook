# 心流手记 R8 规则
# 数据模型全部走直接引用（无反射），无需 keep；仅为兼容性保留 JSON 与协程入口。
-keep class org.json.** { *; }
-dontwarn org.json.**

-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# Compose 运行时由官方 aar 自带规则，无需额外 keep。
# moyun-ui 共享库通过 consumer-rules.pro 自带 keep 规则。

# 实况通知 IslandSDK：Binder / Parcelable 反射字段，避免 R8 裁剪
-keep class com.spark.noticeflow.sdk.** { *; }
-dontwarn com.spark.noticeflow.sdk.**

# ML Kit OCR / CameraX：官方 consumer 规则已覆盖，这里只兜底任务回调类
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_vision_text_chinese.** { *; }
-dontwarn com.google.android.gms.internal.mlkit_vision_text_chinese.**
-dontwarn com.google.android.odml.**

# 墨韵文库已直接并入 app：数据模型与 SQLite 层保留字段名，便于排障
-keep class com.notebook.dlam.literature.data.model.** { *; }
-keep class com.notebook.dlam.literature.data.db.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.xml.**
