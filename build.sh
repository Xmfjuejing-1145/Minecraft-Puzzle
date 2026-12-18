#!/usr/bin/env bash
# Puzzle — Copyright (C) 2026 OMS Work! — AGPL-3.0-or-later + commercial license (see COMMERCIAL.md).
# WIP / incomplete: do not use for daily play.
# Builds the loader and the demo mod. Offline: only the vendored libs/ jars are needed.
#
# 跨平台：macOS / Linux 直接用；Windows 用 Git Bash、MSYS2 或 Cygwin 执行本脚本
# （PowerShell 里可写：& 'C:\Program Files\Git\bin\bash.exe' -lc 'cd /d/.../Puzzle && ./build.sh'）。
# JDK 通过 JAVA_HOME / PUZZLE_JAVA_HOME 指定，或用 PUZZLE_JDK_ROOTS 指定扫描根目录。
set -euo pipefail
cd "$(dirname "$0")"
# shellcheck source=tools/shell/portable.sh
. tools/shell/portable.sh

JDK_HOME="$(puzzle_require_jdk 21 1)"
JAVAC="$(puzzle_jdk_tool "$JDK_HOME" javac)"
JAR_TOOL="$(puzzle_jdk_tool "$JDK_HOME" jar)"
JAVA_BIN="$(puzzle_jdk_tool "$JDK_HOME" java)"
echo "[build] platform $PUZZLE_OS · $("$JAVA_BIN" -version 2>&1 | head -1) · $JDK_HOME"
if [ "$PUZZLE_OS" != windows ] && [ ! -f "$JDK_HOME/release" ] && [ -z "${JAVA_HOME:-}" ]; then
    echo "[build] hint: 已自动选择最高版本 JDK；需要锁定版本时设置 JAVA_HOME" >&2
fi

rm -rf build
mkdir -p build/classes build/demo-classes run-test/mods

# javac 的 classpath 可能很长（真实整合包的 libraries 有几百个 jar，Windows 命令行上限 32KB），
# 统一写进 @argfile 再交给 javac，三平台都不受命令行长度限制。
javac_build() {
    _cp="$1"
    shift
    printf -- '-cp "%s"\n' "$(puzzle_path_list "$_cp")" >build/cp.args
    "$JAVAC" @"build/cp.args" "$@"
}

# 内部 classpath 一律保持 POSIX 冒号列表，交给 javac 时再由 puzzle_path_list 转成本机格式。
CP=""
for jar in libs/*.jar; do
    CP="${CP:+$CP:}$jar"
done

META_HOME="${PUZZLE_META:-$(puzzle_default_meta)}"

# 启动器的 libraries 目录常常是多版本共享的（同一 artifact 躺着好几个版本，
# 例如 datafixerupper 有 4.0.26 到 8.0.16、authlib 从 2.1 到 9.0）。
# 正确做法是按版本 json 声明的库精确取；拿不到版本 json 时才退回"按版本号取最高"。
resolve_version_json() {
    if [ -n "${PUZZLE_VERSION_JSON:-}" ]; then
        printf '%s' "$PUZZLE_VERSION_JSON"
        return 0
    fi
    [ -d "$META_HOME/versions" ] || return 0
    _json_count=0
    _json_only=''
    for _f in "$META_HOME"/versions/*/*.json; do
        [ -f "$_f" ] || continue
        # 只认 "<版本目录>/<版本目录>.json"，跳过 usercache.json / irisUpdateInfo.json 这类附属文件
        [ "$(basename "$_f" .json)" = "$(basename "$(dirname "$_f")")" ] || continue
        _json_count=$((_json_count + 1))
        _json_only="$_f"
    done
    [ "$_json_count" -eq 1 ] && printf '%s' "$_json_only"
    return 0
}

# 从版本 json 里抽出所有 "path": "com/mojang/authlib/6.0.54/authlib-6.0.54.jar" 形式的库路径
json_library_paths() {
    grep -o '"path"[[:space:]]*:[[:space:]]*"[^"]*"' "$1" | sed 's/^.*"\([^"]*\)"$/\1/'
}

# 兜底：多个版本共存时按 artifact 去重、只保留版本号最高的那个
dedup_libraries() {
    awk -F/ '
        function vcmp(a, b,   i, na, nb, xa, xb, oa, ob) {
            na = split(a, xa, /[._-]/); nb = split(b, xb, /[._-]/)
            for (i = 1; i <= na || i <= nb; i++) {
                oa = xa[i] + 0; ob = xb[i] + 0
                if (oa != ob) return (oa < ob) ? -1 : 1
            }
            return 0
        }
        {
            v = $(NF - 1)
            key = ""
            for (i = 1; i < NF - 1; i++) key = key "/" $i
            if (!(key in best) || vcmp(v, best[key]) > 0) { best[key] = v; path[key] = $0 }
        }
        END { for (k in path) print path[k] }
    '
}

