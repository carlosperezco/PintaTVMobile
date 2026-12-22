# Biblioteca nativa de la app: núcleo compartido + puente JNI.
cmake_minimum_required(VERSION 3.22.1)
project(vtvandroid CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
add_compile_options(-Wall -Wextra)

if(NOT VTV_CORE_DIR OR NOT EXISTS "${VTV_CORE_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "No se encuentra el núcleo en '${VTV_CORE_DIR}'. Revise vtvCoreDir en gradle.properties.")
endif()

add_subdirectory(${VTV_CORE_DIR} ${CMAKE_CURRENT_BINARY_DIR}/vtvcore)

add_library(vtvandroid SHARED jni_bridge.cpp)
target_link_libraries(vtvandroid PRIVATE vtvcore vtvreceivers android log)
