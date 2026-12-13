param(
    [string]$Ndk = "$env:LOCALAPPDATA/Android/Sdk/ndk/28.2.13676358",
    [string]$CMakeBin = "$env:LOCALAPPDATA/Android/Sdk/cmake/3.22.1/bin",
    [int]$Jobs = 8,
    [ValidateSet("arm64-v8a", "x86_64")]
    [string]$Abi = "arm64-v8a"
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../..").Path
$work = "$root/build/gguf"
$source = "$work/llama"
$build = if ($Abi -eq "arm64-v8a") { "$work/arm64" } else { "$work/x86_64" }
$commit = 'a71c00f0bb2d60a4a52837d80baa534b651ebd91'
if (!(Test-Path "$source/include/llama.h")) {
    git clone --branch b11951 --depth 1 https://github.com/ggml-org/llama.cpp.git $source
    if ($LASTEXITCODE) { throw "Failed to clone llama.cpp" }
}
if ((git -C $source rev-parse HEAD) -ne $commit) { throw "Unexpected llama.cpp revision in $source" }
$cmake = "$CMakeBin/cmake.exe"
& $cmake -S $PSScriptRoot -B $build -G Ninja "-DCMAKE_MAKE_PROGRAM=$CMakeBin/ninja.exe" `
    "-DANDROID_ABI=$Abi" "-DANDROID_PLATFORM=android-24" "-DANDROID_STL=c++_static" `
    "-DCMAKE_BUILD_TYPE=Release" "-DCMAKE_TOOLCHAIN_FILE=$Ndk/build/cmake/android.toolchain.cmake" `
    "-DLLAMA_SRC:PATH=$source"
if ($LASTEXITCODE) { throw "CMake configure failed" }
& $cmake --build $build --target sfgemma --parallel $Jobs
if ($LASTEXITCODE) { throw "Native build failed" }
$out = "$root/app/src/main/jniLibs/$Abi"
New-Item -ItemType Directory -Force $out | Out-Null
Copy-Item -LiteralPath "$build/libsfgemma.so" -Destination $out
