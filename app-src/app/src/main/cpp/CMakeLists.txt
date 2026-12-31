# Yiayia Says speech native library: vendored whisper.cpp + a small JNI wrapper.
# Mirrors the proven build from whisper.cpp/examples/whisper.android (compile the
# whisper sources + ggml via FetchContent + a JNI file into one shared library),
# trimmed to a single shared library (built per ABI: arm64-v8a phones + x86_64 emulators).
cmake_minimum_required(VERSION 3.14)
project(yiayia_says_speech)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_C_STANDARD 11)

# --- Optimize the Debug configuration too ------------------------------------
# AGP configures native code as CMake "Debug" for debug APKs, whose default
# flags carry no -O (i.e. -O0). ggml — the FetchContent target holding all of
# whisper's GEMM/quantization compute kernels — did NOT inherit the -O3 that
# yiayia_says_speech sets further down, so at -O0 inference ran ~18x slower than
# real time on a phone (29.9 s for 1.68 s of audio, measured on v0.5.2).
# Raising the Debug flags to -O3 optimizes ggml in every ABI; release builds
# were already -O3 via CMAKE_C_FLAGS_RELEASE. -g keeps symbols for ndk-stack
# (AGP strips them from the packaged APK anyway).
set(CMAKE_C_FLAGS_DEBUG   "-O3 -g")
set(CMAKE_CXX_FLAGS_DEBUG "-O3 -g")

# Vendored whisper.cpp source tree (sits next to this CMakeLists.txt).
set(WHISPER_LIB_DIR ${CMAKE_CURRENT_SOURCE_DIR}/whisper.cpp)

# Read the whisper.cpp version for the WHISPER_VERSION define (same trick as the example).
file(READ "${WHISPER_LIB_DIR}/CMakeLists.txt" MAIN_CMAKE_CONTENT)
string(REGEX MATCH "project\\(\"whisper\\.cpp\" VERSION ([0-9]+\\.[0-9]+\\.[0-9]+)\\)" VERSION_MATCH "${MAIN_CMAKE_CONTENT}")
if(CMAKE_MATCH_1)
    set(WHISPER_VERSION ${CMAKE_MATCH_1})
else()
    set(WHISPER_VERSION "unknown")
endif()
message(STATUS "Whisper version: ${WHISPER_VERSION}")

# --- Vulkan GPU acceleration: intentionally OFF ------------------------------
# Removed in v0.14.1 (APK size audit): whisper_jni.cpp forces CPU-only inference
# (use_gpu=false — the Vulkan backend returned rc=0 but corrupted segment text on
# Adreno GPUs), so libggml-vulkan.so was ~44.5 MB of dead weight PER ABI in the
# APK, plus the whole Vulkan SDK / SPIRV-Headers / shaders-gen host-toolchain
# build machinery that only existed to produce it. Kept as an explicit OFF with
# FORCE so a stale CMakeCache from the ON era can't sneak the backend back in.
# If GPU acceleration is ever revisited, restore the block from git history —
# and the JNI must stop forcing CPU-only first.
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)

# ggml from the vendored tree (no download) — exactly as the official example does.
include(FetchContent)
FetchContent_Declare(ggml SOURCE_DIR ${WHISPER_LIB_DIR}/ggml)
FetchContent_MakeAvailable(ggml)

# Force -O3 onto ggml's compute targets directly. ggml-base + the CPU backend
# hold whisper's GEMM/quantization hot loops — the code that actually does the
# math. In a debug APK AGP configures CMake as Debug with empty flags (-O0), and
# ggml sets no -O of its own, so these kernels compiled unoptimized and inference
# ran ~18x slower than real time (29.9 s for 1.68 s of audio, v0.5.2). A plain
# set(CMAKE_C_FLAGS_DEBUG) did not reliably reach this FetchContent subproject, so
# append -O3 per-target instead: target_compile_options lands after the build-type
# flags, so it wins even if propagation is unreliable. Release builds already -O3.
foreach(_gg_tgt ggml ggml-base ggml-cpu)
    if(TARGET ${_gg_tgt})
        target_compile_options(${_gg_tgt} PRIVATE -O3)
    endif()
endforeach()

find_library(LOG_LIB log)

set(SOURCE_FILES
    ${WHISPER_LIB_DIR}/src/whisper.cpp
    ${WHISPER_LIB_DIR}/src/aneforge/whisper-aneforge.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/whisper_jni.cpp
)

add_library(yiayia_says_speech SHARED ${SOURCE_FILES})

target_compile_definitions(yiayia_says_speech PRIVATE
    WHISPER_VERSION="${WHISPER_VERSION}"
    GGML_USE_CPU
)
target_compile_options(yiayia_says_speech PRIVATE -O3)

target_link_libraries(yiayia_says_speech
    ${LOG_LIB}
    android
    ggml
)

target_include_directories(yiayia_says_speech PRIVATE
    ${WHISPER_LIB_DIR}
    ${WHISPER_LIB_DIR}/src
    ${WHISPER_LIB_DIR}/include
    ${WHISPER_LIB_DIR}/ggml/include
    ${WHISPER_LIB_DIR}/ggml/src
    ${WHISPER_LIB_DIR}/ggml/src/ggml-cpu
)