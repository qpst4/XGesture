cmake_minimum_required(VERSION 3.22.1)
project(xgesture_touch_takeover LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(
    xgesture_touch_takeover
    SHARED
    touchtakeover/relay_device.cpp
    touchtakeover/touch_gate.cpp
    touchtakeover/evdev_loop.cpp
    touchtakeover/jni_bridge.cpp
)

target_include_directories(
    xgesture_touch_takeover
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/touchtakeover
)

target_compile_options(
    xgesture_touch_takeover
    PRIVATE
    -Wall
    -Wextra
    -Wno-unused-parameter
    -O2
)

find_library(log-lib log)

target_link_libraries(
    xgesture_touch_takeover
    PRIVATE
    ${log-lib}
)
