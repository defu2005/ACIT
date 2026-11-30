include(FetchContent)

if(POLICY CMP0135)
    cmake_policy(SET CMP0135 NEW)
endif()
FetchContent_Declare(acit_libyuv
    URL https://chromium.googlesource.com/libyuv/libyuv/+archive/a149f27525784c9f820a2ff0a536a72cec24e73c.tar.gz
    URL_HASH SHA256=cf747a8bd5c94f0564002adec4a5578a1ef11cf69ba0824162b3d41696d13cb4
)
FetchContent_GetProperties(acit_libyuv)
if(NOT acit_libyuv_POPULATED)
    FetchContent_Populate(acit_libyuv)
    set(LIBYUV_DISABLE_JPEG ON)
    add_subdirectory("${acit_libyuv_SOURCE_DIR}" "${acit_libyuv_BINARY_DIR}" EXCLUDE_FROM_ALL)
endif()
