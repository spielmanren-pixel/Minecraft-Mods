-keep class dev.matchpoint.Matchpoint { *; }
-keep class dev.matchpoint.client.MatchpointClient { *; }
-keep class dev.matchpoint.mixin.** { *; }
-keep class dev.matchpoint.client.mixin.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,NestHost,NestMembers,Record,PermittedSubclasses
-keepclassmembers enum dev.matchpoint.** { public static **[] values(); public static ** valueOf(java.lang.String); }
-keepclassmembers class dev.matchpoint.** { !static !transient <fields>; }
-dontwarn **
-ignorewarnings

