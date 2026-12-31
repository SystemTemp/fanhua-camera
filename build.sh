#!/usr/bin/env bash
# 繁花如梦相机 · 构建辅助脚本
#
# 这个脚本解决两类常见问题：
# 1. HOME 目录只读 —— Gradle 与 Android SDK 默认往 ~/.gradle、~/.android 写，
#    会直接失败。脚本把 GRADLE_USER_HOME / ANDROID_USER_HOME 重定向到项目内的
#    .buildenv/ 目录。
# 2. JDK 版本不匹配 —— AGP 9.5 需要 JDK 17+，系统自带的可能是 8 或更高版本。
#    若 .buildenv/jdk 下已有 JDK 17 就优先使用，否则用系统 JAVA_HOME。
#
# 首次使用会自动下载到 .buildenv/（已加入 .gitignore，不进仓库）：
#   bash build.sh --setup
#
# 常规用法：
#   bash build.sh                      # 等价于 :app:assembleDebug
#   bash build.sh :app:assembleRelease
#   bash build.sh :app:testDebugUnitTest
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

ENV_DIR="$ROOT/.buildenv"
GRADLE_VERSION="9.9.3"
JDK_URL="https://mirrors.huaweicloud.com/openjdk/17.0.2/openjdk-17.0.2_linux-x64_bin.tar.gz"
# SoftGlass / NexioUI 与 Compose 1.13 要求 compileSdk ≥ 37.1、build-tools 37
BUILD_TOOLS_URL="https://mirrors.cloud.tencent.com/AndroidSDK/build-tools_r37_linux.zip"
PLATFORM_URL="https://mirrors.cloud.tencent.com/AndroidSDK/platform-37.1_r01.zip"

log() { printf '\033[1;33m[构建]\033[0m %s\n' "$*"; }
die() { printf '\033[1;31m[错误]\033[0m %s\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------- 环境准备

setup() {
    mkdir -p "$ENV_DIR"

    if [ ! -d "$ENV_DIR/jdk/jdk-17.0.2" ]; then
        log "下载 JDK 17 ..."
        mkdir -p "$ENV_DIR/jdk"
        curl -fsSL -o "$ENV_DIR/jdk/jdk.tar.gz" "$JDK_URL"
        tar xzf "$ENV_DIR/jdk/jdk.tar.gz" -C "$ENV_DIR/jdk"
        rm -f "$ENV_DIR/jdk/jdk.tar.gz"
    fi

    if [ ! -x "$ENV_DIR/gradle-$GRADLE_VERSION/bin/gradle" ]; then
        log "下载 Gradle $GRADLE_VERSION ..."
        curl -fsSL -o "$ENV_DIR/gradle.zip" \
            "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
        unzip -q -o "$ENV_DIR/gradle.zip" -d "$ENV_DIR"
        rm -f "$ENV_DIR/gradle.zip"
        chmod +x "$ENV_DIR/gradle-$GRADLE_VERSION/bin/gradle"
    fi

    if [ ! -d "$ENV_DIR/sdk/build-tools/37.0.0" ]; then
        log "下载 Android Build Tools 37 ..."
        mkdir -p "$ENV_DIR/sdk/build-tools"
        curl -fsSL -o "$ENV_DIR/bt.zip" "$BUILD_TOOLS_URL"
        unzip -q -o "$ENV_DIR/bt.zip" -d "$ENV_DIR/sdk/build-tools"
        # 解压出来的目录名是 android-37.0，规整成 37.0.0
        local inner
        inner="$(find "$ENV_DIR/sdk/build-tools" -maxdepth 1 -mindepth 1 -type d \
            ! -name "37.0.0" | head -1)"
        [ -n "$inner" ] && mv "$inner" "$ENV_DIR/sdk/build-tools/37.0.0"
        rm -f "$ENV_DIR/bt.zip"
        # AGP 9 依据 package.xml 识别已安装组件，缺了会触发自动下载
        cat > "$ENV_DIR/sdk/build-tools/37.0.0/package.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8" standalone="yes"?><ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns5="http://schemas.android.com/repository/android/generic/02"><license id="license-280F93AC" type="text"/><localPackage path="build-tools;37.0.0" obsolete="false"><type-details xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="ns5:genericDetailsType"/><revision><major>37</major><minor>0</minor><micro>0</micro></revision><display-name>Android SDK Build-Tools 37</display-name><uses-license ref="license-280F93AC"/></localPackage></ns2:repository>
XML
    fi

    if [ ! -d "$ENV_DIR/sdk/platforms/android-37.1" ]; then
        log "下载 Android Platform 37.1 ..."
        mkdir -p "$ENV_DIR/sdk/platforms"
        curl -fsSL -o "$ENV_DIR/platform.zip" "$PLATFORM_URL"
        unzip -q -o "$ENV_DIR/platform.zip" -d "$ENV_DIR/sdk/platforms"
        rm -f "$ENV_DIR/platform.zip"
        cat > "$ENV_DIR/sdk/platforms/android-37.1/package.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8" standalone="yes"?><ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns11="http://schemas.android.com/sdk/android/repo/repository2/03"><license id="license-2802BC3D" type="text"/><localPackage path="platforms;android-37.1" obsolete="false"><type-details xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:type="ns11:platformDetailsType"><api-level>37.1</api-level><extension-level>23</extension-level><base-extension>true</base-extension><layoutlib api="15"/></type-details><revision><major>1</major></revision><display-name>Android SDK Platform 37.1</display-name><uses-license ref="license-2802BC3D"/><dependencies><dependency path="tools"><min-revision><major>22</major></min-revision></dependency></dependencies></localPackage></ns2:repository>
XML
    fi

    log "环境准备完成"
}

if [ "${1:-}" = "--setup" ]; then
    setup
    exit 0
fi

# ---------------------------------------------------------------- 环境变量

# Windows 下项目路径含中文时，Gradle worker 进程无法从中文路径加载
# gradle-worker.jar（ClassNotFoundException）。构建前把 GRADLE_USER_HOME
# 重定向到纯 ASCII 路径即可规避。
case "$(uname -s)" in
    MINGW*|MSYS*|CYGWIN*)
        if [ -z "${GRADLE_USER_HOME:-}" ]; then
            export GRADLE_USER_HOME="C:/gradle-home"
        fi
        ;;
