#!/usr/bin/env bash
# 把「只用于编译/联调」的第三方 JAR 准备好（不会被打包进发布 JAR）。
#
# 这些 JAR 都是别人的模组，体积大（tacz 约 66 MB），所以不进仓库；
# 需要重新构建时跑一次本脚本即可。
#
# 用法：
#   ./scripts/fetch-deps.sh              # 缺什么补什么
#   ./scripts/fetch-deps.sh --force      # 全部重新准备
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT="$(pwd)"
mkdir -p libs

TACZ="libs/tacz-1.20.1-1.2.0.jar"
LR="libs/lrtactical-1.20.1-0.4.4.jar"
SBM="libs/simplebedrockmodel-2.6.2-forge-mc1.20.1.jar"

# TACZ 1.2.0（Modrinth 上的正式发布，文件名与本地保存的名字不同，下载后改名）
TACZ_URL="https://cdn.modrinth.com/data/SzzJttH8/versions/QGCbNkTy/tacz-forge-1.20.1-1.2.0.jar"

FORCE=0
[ "${1:-}" = "--force" ] && FORCE=1

# 本机上这些模组通常已经存在于别处，优先直接复制，避免重复下载。
CANDIDATE_TACZ=(
    "$ROOT/../parcool-tacz-crawlfix/libs/tacz-1.20.1-1.2.0.jar"
    "$ROOT/../tacz-ballistic-forge/libs/tacz-1.20.1-1.2.0.jar"
    "$HOME/NS/parcool-tacz-crawlfix/libs/tacz-1.20.1-1.2.0.jar"
    "/home/admin/NS/parcool-tacz-crawlfix/libs/tacz-1.20.1-1.2.0.jar"
    "/home/admin/111/servermods/tacz-1.20.1-1.2.0.jar"
)
CANDIDATE_LR=(
    "/home/admin/111/servermods/[TaCZ：绿葡萄战术装备] lrtactical-forge-1.20.1-0.4.4.jar"
    "/home/admin/111/servermods/lrtactical-forge-1.20.1-0.4.4.jar"
)

copy_if_missing() {
    local out="$1"; shift
    if [ -s "$out" ] && [ "$FORCE" -eq 0 ]; then
        echo "[deps] 已有: $out"
        return 0
    fi
    for src in "$@"; do
        if [ -s "$src" ]; then
            echo "[deps] 复制 $src"
            cp "$src" "$out"
            return 0
        fi
    done
    return 1
}

# 1) TACZ（编译期依赖，必需）
if ! copy_if_missing "$TACZ" "${CANDIDATE_TACZ[@]}"; then
    echo "[deps] 本地没有，从 Modrinth 下载 TACZ 1.2.0 …"
    if curl -fsSL --retry 3 --retry-delay 2 --connect-timeout 15 -o "$TACZ.part" "$TACZ_URL"; then
        mv "$TACZ.part" "$TACZ"
        echo "[deps] 下载完成: $TACZ"
    else
        rm -f "$TACZ.part"
    fi
fi

if [ ! -s "$TACZ" ]; then
    cat >&2 <<'EOF'
[deps] 失败：拿不到 tacz 1.20.1-1.2.0。
       下载 https://modrinth.com/mod/timeless-and-classics-zero/version/1.2.0
       把 JAR 放到 libs/tacz-1.20.1-1.2.0.jar 后重试。
       （本工程只在编译期需要它，发布 JAR 里不含它。）
EOF
    exit 1
fi

# 2) simplebedrockmodel：TACZ 用 jarjar 内嵌了它，直接从 TACZ 的 JAR 里取出来即可。
if [ ! -s "$SBM" ] || [ "$FORCE" -eq 1 ]; then
    echo "[deps] 从 TACZ 内嵌 jarjar 中提取 simplebedrockmodel"
    tmp="$(mktemp -d)"
    ( cd "$tmp" && unzip -oq "$ROOT/$TACZ" 'META-INF/jarjar/simplebedrockmodel-*.jar' )
    found="$(ls "$tmp"/META-INF/jarjar/simplebedrockmodel-*.jar 2>/dev/null | head -1 || true)"
    if [ -n "$found" ]; then
        cp "$found" "$SBM"
        echo "[deps] 提取完成: $SBM"
    else
        echo "[deps] 警告：TACZ 里没找到内嵌的 simplebedrockmodel（版本不同？）" >&2
    fi
    rm -rf "$tmp"
fi

# 3) lrtactical：只用于开发客户端联调，可选。没有它构建照常进行。
if ! copy_if_missing "$LR" "${CANDIDATE_LR[@]}"; then
    echo "[deps] 提示：没有 lrtactical（可选）。开发客户端里少了这个模组，构建不受影响。"
fi

echo "[deps] 完成"
ls -lh libs/*.jar 2>/dev/null || true
