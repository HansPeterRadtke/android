#!/usr/bin/env bash
set -euo pipefail
app="$(cd "$(dirname "$0")/../app" && pwd)"
rev=254098a279691615438f1a1bbe87f372199e13ea
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/data/install/android-sdk}}"
ndk="${ANDROID_NDK_HOME:-$sdk/ndk/25.2.9519653}"
out="$app/build/generated/gemmaJniLibs"
build="$app/build/gemmaNative"
source="${LLAMA_CPP_SOURCE:-$build/source}"
mkdir -p "$build" "$out"
if [[ ! -f "$source/.keyboard-revision" ]]; then
    # Acquire only the pinned upstream tree; do not overwrite an existing source.
    if [[ -e "$source" ]]; then echo "Unverified existing llama source: $source" >&2; exit 1; fi
    tmp="$(mktemp -d "$build/source-fetch.XXXXXX")"
    trap 'rm -rf -- "$tmp"' EXIT
    git -C "$tmp" init -q
    git -C "$tmp" fetch --depth 1 https://github.com/ggml-org/llama.cpp.git "$rev"
    [[ "$(git -C "$tmp" rev-parse FETCH_HEAD)" == "$rev" ]]
    mkdir -p "$tmp/tree"
    git -C "$tmp" archive FETCH_HEAD | tar -xf - -C "$tmp/tree"
    printf '%s\n' "$rev" > "$tmp/tree/.keyboard-revision"
    mv "$tmp/tree" "$source"
    rm -rf -- "$tmp"
    trap - EXIT
fi
[[ "$(cat "$source/.keyboard-revision")" == "$rev" ]]
[[ -f "$ndk/build/cmake/android.toolchain.cmake" ]]
# Separate code generation and loading for optional ARM acceleration.
# Unsupported CPUs keep the original compatible baseline binary.
for variant in arm64-v8a x86_64 arm64-v8a-dotprod; do
    abi="$variant"
    dotprod=OFF
    lib=libkontextgemma.so
    if [[ "$variant" == arm64-v8a-dotprod ]]; then
        abi=arm64-v8a
        dotprod=ON
        lib=libkontextgemma_dotprod.so
    fi
    cmake -S "$app/src/main/cpp" -B "$build/$variant" -G Ninja \
      -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
      -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
      -DCMAKE_BUILD_TYPE=Release -DLLAMA_SOURCE="$source" -DKEYBOARD_DOTPROD="$dotprod"
    targets=(kontextgemma)
    if [[ "$variant" == arm64-v8a ]]; then targets+=(kontextfeatures); fi
    cmake --build "$build/$variant" --target "${targets[@]}" --parallel "${KEYBOARD_BUILD_JOBS:-2}"
    mkdir -p "$out/$abi"
    libs=("$lib")
    if [[ "$variant" == arm64-v8a ]]; then libs+=(libkontextfeatures.so); fi
    for name in "${libs[@]}"; do
        cp "$build/$variant/$name" "$out/$abi/$name.tmp"
        "$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$out/$abi/$name.tmp"
        mv "$out/$abi/$name.tmp" "$out/$abi/$name"
    done
done
