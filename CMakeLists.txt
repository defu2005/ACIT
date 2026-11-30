cmake_minimum_required(VERSION 3.22)
project(acit LANGUAGES CXX)

add_library(acit_core STATIC core/src/session.cpp)
target_include_directories(acit_core PUBLIC core/include)
target_compile_features(acit_core PUBLIC cxx_std_20)
set_target_properties(acit_core PROPERTIES POSITION_INDEPENDENT_CODE ON)

if(ANDROID)
    add_library(acit_android SHARED android/app/src/main/cpp/bridge.cpp)
    target_link_libraries(acit_android PRIVATE acit_core)
else()
    enable_testing()
    add_executable(acit_core_test tests/session_test.cpp)
    target_link_libraries(acit_core_test PRIVATE acit_core)
    add_test(NAME session COMMAND acit_core_test)

    add_executable(acit_frame_consumer tools/frame_consumer.cpp)
    target_link_libraries(acit_frame_consumer PRIVATE acit_core)
    find_package(Python3 COMPONENTS Interpreter)
    find_program(FFMPEG ffmpeg)
    if(Python3_FOUND AND FFMPEG)
        add_test(NAME media_delivery
            COMMAND "${Python3_EXECUTABLE}" "${CMAKE_CURRENT_SOURCE_DIR}/tests/media_delivery.py"
                    "${FFMPEG}" "$<TARGET_FILE:acit_frame_consumer>")
        set_tests_properties(media_delivery PROPERTIES TIMEOUT 30)
    endif()
endif()
