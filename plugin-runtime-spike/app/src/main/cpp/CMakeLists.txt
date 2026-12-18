cmake_minimum_required(VERSION 3.18.1)
project(opexless_exterahook_host LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(exterahook REQUIRED CONFIG)
find_package(lsplant REQUIRED CONFIG)
find_package(shadowhook REQUIRED CONFIG)

add_library(exterahook SHARED host.cpp)

target_link_libraries(exterahook
    PRIVATE
        exterahook::exterahook
        lsplant::lsplant
        lsplant::dex_builder_static
        shadowhook::shadowhook
        log
        z
)
