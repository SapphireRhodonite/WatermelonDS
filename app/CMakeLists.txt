cmake_minimum_required(VERSION 3.4.1)
if (POLICY CMP0079)
    cmake_policy(SET CMP0079 NEW)
endif()

project(melonDS-android-frontend)

add_compile_definitions(MELONDS_GL_HEADER=<GLES3/gl32.h>)
add_compile_definitions(EGL_EGLEXT_PROTOTYPES)

if (MELONDS_ANDROID_DEBUG_BUILD)
    add_compile_definitions(MELONDS_ANDROID_DEBUG_BUILD=1)
else()
    add_compile_definitions(MELONDS_ANDROID_DEBUG_BUILD=0)
    get_filename_component(ANDROID_REPO_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/.." REALPATH)
    add_compile_options(
            "-ffile-prefix-map=${ANDROID_REPO_ROOT}=/src/watermelonds"
            "-ffile-prefix-map=${ANDROID_NDK}=/ndk")
endif()

option(MELONDS_ENABLE_ADRENOTOOLS "Enable libadrenotools custom Adreno Vulkan driver support" OFF)

include(archive-native.cmake)

set(BUILD_QT_SDL OFF)
set(ENABLE_GDBSTUB OFF)

set(ANDROID_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp")
set(CORE_LIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../melonDS-android-lib")
set(VULKAN_SPIRV_REGEN_SCRIPT "${CMAKE_CURRENT_SOURCE_DIR}/../scripts/regenerate_vulkan_spirv.sh")
set(LIBRASHADER_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/build/generated/librashader")
set(LIBRASHADER_INCLUDE_DIR "${LIBRASHADER_ROOT}/include")
set(LIBRASHADER_LIBRARY "${LIBRASHADER_ROOT}/jniLibs/${ANDROID_ABI}/liblibrashader.so")

set(MELONDS_HAS_ADRENOTOOLS OFF)
if (MELONDS_ENABLE_ADRENOTOOLS AND ANDROID_ABI STREQUAL "arm64-v8a")
    include(FetchContent)
    FetchContent_Declare(
            libadrenotools
            GIT_REPOSITORY https://github.com/bylaws/libadrenotools.git
            GIT_TAG 8fae8ce254dfc1344527e05301e43f37dea2df80
            GIT_SHALLOW TRUE
            GIT_SUBMODULES_RECURSE TRUE
    )
    set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
    FetchContent_MakeAvailable(libadrenotools)
    set(MELONDS_HAS_ADRENOTOOLS ON)
endif()

if (NOT EXISTS "${LIBRASHADER_INCLUDE_DIR}/librashader.h" OR NOT EXISTS "${LIBRASHADER_LIBRARY}")
    message(FATAL_ERROR "librashader artifacts are missing. Run ./gradlew :app:buildLibrashaderAndroid first; Gradle builds the pinned source with Rust/cargo and the Android NDK.")
endif()

add_library(librashader SHARED IMPORTED GLOBAL)
set_target_properties(librashader PROPERTIES
        IMPORTED_LOCATION "${LIBRASHADER_LIBRARY}"
        INTERFACE_INCLUDE_DIRECTORIES "${LIBRASHADER_INCLUDE_DIR}")
add_compile_definitions(MELONDS_HAS_LIBRASHADER=1)

set(VULKAN_SHADER_SOURCES
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_CaptureLineExportShader.comp"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterShader.vert"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterShader.frag"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsNoColorShader.frag"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsClearShader.frag"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsFinalShader.vert"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsEdgeShader.frag"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsEdgeFogShader.frag"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsFogShader.frag"
        "${ANDROID_CPP_DIR}/renderer/VulkanFaithfulShader.comp"
        "${ANDROID_CPP_DIR}/renderer/VulkanFaithfulObjScanlineShader.comp"
        "${ANDROID_CPP_DIR}/renderer/VulkanRenderer3dNativeProjectionShader.comp"
        "${ANDROID_CPP_DIR}/renderer/VulkanSurfacePresenter.vert"
        "${ANDROID_CPP_DIR}/renderer/VulkanSurfacePresenter.frag"
)

set(VULKAN_SHADER_HEADERS
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_CaptureLineExportShaderData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterShaderVertexData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterDirectShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateToonShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulatePlainShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateOpaqueAlphaToonShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterNoFragDepthDirectFastModulateOpaqueAlphaPlainShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsRasterFragmentDepthDirectFastModulatePlainShaderFragmentData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsNoColorShaderData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsClearShaderData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsFinalShaderVertexData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsEdgeShaderData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsEdgeFogShaderData.h"
        "${CORE_LIB_DIR}/src/GPU3D_Vulkan_GraphicsFogShaderData.h"
        "${ANDROID_CPP_DIR}/renderer/VulkanFaithfulShaderData.h"
        "${ANDROID_CPP_DIR}/renderer/VulkanFaithfulObjScanlineShaderData.h"
        "${ANDROID_CPP_DIR}/renderer/VulkanRenderer3dNativeProjectionShaderData.h"
        "${ANDROID_CPP_DIR}/renderer/VulkanSurfacePresenterVertexShaderData.h"
        "${ANDROID_CPP_DIR}/renderer/VulkanSurfacePresenterFragmentShaderData.h"
)

if (CMAKE_HOST_WIN32)
    set(MELON_BASH "C:/Program Files/Git/bin/bash.exe")
else()
    set(MELON_BASH bash)
endif()
add_custom_command(
        OUTPUT ${VULKAN_SHADER_HEADERS}
        COMMAND "${CMAKE_COMMAND}" -E env "ANDROID_NDK_HOME=${ANDROID_NDK}"
                "${MELON_BASH}" "${VULKAN_SPIRV_REGEN_SCRIPT}"
        DEPENDS "${VULKAN_SPIRV_REGEN_SCRIPT}" ${VULKAN_SHADER_SOURCES}
        WORKING_DIRECTORY "${CMAKE_CURRENT_SOURCE_DIR}/.."
        COMMENT "Regenerating Vulkan SPIR-V headers"
        VERBATIM
)

add_custom_target(regenerate_vulkan_spirv_headers DEPENDS ${VULKAN_SHADER_HEADERS})

add_subdirectory("${CORE_LIB_DIR}" ./melonDS-android-lib)
if (TARGET core)
    add_dependencies(core regenerate_vulkan_spirv_headers)

    if (CMAKE_CXX_COMPILER_ID STREQUAL "Clang")
        target_compile_options(core PRIVATE
                "$<$<AND:$<CONFIG:RelWithDebInfo>,$<COMPILE_LANGUAGE:CXX>>:-O3>"
                "$<$<AND:$<CONFIG:RelWithDebInfo>,$<COMPILE_LANGUAGE:CXX>>:-flto=full>")
    endif()
    target_compile_definitions(core PUBLIC VK_NO_PROTOTYPES)
    if (NOT MELONDS_ENABLE_ADRENOTOOLS)
        target_compile_definitions(core PRIVATE MELONDS_SYSTEM_VULKAN_ONLY)
    endif()
    if (MELONDS_HAS_ADRENOTOOLS)
        target_compile_definitions(core PUBLIC MELONDS_HAS_ADRENOTOOLS=1)
        target_link_libraries(core PUBLIC adrenotools)
    else()
        target_compile_definitions(core PUBLIC MELONDS_HAS_ADRENOTOOLS=0)
    endif()
endif()

add_subdirectory("${ANDROID_CPP_DIR}/oboe" ./oboe)
add_subdirectory("${ANDROID_CPP_DIR}/faad2" ./faad2)
add_subdirectory("${ANDROID_CPP_DIR}/rcheevos" ./rcheevos)
add_subdirectory("${ANDROID_CPP_DIR}/enet" ./enet)

set(ZSTD_BUILD_STATIC ON CACHE BOOL "" FORCE)
set(ZSTD_BUILD_SHARED OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_COMPRESSION OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_DECOMPRESSION ON CACHE BOOL "" FORCE)
set(ZSTD_BUILD_DICTBUILDER OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_DEPRECATED OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(ZSTD_BUILD_CONTRIB OFF CACHE BOOL "" FORCE)
set(ZSTD_LEGACY_SUPPORT OFF CACHE BOOL "" FORCE)
set(ZSTD_MULTITHREAD_SUPPORT OFF CACHE BOOL "" FORCE)
add_subdirectory("${ANDROID_CPP_DIR}/zstd/build/cmake" ./zstd)
target_include_directories(enet INTERFACE "${ANDROID_CPP_DIR}/enet/include")
list(APPEND CMAKE_MODULE_PATH "${CORE_LIB_DIR}/cmake")
set(MELONDS_ENABLE_ENET ON CACHE BOOL "Build ENet LAN/netplay support" FORCE)
add_subdirectory("${CORE_LIB_DIR}/src/net" ./net-utils)

add_library(
        melonDS-android-frontend

        SHARED

        "${ANDROID_CPP_DIR}/AndroidMelonEventMessenger.cpp"
        "${ANDROID_CPP_DIR}/AudioOutputCapture.cpp"
        "${ANDROID_CPP_DIR}/CartLoader.cpp"
        "${ANDROID_CPP_DIR}/ndz/NdzReader.cpp"
        "${ANDROID_CPP_DIR}/ndz/NdzRomLoader.cpp"
        "${ANDROID_CPP_DIR}/ndz/NdzJNI.cpp"
        "${ANDROID_CPP_DIR}/DSiSupport.cpp"
        "${ANDROID_CPP_DIR}/EmulatorArgsBuilder.cpp"
        "${ANDROID_CPP_DIR}/EmulatorMessageQueueJNI.cpp"
        "${ANDROID_CPP_DIR}/EmulationThreadCpuPolicy.cpp"
        "${ANDROID_CPP_DIR}/JniEnvHandler.cpp"
        "${ANDROID_CPP_DIR}/MelonDS.cpp"
        "${ANDROID_CPP_DIR}/MelonDSAndroidCameraHandler.cpp"
        "${ANDROID_CPP_DIR}/MelonDSAndroidConfiguration.cpp"
        "${ANDROID_CPP_DIR}/MelonDSAndroidInterface.cpp"
        "${ANDROID_CPP_DIR}/MelonDSAndroidJNI.cpp"
        "${ANDROID_CPP_DIR}/MelonDSAudio.cpp"
        "${ANDROID_CPP_DIR}/MelonDSNandJNI.cpp"
        "${ANDROID_CPP_DIR}/MelonInstance.cpp"
        "${ANDROID_CPP_DIR}/MultiplayerSession.cpp"
        "${ANDROID_CPP_DIR}/MultiplayerJNI.cpp"
        "${ANDROID_CPP_DIR}/MicInputOboeCallback.cpp"
        "${ANDROID_CPP_DIR}/NativeGlContext.cpp"
        "${ANDROID_CPP_DIR}/OboeCallback.cpp"
        "${ANDROID_CPP_DIR}/OpenGLContext.cpp"
        "${ANDROID_CPP_DIR}/PlatformAndroid.cpp"
        "${ANDROID_CPP_DIR}/PlatformAndroid_AAC.cpp"
        "${ANDROID_CPP_DIR}/RetroAchievementsMapper.cpp"
        "${ANDROID_CPP_DIR}/RewindManager.cpp"
        "${ANDROID_CPP_DIR}/RomIconBuilder.cpp"
        "${ANDROID_CPP_DIR}/SDCardArgsBuilder.cpp"
        "${ANDROID_CPP_DIR}/SaveManager.cpp"
        "${ANDROID_CPP_DIR}/UriFileHandler.cpp"
        "${ANDROID_CPP_DIR}/performancehint/JniPerformanceHintManager.cpp"
        "${ANDROID_CPP_DIR}/performancehint/NdkPerformanceHintManager.cpp"
        "${ANDROID_CPP_DIR}/performancehint/PerformanceHintManagerFactory.cpp"
        "${ANDROID_CPP_DIR}/performancehint/ThreadSafePerformanceHintSession.cpp"
        "${ANDROID_CPP_DIR}/renderer/FrameQueue.cpp"
        "${ANDROID_CPP_DIR}/renderer/ScreenshotRenderer.cpp"
        "${ANDROID_CPP_DIR}/renderer/VulkanOutput.cpp"
        "${ANDROID_CPP_DIR}/renderer/ShaderDiagnostics.cpp"
        "${ANDROID_CPP_DIR}/renderer/OpenGlRetroArchFilter.cpp"
        "${ANDROID_CPP_DIR}/renderer/OpenGlRetroArchFilterChain.cpp"
        "${ANDROID_CPP_DIR}/renderer/VulkanRetroArchFilterChain.cpp"
        "${ANDROID_CPP_DIR}/renderer/VulkanSurfacePresenter.cpp"
        "${ANDROID_CPP_DIR}/retroachievements/RetroAchievementsManager.cpp"
)

add_dependencies(melonDS-android-frontend regenerate_vulkan_spirv_headers)
target_compile_definitions(melonDS-android-frontend PRIVATE VK_NO_PROTOTYPES)

if (CMAKE_CXX_COMPILER_ID STREQUAL "Clang")
    target_link_options(melonDS-android-frontend PRIVATE
            "$<$<CONFIG:RelWithDebInfo>:-flto=full>"
            "$<$<CONFIG:RelWithDebInfo>:-fuse-ld=lld>"
            "$<$<CONFIG:RelWithDebInfo>:-Wl,--exclude-libs,libcore.a>"
            "$<$<CONFIG:RelWithDebInfo>:-Wl,--lto-O3>")
endif()

target_include_directories(melonDS-android-frontend PUBLIC
        "${ANDROID_CPP_DIR}"
        "${ANDROID_CPP_DIR}/renderer"
        "${ANDROID_CPP_DIR}/retroachievements"
        "${CORE_LIB_DIR}/src"
        "${CORE_LIB_DIR}/src/frontend"
        "${ANDROID_CPP_DIR}/oboe/include"
        "${ANDROID_CPP_DIR}/faad2/include"
        "${ANDROID_CPP_DIR}/rcheevos/include"
        "${ANDROID_CPP_DIR}/zstd/lib"
        "${LIBRASHADER_INCLUDE_DIR}"
)

target_include_directories(melonDS-android-frontend PRIVATE
        "${ANDROID_CPP_DIR}/rcheevos/src"
)

find_library(android-lib android)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(melonDS-android-frontend
        ${android-lib}
        ${jnigraphics-lib}
        core
        net-utils
        oboe
        faad
        rcheevos
        libzstd_static
        EGL
        GLESv3
        librashader
        dl
)

if (MELONDS_HAS_ADRENOTOOLS)
    add_dependencies(melonDS-android-frontend main_hook file_redirect_hook gsl_alloc_hook hook_impl)
endif()
