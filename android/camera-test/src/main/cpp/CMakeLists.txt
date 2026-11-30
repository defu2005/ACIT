cmake_minimum_required(VERSION 3.22.1)
project(acit_camera_test LANGUAGES CXX)

set(ACIT_BUILD_ANDROID_BRIDGE OFF)
add_subdirectory(../../../../../ acit)
add_library(acit_camera_test SHARED ndk_camera.cpp)
target_link_libraries(acit_camera_test PRIVATE acit_core android camera2ndk mediandk)
