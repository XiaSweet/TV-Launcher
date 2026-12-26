cmake_minimum_required(VERSION 3.22.1)
project(dtmb_jni C)

# DTMB JNI 桥接库（纯 C，无 STL 依赖）
# 由 app/build.gradle 的 abiFilters 控制，同时编译 armeabi-v7a / arm64-v8a
add_library(dtmb_jni SHARED
        src/main/cpp/dtmb_jni.c
)

# 只链接系统日志/动态加载库
# 注意：minSdk 17（< API 21）时 dlopen/dlsym 在 libdl，必须显式链接。
# pthread 不链：NDK r22+ 已把 pthread 并入 libc（pthread_once 等符号由
# libc.so 导出），sysroot 里的 libpthread.so stub 已删除，
# 显式 -lpthread 会报 "unable to find library -lpthread"。
target_link_libraries(dtmb_jni log dl)