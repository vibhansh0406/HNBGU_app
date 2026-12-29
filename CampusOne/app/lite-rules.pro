# Discard unreachable libraries and unused icons. Preserve persisted worker
# names, generated serializers, Room adapters and all application entry points.
-dontobfuscate
-dontoptimize
-keep class in.campusone.app.** { *; }
-keepattributes EnclosingMethod,InnerClasses,Signature,*Annotation*
