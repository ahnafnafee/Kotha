param([Parameter(Mandatory)][string]$Ndk)
$ErrorActionPreference = "Stop"
$target = Join-Path $PSScriptRoot "../app/src/release/jniLibs/arm64-v8a"
New-Item -ItemType Directory -Force $target | Out-Null
$compiler = Join-Path $Ndk "toolchains/llvm/prebuilt/windows-x86_64/bin/aarch64-linux-android31-clang++.cmd"
& $compiler -std=c++17 -O3 -fPIC -shared -static-libstdc++ "-Wl,-z,max-page-size=16384" "$PSScriptRoot/edge_projection.cpp" -lneuralnetworks -o "$target/libsfcontext.so"
if ($LASTEXITCODE) { throw "Edge TPU projection build failed" }
