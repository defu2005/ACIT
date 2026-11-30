include(FetchContent)

if(POLICY CMP0135)
    cmake_policy(SET CMP0135 NEW)
endif()
FetchContent_Declare(acit_libyuv
    # Gitiles emits a varying compressed archive for the same tree.
    # This mirror archive was compared byte for byte by extracted file.
    URL https://codeload.github.com/lemenkov/libyuv/tar.gz/a149f27525784c9f820a2ff0a536a72cec24e73c
    URL_HASH SHA256=6ec6b206f5fd811c77b0133653ce7dc26fb923ea7b7b43b56566e6f3eae33a5a
)
FetchContent_GetProperties(acit_libyuv)
if(NOT acit_libyuv_POPULATED)
    FetchContent_Populate(acit_libyuv)
    set(LIBYUV_DISABLE_JPEG ON)
    if(ANDROID AND CMAKE_CXX_COMPILER_ID STREQUAL "Clang" AND CMAKE_CXX_COMPILER_VERSION VERSION_LESS 19)
        # NDK r27 passes libyuv's C probe but cannot compile its C++ SME kernels.
        set(CAN_COMPILE_SME FALSE)
    endif()
    add_subdirectory("${acit_libyuv_SOURCE_DIR}" "${acit_libyuv_BINARY_DIR}" EXCLUDE_FROM_ALL)
endif()
