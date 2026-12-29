-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.data.remote.dto.** { *; }
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.domain.backup.** { *; }
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.domain.update.** { *; }
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.domain.translation.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class dev.ffmpegkit.llama.** { *; }
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.domain.model.SavedExploreQuery { *; }
-keep,allowobfuscation,allowshrinking class com.hentaichan.app.domain.model.SavedTagChip { *; }
-keep class com.hentaichan.app.data.local.AppDatabase* { *; }
-keepclassmembers class com.hentaichan.app.** {
    *** Companion;
    *** serializer();
}