esac
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$ENV_DIR/home}"

# 优先使用项目内的 JDK 17，其次系统 JAVA_HOME
if [ -d "$ENV_DIR/jdk/jdk-17.0.2" ]; then
    export JAVA_HOME="$ENV_DIR/jdk/jdk-17.0.2"
elif [ -n "${JAVA_HOME:-}" ]; then
    :
else
    die "未找到 JDK。请先执行: bash build.sh --setup"
fi

export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$ENV_DIR/home}"
export TMPDIR="${TMPDIR:-$ENV_DIR/tmp}"
export ANDROID_HOME="${ANDROID_HOME:-$ENV_DIR/sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_USER_HOME="${ANDROID_USER_HOME:-$ENV_DIR/androiduser}"

mkdir -p "$GRADLE_USER_HOME" "$TMPDIR" "$ANDROID_USER_HOME"

# local.properties 指向 SDK（AGP 会读取它）
if [ -d "$ANDROID_HOME" ]; then
    printf 'sdk.dir=%s\n' "$ANDROID_HOME" > "$ROOT/local.properties"
fi

# ---------------------------------------------------------------- 选择 Gradle

if [ -x "$ENV_DIR/gradle-$GRADLE_VERSION/bin/gradle" ]; then
    GRADLE="$ENV_DIR/gradle-$GRADLE_VERSION/bin/gradle"
elif [ -x "$ROOT/gradlew" ]; then
    GRADLE="$ROOT/gradlew"
else
    die "未找到 Gradle。请先执行: bash build.sh --setup"
fi

TASK="${1:-:app:assembleDebug}"
[ $# -gt 0 ] && shift

exec "$GRADLE" "$TASK" \
    -Djava.io.tmpdir="$TMPDIR" \
    --console=plain \
    "$@"
