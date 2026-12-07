cmake_minimum_required(VERSION 3.18)
project(keyflaw_newton LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(BOX2D_SOURCE_DIR "" CACHE PATH "Path to the pinned Box2D v2.4.2 source checkout")
option(NEWTON_BUILD_TESTS "Build host-side Newton regression tests" ON)

if(NOT EXISTS "\${BOX2D_SOURCE_DIR}/src/CMakeLists.txt")
    message(FATAL_ERROR "BOX2D_SOURCE_DIR must point to the Box2D v2.4.2 checkout")
endif()

set(BOX2D_BUILD_UNIT_TESTS OFF CACHE BOOL "" FORCE)
set(BOX2D_BUILD_TESTBED OFF CACHE BOOL "" FORCE)
set(BOX2D_BUILD_DOCS OFF CACHE BOOL "" FORCE)
set(BOX2D_USER_SETTINGS OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
add_subdirectory("\${BOX2D_SOURCE_DIR}" "\${CMAKE_CURRENT_BINARY_DIR}/box2d")

add_library(newton_core STATIC
    src/NewtonWorld.cpp
)
target_include_directories(newton_core
    PUBLIC "\${CMAKE_CURRENT_SOURCE_DIR}/include"
)
target_link_libraries(newton_core PUBLIC box2d)
target_compile_features(newton_core PUBLIC cxx_std_17)
set_target_properties(newton_core PROPERTIES POSITION_INDEPENDENT_CODE ON)

if(ANDROID)
    add_library(keyflaw_newton SHARED
        src/NewtonJni.cpp
    )
    target_include_directories(keyflaw_newton PRIVATE
        "\${CMAKE_CURRENT_SOURCE_DIR}/include"
    )
    target_link_libraries(keyflaw_newton PRIVATE newton_core box2d log)
    target_compile_options(keyflaw_newton PRIVATE -Wall -Wextra -Werror=return-type)
    set_target_properties(keyflaw_newton PROPERTIES
        OUTPUT_NAME "keyflaw_newton"
        CXX_VISIBILITY_PRESET hidden
        VISIBILITY_INLINES_HIDDEN YES
    )
endif()

if(NEWTON_BUILD_TESTS AND NOT ANDROID)
    enable_testing()
    add_executable(newton_world_tests tests/NewtonWorldTests.cpp)
    target_link_libraries(newton_world_tests PRIVATE newton_core)
    add_test(NAME newton_world_tests COMMAND newton_world_tests)
endif()
