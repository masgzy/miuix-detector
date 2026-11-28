# The release build ships unobfuscated on purpose: the bundled miuix classes must keep
# their original names so that miuix-detector detects *itself* through the same signature
# chain as every other app (no self-package special-casing anywhere).
#
# Belt and braces: if someone rebuilds this project with R8/minification enabled, these
# rules preserve the library-intrinsic names that the detection engine looks for.
-keep class top.yukonga.miuix.kmp.** { *; }
-dontwarn top.yukonga.miuix.kmp.**
