# Windows host. Install Rust 1.99.1 and its x86_64-linux-android and aarch64-linux-android targets.
param(
    [Parameter(Mandatory)][string]$Ndk,
    [string]$Source = (Join-Path $PSScriptRoot '../../../wmkeyboard')
)
$ErrorActionPreference = 'Stop'
$Ndk = (Resolve-Path $Ndk).Path
$Source = (Resolve-Path $Source).Path
$revision = '024e6d7693f5d2c4ce6e51360a04264923c9a786'
$oldFlags = $env:RUSTFLAGS
Push-Location $PSScriptRoot
try {
    # Export only the reader, vocabulary, sort and dot product modules plus test helpers.
    # Use the git object to isolate the native build from any edits in the reference checkout.
    $engine = New-Item -ItemType Directory -Force .engine
    git -C $Source archive --format=zip "--output=$engine/engine.zip" "${revision}:native/wm-engine/src" lm.rs vocab.rs sort.rs kernels/dot.rs kernels/testing.rs
    if ($LASTEXITCODE) {throw "The reference repository must contain revision $revision"}
    Expand-Archive -Path "$engine/engine.zip" -DestinationPath $engine.FullName -Force
    Copy-Item "$engine/kernels/dot.rs","$engine/kernels/testing.rs" $engine.FullName -Force

    python prepare.py
    if ($LASTEXITCODE) {throw "Could not prepare English and Banglish assets"}
    cargo +1.99.1 test --release --locked
    if ($LASTEXITCODE) {throw "Native WMLM tests failed"}
    $bin = Join-Path $Ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin'
    $targets = [ordered]@{
        'aarch64-linux-android' = 'arm64-v8a'
        'x86_64-linux-android' = 'x86_64'
    }
    foreach ($target in $targets.Keys) {
        $linker = Join-Path $bin "${target}31-clang.cmd"
        if (-not (Test-Path $linker)) {throw "Android clang missing: $linker"}
        $linkerKey = "CARGO_TARGET_$($target.Replace('-', '_').ToUpperInvariant())_LINKER"
        $previous = [Environment]::GetEnvironmentVariable($linkerKey, 'Process')
        [Environment]::SetEnvironmentVariable($linkerKey, $linker, 'Process')
        $env:RUSTFLAGS = '-C link-arg=-Wl,-z,max-page-size=16384'
        try {
            cargo +1.99.1 build --release --locked --target $target
            if ($LASTEXITCODE) {throw "Rust build failed: $target"}
        } finally {
            [Environment]::SetEnvironmentVariable($linkerKey, $previous, 'Process')
        }
        $libDir = New-Item -ItemType Directory -Force "../../app/src/main/jniLibs/$($targets[$target])"
        Copy-Item "target/$target/release/libsfwmlm.so" $libDir
    }
} finally {
    $env:RUSTFLAGS = $oldFlags
    Pop-Location
}
