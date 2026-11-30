cmake_minimum_required(VERSION 3.22)
project(acit LANGUAGES CXX)

add_library(acit_core STATIC core/src/session.cpp)
target_include_directories(acit_core PUBLIC core/include)
target_compile_features(acit_core PUBLIC cxx_std_20)
set_target_properties(acit_core PROPERTIES POSITION_INDEPENDENT_CODE ON)

if(ANDROID)
    option(ACIT_BUILD_ANDROID_BRIDGE "Build the Android playback bridge" ON)
    if(ACIT_BUILD_ANDROID_BRIDGE)
        include(cmake/Libyuv.cmake)
        add_library(acit_android SHARED android/app/src/main/cpp/bridge.cpp android/app/src/main/cpp/yuv.cpp)
        target_include_directories(acit_android PRIVATE "${acit_libyuv_SOURCE_DIR}/include")
        target_link_libraries(acit_android PRIVATE acit_core yuv jnigraphics)
    endif()
else()
    enable_testing()
    add_executable(acit_core_test tests/session_test.cpp)
    target_link_libraries(acit_core_test PRIVATE acit_core)
    add_test(NAME session COMMAND acit_core_test)

    add_executable(acit_frame_consumer tools/frame_consumer.cpp)
    target_link_libraries(acit_frame_consumer PRIVATE acit_core)
    find_package(Python3 COMPONENTS Interpreter)
    if(Python3_FOUND)
        add_test(NAME camera_lab_evidence
            COMMAND "${Python3_EXECUTABLE}" "${CMAKE_CURRENT_SOURCE_DIR}/tests/camera_lab_test.py")
        add_test(NAME android_soak_evidence
            COMMAND "${Python3_EXECUTABLE}" "${CMAKE_CURRENT_SOURCE_DIR}/tests/android_soak_evidence_test.py")
    endif()
    find_program(FFMPEG ffmpeg)
    if(Python3_FOUND AND FFMPEG)
        add_test(NAME media_delivery
            COMMAND "${Python3_EXECUTABLE}" "${CMAKE_CURRENT_SOURCE_DIR}/tests/media_delivery.py"
                    "${FFMPEG}" "$<TARGET_FILE:acit_frame_consumer>")
        set_tests_properties(media_delivery PROPERTIES TIMEOUT 30)
    endif()
endif()
