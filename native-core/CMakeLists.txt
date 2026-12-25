cmake_minimum_required(VERSION 3.16)
project(jsonic_native_core VERSION 3.10.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(jsonic_elliott STATIC
    src/jsonic_elliott.cpp
)
target_include_directories(jsonic_elliott PUBLIC
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)
if(MSVC)
    target_compile_options(jsonic_elliott PRIVATE /W4 /O2)
else()
    target_compile_options(jsonic_elliott PRIVATE -Wall -Wextra -Wpedantic -O3)
endif()

enable_testing()
add_executable(test_jsonic_core tests/test_core.cpp)
target_link_libraries(test_jsonic_core PRIVATE jsonic_elliott)
add_test(NAME jsonic_core_unit_tests COMMAND test_jsonic_core)