# 版本 json 声明的库优先；Puzzle 自己可能已经把缺的库下载到 <game-dir>/.puzzle/libraries。
GAME_DIR="${PUZZLE_GAME_DIR:-run-test}"
VERSION_JSON="$(resolve_version_json)"
JSON_LIBS=""
_missing=0
if [ -n "$VERSION_JSON" ] && [ -f "$VERSION_JSON" ]; then
    while IFS= read -r rel; do
        [ -n "$rel" ] || continue
        for _root in "$META_HOME/libraries" "$GAME_DIR/.puzzle/libraries"; do
            if [ -f "$_root/$rel" ]; then
                JSON_LIBS="${JSON_LIBS:+$JSON_LIBS:}$_root/$rel"
                continue 2
            fi
        done
        _missing=$((_missing + 1))
    done <<EOF
$(json_library_paths "$VERSION_JSON")
EOF
fi

# 兜底补足：版本 json 未必列出全部传递依赖（注解库、fabric-loader 之类），
# 用整目录去重后的结果补在末尾——json 里的正确版本排在前面，优先命中。
ALL_LIBS=""
if [ -d "$META_HOME/libraries" ]; then
    ALL_LIBS="$(find "$META_HOME/libraries" -name '*.jar' | dedup_libraries | sort | paste -sd: -)"
fi
LOCAL_LIBS=""
if [ -d "$GAME_DIR/.puzzle/libraries" ]; then
    LOCAL_LIBS="$(find "$GAME_DIR/.puzzle/libraries" -name '*.jar' | sort | paste -sd: -)"
fi

MCLIBS=""
for part in "$JSON_LIBS" "$LOCAL_LIBS" "$ALL_LIBS"; do
    [ -n "$part" ] || continue
    MCLIBS="${MCLIBS:+$MCLIBS:}$part"
done

if [ -n "$MCLIBS" ]; then
    _extra=''
    if [ "$_missing" -gt 0 ]; then
        _extra=" · 版本 json 中 $_missing 项未找到"
    fi
    echo "[build] libs: $(printf '%s' "$MCLIBS" | tr ':' '\n' | grep -c . || true) jars · $META_HOME${VERSION_JSON:+ · json $(basename "$VERSION_JSON")}${_extra}"
else
    echo "[build] libs: 空（缺少 libraries/ 与版本 json；可用 PUZZLE_META / PUZZLE_VERSION_JSON 指定）" >&2
fi

find src/main/java -name '*.java' > build/sources.txt
javac_build "$CP" --release 21 -proc:none -encoding UTF-8 -d build/classes @build/sources.txt
# Fabric API shims need Minecraft classes, so they are compiled separately once a deobf jar exists.
GAME_JAR_FOR_SHIMS=""
# Prefer the launcher metadata cache, then Puzzle's own deobf jars (never another loader's dir).
for candidate in \
    "$META_HOME/.puzzle/game/minecraft-1.21.1-mojmap.jar" \
    "matrix/packs/mixed/game/.puzzle/game/minecraft-1.21.1-mojmap.jar" \
    "matrix/packs/fabric/game/.puzzle/game/minecraft-1.21.1-mojmap.jar" \
    "run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar"; do
    if [ -f "$candidate" ]; then
        GAME_JAR_FOR_SHIMS="$candidate"
        break
    fi
done
if [ -z "$GAME_JAR_FOR_SHIMS" ]; then
    echo "warning: no deobfuscated game jar found; building core only (Fabric/NeoForge shims skipped)." >&2
    echo "         run the server or client once (./puzzle --game-dir run-test --accept-eula -- --nogui)" >&2
    echo "         to create \$PUZZLE_META/.puzzle/game/minecraft-1.21.1-mojmap.jar, then rebuild." >&2
fi
if [ -f "$GAME_JAR_FOR_SHIMS" ]; then
    echo "[build] game jar: $GAME_JAR_FOR_SHIMS"
    SHIM_CP="build/classes:$CP:$GAME_JAR_FOR_SHIMS${MCLIBS:+:$MCLIBS}"
    mkdir -p build/fabric-api-classes
    find fabric-api-shim/src neoforge-shim/src forge-shim/src -name '*.java' > build/fabric-api-sources.txt
    javac_build "$SHIM_CP" --release 21 -proc:none -encoding UTF-8 \
        -d build/fabric-api-classes @build/fabric-api-sources.txt
    cp -R build/fabric-api-classes/. build/classes/
    if [ -d plus-shim/src ]; then
        mkdir -p build/plus-shim-classes
        find plus-shim/src -name '*.java' > build/plus-shim-sources.txt
        if [ -s build/plus-shim-sources.txt ]; then
            javac_build "$SHIM_CP" --release 21 -proc:none -encoding UTF-8 \
                -d build/plus-shim-classes @build/plus-shim-sources.txt
            (cd build/plus-shim-classes && "$JAR_TOOL" --create --file ../plus-shim.jar .)
        fi
    fi
