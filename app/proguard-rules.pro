# libtorrent4j calls back into Java from native code (SWIG): keep its classes and their members.
-keep class org.libtorrent4j.** { *; }
-dontwarn org.libtorrent4j.**
