cmake_minimum_required(VERSION 3.22.1)
project(dtmb_jni C)

# DTMB JNI 桥接库（纯 C，无 STL 依赖）
# 由 app/build.gradle 的 abiFilters 控制，同时编译 armeabi-v7a / arm64-v8a
add_library(dtmb_jni SHARED
        src/main/cpp/dtmb_jni.c
)

# 只链接系统日志库
# 注意：minSdk 17（< API 21）时 dlopen/dlsym 在 libdl、pthread 在 libpthread，
# 必须显式链接；高版本上它们是空壳，多链接无副作用。
target_link_libraries(dtmb_jni log dl pthread)