else
    echo "warning: skipping Fabric API shims ($GAME_JAR_FOR_SHIMS not found; run the server once)" >&2
fi

cp -R src/main/resources/. build/classes/
"$JAR_TOOL" --create --file build/puzzle.jar.new -C build/classes .
mv -f build/puzzle.jar.new build/puzzle.jar
echo "built build/puzzle.jar"
cp build/puzzle.jar puzzle.jar.new && mv -f puzzle.jar.new puzzle.jar
if [ -f build/plus-shim.jar ]; then
    cp build/plus-shim.jar plus-shim.jar.new && mv -f plus-shim.jar.new plus-shim.jar
fi

find demo-mod/src -name '*.java' > build/demo-sources.txt
javac_build "$PWD/build/puzzle.jar" --release 21 -proc:none -encoding UTF-8 -d build/demo-classes @build/demo-sources.txt
mkdir -p build/demo-classes/META-INF
cat > build/demo-classes/META-INF/puzzle.mod.json <<'JSON'
{
  "id": "demo",
  "version": "1.0.0",
  "name": "Puzzle Demo",
  "entrypoints": { "main": ["dev.puzzle.demo.DemoMod"] },
  "depends": { "puzzle": ">=0.1.0" }
}
JSON
rm -f run-test/mods/demo.jar
"$JAR_TOOL" --create --file run-test/mods/demo.PulMod -C build/demo-classes .
echo "built run-test/mods/demo.PulMod"

# Mixin demo needs the deobfuscated game jar to compile against.
GAME_JAR="$GAME_JAR_FOR_SHIMS"
if [ -f "$GAME_JAR" ]; then
MIXIN_CP="build/puzzle.jar:$CP:$GAME_JAR"
    mkdir -p build/mixin-classes
    find demo-mixin/src -name '*.java' > build/mixin-sources.txt
    javac_build "$MIXIN_CP" --release 21 -proc:none -encoding UTF-8 \
        -d build/mixin-classes @build/mixin-sources.txt
    cp -R demo-mixin/resources/. build/mixin-classes/
    rm -f run-test/mods/mixindemo.jar
    "$JAR_TOOL" --create --file run-test/mods/mixindemo.PulMod -C build/mixin-classes .
    echo "built run-test/mods/mixindemo.PulMod"
else
    echo "skipping mixin demo (run the server once to create $GAME_JAR)"
fi

# Fabric-format demo mod: uses loader + lifecycle API shims.
if [ -f "$GAME_JAR" ]; then
    FABRIC_CP="build/classes:$CP:$GAME_JAR${MCLIBS:+:$MCLIBS}"
    mkdir -p build/fabric-demo-classes
    find fabric-demo/src -name '*.java' > build/fabric-demo-sources.txt
    javac_build "$FABRIC_CP" --release 21 -proc:none -encoding UTF-8 \
        -d build/fabric-demo-classes @build/fabric-demo-sources.txt
    cp -R fabric-demo/resources/. build/fabric-demo-classes/
    "$JAR_TOOL" --create --file run-test/mods/fabdemo.jar -C build/fabric-demo-classes .
    echo "built run-test/mods/fabdemo.jar"
else
    echo "skipping Fabric demo mod"
fi

# NeoForge-format demo mod (registry + event).
if [ -f "$GAME_JAR" ]; then
    mkdir -p build/neoforge-demo-classes
    find neoforge-demo/src -name '*.java' > build/neoforge-demo-sources.txt
    javac_build "$FABRIC_CP" --release 21 -proc:none -encoding UTF-8 \
        -d build/neoforge-demo-classes @build/neoforge-demo-sources.txt
    cp -R neoforge-demo/resources/. build/neoforge-demo-classes/
    "$JAR_TOOL" --create --file run-test/mods/neodemo.jar -C build/neoforge-demo-classes .
    echo "built run-test/mods/neodemo.jar"
else
    echo "skipping NeoForge demo mod"
fi

# Forge-format demo mod (DeferredRegister + mod/game event bus).
if [ -f "$GAME_JAR" ]; then
    mkdir -p build/forge-demo-classes
    find forge-demo/src -name '*.java' > build/forge-demo-sources.txt
    javac_build "$FABRIC_CP" --release 21 -proc:none -encoding UTF-8 \
        -d build/forge-demo-classes @build/forge-demo-sources.txt
    cp -R forge-demo/resources/. build/forge-demo-classes/
    "$JAR_TOOL" --create --file run-test/mods/forgedemo.jar -C build/forge-demo-classes .
    echo "built run-test/mods/forgedemo.jar"
else
    echo "skipping Forge demo mod"
fi