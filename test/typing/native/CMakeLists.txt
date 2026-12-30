cmake_minimum_required(VERSION 3.22)
project(latinime_host_bench)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_BUILD_TYPE Release)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

find_package(JNI REQUIRED)

set(JNI_DIR "${JD}")
set(CMAKE_CURRENT_SOURCE_DIR_SAVED ${CMAKE_CURRENT_SOURCE_DIR})

# Include upstream file list by setting EXT_BUILD and adding subdirectory
set(EXT_BUILD ON CACHE BOOL "" FORCE)
add_subdirectory(${JNI_DIR} ${CMAKE_CURRENT_BINARY_DIR}/latinime_sub)

add_library(latinime_bench SHARED
    ${JNI_DIR}/src/jni_utils.cpp
    ${JNI_DIR}/org_futo_inputmethod_keyboard_ProximityInfo.cpp
    ${JNI_DIR}/org_futo_inputmethod_latin_BinaryDictionary.cpp
    ${JNI_DIR}/org_futo_inputmethod_latin_BinaryDictionaryUtils.cpp
    ${JNI_DIR}/org_futo_inputmethod_latin_DicTraverseSession.cpp
    ${JNI_DIR}/org_futo_inputmethod_latin_xlm_LanguageModel.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/host_jni_onload.cpp
)

target_compile_options(latinime_bench PRIVATE -fexceptions -DHAVE_PTHREAD "SHELL:-include ${CMAKE_CURRENT_SOURCE_DIR}/host_compat.h" -Wno-unused-parameter -Wno-vla-cxx-extension)
target_include_directories(latinime_bench PRIVATE
    ${JNI_DIR}
    ${JNI_DIR}/src
    ${JNI_INCLUDE_DIRS}
)
target_link_libraries(latinime_bench jni_latinime_common_static pthread dl)
