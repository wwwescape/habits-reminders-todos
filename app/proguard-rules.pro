-keepattributes SourceFile,LineNumberTable
# Line numbers stay for readable crash stack traces; the source file names themselves don't
# need to ship.
-renamesourcefileattribute SourceFile

# Glance widget actions are created by class name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
