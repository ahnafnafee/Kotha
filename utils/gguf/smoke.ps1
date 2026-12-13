# Run after build.ps1 has populated build/gguf/llama. Requires desktop CMake,
# a native compiler and a JDK. This exercises JNI without an Android device.
param(
    [Parameter(Mandatory)][string]$Model,
    [int]$Jobs = 8
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../..").Path
$source = "$root/build/gguf/llama"
$build = "$root/build/gguf/win"
$gguf = (Resolve-Path -LiteralPath $Model).Path
$knownModels = @(
    "e00cf79514204dfe2f4d6943f277ffea7fd8a4c8e955b4b7a869cfc157694881"
    "2f47d814472b9dd3d8e671d17f8e5e3190e94307d850245685fc551f5a7c21c6"
)
if ((Get-FileHash -LiteralPath $gguf).Hash -notin $knownModels) {
    throw "Expected Gemma 3 270M Q8_0 or Hypa SmolLM 135M Instruct Q4_K_M"
}
cmake -S $PSScriptRoot -B $build "-DLLAMA_SRC:PATH=$source"
if ($LASTEXITCODE) { throw "CMake configure failed" }
cmake --build $build --config Release --target sfgemma --parallel $Jobs
if ($LASTEXITCODE) { throw "Desktop JNI build failed" }
& "$env:JAVA_HOME/bin/javac.exe" -d $build "$PSScriptRoot/GemmaEngine.java"
if ($LASTEXITCODE) { throw "Desktop probe compilation failed" }
$library = Join-Path $build "Release/sfgemma.dll"
if (!(Test-Path $library)) { $library = Join-Path $build "sfgemma.dll" }
& "$env:JAVA_HOME/bin/java.exe" "-XX:ErrorFile=$build/hs_err_pid%p.log" -cp $build dev.patrickgold.florisboard.ime.nlp.wm.GemmaEngine $library $gguf
if ($LASTEXITCODE) { throw "GGUF whole-word smoke test failed" }
