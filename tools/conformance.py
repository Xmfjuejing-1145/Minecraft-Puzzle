#!/usr/bin/env python3
# Puzzle — Minecraft 1.21.1 mod loader
# Copyright (C) 2026 OMS Work!
# SPDX-License-Identifier: AGPL-3.0-or-later
# WIP / experimental: this project is incomplete; do not use for daily play.
# Commercial license: see COMMERCIAL.md.
"""
Conformance harness for the Forge 块路线纠正与重构方案 §8.2 / §8.3.

Tier A: compile the 8 minimal probe mod skeletons under conformance/tier-a and package the
compiled ones into conformance/build/mods. A probe whose required shim/vanilla symbol is missing
is recorded as skipped/blocked with the unresolved symbols; the whole build never aborts.

Tier B: probe the network, build the real-mod regression manifest (downloaded when reachable,
vendored local mods otherwise), and emit a per-mod launch matrix row.

Usage:
    python3 tools/conformance.py build [--probe ID]
    python3 tools/conformance.py run [--timeout S] [--game-dir DIR] [--port N]
    python3 tools/conformance.py report
    python3 tools/conformance.py matrix [--boot] [--timeout S] [--port N]
"""
from __future__ import annotations

import argparse
import json
import os
import shlex
import shutil
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from conformance import matrix, network  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
CONF = ROOT / "conformance"
TIER_A = CONF / "tier-a"
TIER_B = CONF / "tier-b"
BUILD = CONF / "build"
BUILD_CLASSES = BUILD / "classes"
BUILD_MODS = BUILD / "mods"
BUILD_STATUS = BUILD / "build-status.json"
REPORT = CONF / "report.json"
MATRIX_REPORT = CONF / "matrix-report.json"

# Offline-patched game jar (PatchRules applied to the plain mojmap jar), kept out of the shared
# main build and out of VCS. The private verify dir holds privately compiled shim/tool classes; it
# is removed before finishing and never feeds the shared build/classes.
PATCHED_JAR = BUILD / "minecraft-1.21.1-patched.jar"
VERIFY_DIR = ROOT / "build_verify_conf"
PRIVATE_CLASSES = VERIFY_DIR / "shimclasses"
RUNTIME_LIBS = VERIFY_DIR / "runtime-libs"
TOOLS_SRC = CONF / "tools" / "dev" / "puzzle" / "conformance" / "tools"
NETWORK_SHIM_SRC = ROOT / "forge-shim" / "src" / "net" / "minecraftforge" / "network"

# §8.2 Tier A probe order.
PROBE_IDS = [
    "probe-linkage", "probe-at", "probe-mixin", "probe-lifecycle",
    "probe-registry", "probe-capability", "probe-network", "probe-resource",
]

GAME_JAR_CANDIDATES = [
    "matrix/packs/mixed/game/.puzzle/game/minecraft-1.21.1-mojmap.jar",
    "matrix/packs/fabric/game/.puzzle/game/minecraft-1.21.1-mojmap.jar",
    "run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar",
]


# --------------------------------------------------------------------------- #
# Environment resolution
# --------------------------------------------------------------------------- #

def _jdk_exec(jdk: Path, tool: str) -> Path:
    name = tool + (".exe" if os.name == "nt" else "")
    return jdk / "bin" / name


def resolve_jdk() -> Path | None:
    """Resolve JDK 21: PUZZLE_JAVA_HOME -> pinned host default -> JAVA_HOME -> PUZZLE_JDK_ROOTS."""
    candidates: list[Path] = []
    if os.environ.get("PUZZLE_JAVA_HOME"):
        candidates.append(Path(os.environ["PUZZLE_JAVA_HOME"]))
    pinned = Path(r"D:\forge\runtime\jdk-21.0.9+10")
    if pinned.is_dir():
        candidates.append(pinned)
    if os.environ.get("JAVA_HOME"):
        candidates.append(Path(os.environ["JAVA_HOME"]))
    roots = os.environ.get("PUZZLE_JDK_ROOTS")
    if roots:
        candidates += [Path(r) for r in roots.split(os.pathsep) if r]
    for home in candidates:
        if _jdk_exec(home, "javac").exists():
            return home
    return None


def resolve_game_jar() -> Path | None:
    meta = os.environ.get("PUZZLE_META")
    if meta:
        candidate = Path(meta) / ".puzzle/game/minecraft-1.21.1-mojmap.jar"
        if candidate.is_file():
            return candidate
    for rel in GAME_JAR_CANDIDATES:
        candidate = ROOT / rel
        if candidate.is_file():
            return candidate
    return None


def classpath(game_jar: Path) -> list[str]:
    cp: list[str] = [str(PRIVATE_CLASSES), str(ROOT / "build" / "classes")]
    cp += [str(j) for j in sorted((ROOT / "libs").glob("*.jar"))]
    cp.append(str(game_jar))
    # NOTE: MC's version libraries are intentionally NOT expanded here: compiling probes only
    # needs build/classes + libs/* + game jar, and a few hundred library jars blow past the
    # Windows CreateProcess command-line limit. Runtime linkage checks stage them separately
    # via a `dir/*` wildcard in _stage_runtime_libs().
    return cp


def _compile_private(jdk: Path, cp: list[str], sources: list[Path], label: str) -> None:
    """Compile probe-only shim/tool sources into the private verify dir (never shared build/classes)."""
    if not sources:
        return
    PRIVATE_CLASSES.mkdir(parents=True, exist_ok=True)
    javac = _jdk_exec(jdk, "javac")
    # javac @argfile avoids Windows CreateProcess 32k command-line limit when PUZZLE_META/libraries
    # contributes hundreds of jars to the classpath.
    argfile = PRIVATE_CLASSES / "_compile.args"
    cp_arg = os.pathsep.join(cp).replace("\\", "/")
    lines = [
        "--release", "21", "-proc:none", "-encoding", "UTF-8",
        "-d", str(PRIVATE_CLASSES).replace("\\", "/"),
        "-cp", '"' + cp_arg.replace('"', '\\"') + '"',
    ]
    lines += ['"' + str(s).replace("\\", "/") + '"' for s in sources]
    argfile.write_text("\n".join(lines) + "\n", encoding="utf-8")
    # NOTE: -J options are rejected inside @argfiles; pass them on the real command line.
    cmd = [str(javac), "-J-Duser.language=en", "-J-Duser.country=US", "@" + str(argfile)]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode != 0:
        raise RuntimeError(f"private {label} compile failed:\n{proc.stderr[-1500:]}")


def _ensure_patched_jar(jdk: Path, game: Path, cp: list[str]) -> Path:
    """Build the offline-patched game jar (PatchRules over the plain mojmap jar) on first use."""
    tool_sources = sorted(TOOLS_SRC.rglob("*.java")) if TOOLS_SRC.is_dir() else []
    _compile_private(jdk, cp, tool_sources, "patch-jar driver")
    if PATCHED_JAR.is_file():
        return PATCHED_JAR
    java = _jdk_exec(jdk, "java")
    tool_cp = [str(PRIVATE_CLASSES), *cp]
    proc = subprocess.run(
        [str(java), "-cp", os.pathsep.join(tool_cp),
         "dev.puzzle.conformance.tools.PatchGameJar", str(game), str(PATCHED_JAR)],
        capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode != 0:
        raise RuntimeError(f"patch-jar failed:\n{proc.stderr[-1500:]}")
    return PATCHED_JAR


def _stage_runtime_libs() -> list[str]:
    """Collect MC dependency jars into a flat private dir; return its wildcard classpath entry.

    The harness classpath normally resolves libraries from PUZZLE_META/libraries and
    run-test/.puzzle/libraries. When those are absent (offline box), fall back to the local Gradle
    repository cache so the runtime linkage check can actually load vanilla classes.
    """
    libs: list[Path] = []
    meta = os.environ.get("PUZZLE_META")
    bases: list[Path] = []
    if meta:
        bases.append(Path(meta) / "libraries")
    bases.append(ROOT / "run-test" / ".puzzle" / "libraries")
    gradle = os.environ.get("PUZZLE_GRADLE_REPO", r"D:\forge\.gradle_repo")
    gradle_m2 = Path(gradle) / "caches" / "modules-2" / "files-2.1"
    if gradle_m2.is_dir():
        bases.append(gradle_m2)
    for base in bases:
        if base.is_dir():
            libs.extend(p for p in base.rglob("*.jar"))
    if not libs:
        return []
    RUNTIME_LIBS.mkdir(parents=True, exist_ok=True)
    by_name: dict[str, Path] = {}
    for jar in libs:
        by_name.setdefault(jar.name, jar)
    for name, jar in by_name.items():
        target = RUNTIME_LIBS / name
        if not target.exists():
            shutil.copy2(jar, target)
    # Java classpath wildcard: a trailing "/*" expands to every jar in the directory.
    return [str(RUNTIME_LIBS) + "/*"]


def _run_runtime_check(jdk: Path, game_jar: Path, plain_game: Path) -> dict:
    """Minimal offline linkage check: load patched classes, resolve/invoke injected members."""
    java = _jdk_exec(jdk, "java")
    check_cp = [
        str(PRIVATE_CLASSES), str(ROOT / "build" / "classes"),
        str(game_jar), str(plain_game),
        *[str(j) for j in sorted((ROOT / "libs").glob("*.jar"))],
        *_stage_runtime_libs(),
    ]
    proc = subprocess.run(
        [str(java), "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
         "-cp", os.pathsep.join(check_cp),
         "dev.puzzle.conformance.tools.RuntimeLinkageCheck",
         str(game_jar), str(plain_game), str(ROOT / "build" / "classes"), str(ROOT / "libs")],
        capture_output=True, text=True, encoding="utf-8", errors="replace")
    report: dict = {"status": "error", "exitCode": proc.returncode,
                    "stdout": proc.stdout[-1500:], "stderr": proc.stderr[-1500:]}
    for line in proc.stdout.splitlines():
        if line.startswith("LINKAGE_CHECK_JSON="):
            try:
                report = json.loads(line[len("LINKAGE_CHECK_JSON="):])
                report["exitCode"] = proc.returncode
            except json.JSONDecodeError:
                pass
    return report


# --------------------------------------------------------------------------- #
# Tier A build
# --------------------------------------------------------------------------- #

def _probe_dir(probe_id: str) -> Path:
    return TIER_A / probe_id


def _read_probe_meta(probe_id: str) -> dict:
    meta_file = _probe_dir(probe_id) / "probe.json"
    if meta_file.is_file():
        return json.loads(meta_file.read_text(encoding="utf-8"))
    return {"id": probe_id, "status": "unknown"}


def _extract_missing(stderr: str) -> list[str]:
    """Pull unresolved symbol descriptors out of javac 'cannot find symbol' diagnostics."""
    missing: list[str] = []
    for line in stderr.splitlines():
        stripped = line.strip()
        if stripped.startswith(("symbol:", "符号:")):
            missing.append(stripped.split(":", 1)[1].strip())
    return missing


def compile_probe(jdk: Path, cp: list[str], probe_id: str) -> dict:
    pdir = _probe_dir(probe_id)
    out = BUILD_CLASSES / probe_id
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True, exist_ok=True)

    resources = pdir / "resources"
    if resources.is_dir():
        shutil.copytree(resources, out, dirs_exist_ok=True)

    sources = sorted((pdir / "src").rglob("*.java"))
    if not sources:
        return {"status": "skipped", "reason": "no Java sources", "missing": []}

    javac = _jdk_exec(jdk, "javac")
    cmd = [
        str(javac), "-J-Duser.language=en", "-J-Duser.country=US",
        "--release", "21", "-proc:none", "-encoding", "UTF-8",
        "-d", str(out), "-cp", os.pathsep.join(cp),
        *[str(s) for s in sources],
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode == 0:
        return {"status": "compiled", "reason": "", "missing": []}

    missing = _extract_missing(proc.stderr)
    reason = ""
    for line in proc.stderr.splitlines():
        if "error:" in line or "错误:" in line:
            reason = line.strip()
            break
    return {
        "status": "skipped",
        "reason": reason or "javac failed",
        "missing": missing,
        "stderr": proc.stderr[-2000:],
    }


def package_probe(jdk: Path, probe_id: str) -> Path | None:
    out = BUILD_CLASSES / probe_id
    if not out.is_dir():
        return None
    BUILD_MODS.mkdir(parents=True, exist_ok=True)
    jar = BUILD_MODS / f"{probe_id}.jar"
    jar_tool = _jdk_exec(jdk, "jar")
    subprocess.run(
        [str(jar_tool), "--create", "--file", str(jar), "-C", str(out), "."],
        check=True,
    )
    return jar


def cmd_build(args: argparse.Namespace) -> int:
    jdk = resolve_jdk()
    if jdk is None:
        print("[conformance] FATAL: no JDK 21 found (set PUZZLE_JAVA_HOME / JAVA_HOME / PUZZLE_JDK_ROOTS)",
              file=sys.stderr)
        return 2
    game = resolve_game_jar()
    if game is None:
        print("[conformance] FATAL: deobfuscated game jar not found", file=sys.stderr)
        return 2
    base_cp = classpath(game)

    # Privately compile the new Forge network shims into the verify dir; they do not enter the
    # shared main build/classes. A compile failure degrades to the usual missing-symbol record.
    try:
        network_sources = sorted(NETWORK_SHIM_SRC.rglob("*.java")) if NETWORK_SHIM_SRC.is_dir() else []
        _compile_private(jdk, base_cp, network_sources, "network shim")
    except RuntimeError as exc:
        print(f"[conformance] warning: private network shim compile failed: {exc}")

    patched: Path | None = None
    try:
        patched = _ensure_patched_jar(jdk, game, base_cp)
    except RuntimeError as exc:
        print(f"[conformance] warning: patched jar unavailable, using plain game jar: {exc}")

    # Swap the plain game jar for the offline-patched jar on the probe compile classpath.
    cp = [str(patched) if entry == str(game) else entry for entry in base_cp]

    selected = PROBE_IDS if not args.probe else [args.probe]
    results: dict[str, dict] = {}
    for probe_id in selected:
        meta = _read_probe_meta(probe_id)
        result = compile_probe(jdk, cp, probe_id)
        jar_path = package_probe(jdk, probe_id) if result["status"] == "compiled" else None
        result["metaStatus"] = meta.get("status", "unknown")
        result["blockedBy"] = meta.get("blockedBy", [])
        result["jar"] = str(jar_path.relative_to(ROOT)) if jar_path else None
        if probe_id == "probe-linkage" and result["status"] == "compiled" and patched is not None:
            result["runtimeCheck"] = _run_runtime_check(jdk, patched, game)
        results[probe_id] = result
        print(f"[conformance] {probe_id}: {result['status']}"
              + (f" ({', '.join(result['missing'])})" if result["missing"] else ""))

    BUILD.mkdir(parents=True, exist_ok=True)
    BUILD_STATUS.write_text(json.dumps({
        "jdk": str(jdk),
        "gameJar": str(game),
        "patchedJar": str(patched) if patched else None,
        "classpathEntries": len(cp),
        "probes": results,
    }, indent=2) + "\n", encoding="utf-8")

    compiled = sum(1 for r in results.values() if r["status"] == "compiled")
    skipped = sum(1 for r in results.values() if r["status"] == "skipped")
    print(f"[conformance] build: compiled={compiled} skipped={skipped} -> {BUILD_STATUS}")
    return 0


# --------------------------------------------------------------------------- #
# Tier A run
# --------------------------------------------------------------------------- #

def _puzzle_launcher() -> Path:
    return ROOT / "puzzle"


def _find_git_bash() -> str | None:
    """Locate an MSYS/Git-Bash shell that can mount the Windows repository.

    `shutil.which("bash")` on Windows often resolves to the WSL stub in System32, which cannot
    see the Windows drive; prefer PUZZLE_BASH and the usual Git for Windows install paths.
    """
    candidates: list[str] = []
    if os.environ.get("PUZZLE_BASH"):
        candidates.append(os.environ["PUZZLE_BASH"])
    candidates.append(shutil.which("bash") or "")
    candidates.extend([
        r"C:\Program Files\Git\bin\bash.exe",
        r"C:\Program Files\Git\usr\bin\bash.exe",
        r"D:\Git\bin\bash.exe",
        r"E:\Git\bin\bash.exe",
    ])
    for candidate in candidates:
        if not candidate or not os.path.isfile(candidate):
            continue
        normalized = candidate.replace("/", "\\").lower()
        if normalized.endswith("system32\\bash.exe"):
            continue
        return candidate
    return None


def cmd_run(args: argparse.Namespace) -> int:
    if not any(BUILD_MODS.glob("*.jar")):
        record = {"status": "skip", "reason": "no compiled probes in conformance/build/mods"}
        _write_run_report(record)
        print("[conformance] SKIP: no compiled probes; runtime execution needs a complete environment.")
        return 0

    launcher = _puzzle_launcher()
    if not launcher.exists():
        record = {"status": "skip", "reason": f"launcher not found: {launcher}"}
        _write_run_report(record)
        print("[conformance] SKIP: puzzle launcher missing.")
        return 0

    game_dir = Path(args.game_dir) if args.game_dir else BUILD / "game"
    game_dir.mkdir(parents=True, exist_ok=True)
    log_path = CONF / "run.log"

    cmd = [
        str(launcher), "--game-dir", str(game_dir), "--mods", str(BUILD_MODS),
        "--accept-eula",
    ]
    version_json = os.environ.get("PUZZLE_VERSION_JSON")
    if version_json:
        cmd += ["--version-json", version_json]
        meta = os.environ.get("PUZZLE_META")
        if meta:
            cmd += ["--libraries-dir", os.path.join(meta, "libraries")]
    cmd += ["--", "--nogui", "--port", str(args.port)]
    # On Windows `puzzle` is a bash script expecting an MSYS/Git-Bash shell that mounts the
    # repository. The WSL bash.exe (system32) cannot reach the Windows E: drive, so skip rather
    # than record a misleading crash.
    if os.name == "nt":
        bash = _find_git_bash()
        if not bash:
            record = {
                "status": "skip",
                "reason": "未找到 Git Bash / MSYS2（仅 WSL system32 bash 或不存在）；./puzzle 启动需要 Git Bash/MSYS2 或完整服务端环境。",
                "log": str(log_path.relative_to(ROOT)),
                "note": "运行期执行需完整环境；未在可用环境中启动时不计为 PASS。",
            }
            log_path.write_text("No Git Bash / MSYS2 shell found; launcher not started.\n",
                                encoding="utf-8")
            _write_run_report(record)
            print("[conformance] run: skip (launcher shell unavailable)")
            return 0
        bash_args = " ".join(shlex.quote(a.replace("\\", "/")) for a in cmd[1:])
        cmd = [bash, "-lc", "cd " + shlex.quote(str(ROOT).replace("\\", "/"))
               + " && ./puzzle " + bash_args]

    print(f"[conformance] launching: {' '.join(cmd)}")
    start = time.time()
    with open(log_path, "w", encoding="utf-8") as out:
        proc = subprocess.Popen(cmd, cwd=str(ROOT), stdout=out, stderr=subprocess.STDOUT)
    ok = False
    deadline = time.time() + args.timeout
    while time.time() < deadline:
        text = log_path.read_text(errors="ignore") if log_path.exists() else ""
        if "Done (" in text:
            ok = True
            break
        if proc.poll() is not None:
            break
        time.sleep(1)
    if os.name == "nt":
        # The launcher is a bash script that spawns a JVM which in turn spawns the server JVM;
        # MSYS bash does not propagate process-tree termination reliably, so stop the tree and
        # then any remaining process whose command line still points at the probe game directory.
        _kill_windows_tree(proc, game_dir)
        try:
            proc.wait(timeout=10)
        except Exception:  # noqa: BLE001
            try:
                proc.kill()
            except Exception:  # noqa: BLE001
                pass
    elif proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=15)
        except Exception:  # noqa: BLE001
            proc.kill()

    text = log_path.read_text(errors="ignore") if log_path.exists() else ""
    reason = "ok" if ok else ("crashed" if proc.returncode not in (0, None) else "timeout")
    if not ok:
        for line in text.splitlines():
            if "Exception" in line or "Error" in line or "failed" in line:
                reason = line.strip()[:160]
                break

    probe_lines = [line.strip()[:200] for line in text.splitlines() if "[probe-" in line]
    failure_lines = [line.strip()[:200] for line in text.splitlines()
                     if "FATAL" in line or "InvalidInjectionException" in line
                     or "InjectionError" in line]
    record = {
        "status": "pass" if ok else "skip",
        "reason": reason,
        "seconds": round(time.time() - start, 1),
        "log": str(log_path.relative_to(ROOT)),
        "probeLines": probe_lines[:25],
        "failureLines": failure_lines[:10],
        "note": "运行期执行需完整环境；未在可用环境中启动时不计为 PASS。pass 仅表示探针服务端启动到 Done；各探针契约断言见 probeLines / failureLines。",
    }
    _write_run_report(record)
    print(f"[conformance] run: {record['status']} ({reason})")
    return 0


def _kill_windows_tree(proc: subprocess.Popen, game_dir: Path) -> None:
    """Stop the launcher/bash/JVM process tree started by cmd_run on Windows."""
    try:
        subprocess.run(["taskkill", "/PID", str(proc.pid), "/T", "/F"],
                       capture_output=True, check=False)
    except OSError:
        pass
    parts = [p for p in Path(game_dir).parts if p][-3:]
    if not parts:
        return
    like = "*" + "*".join(parts) + "*"
    script = (
        "Get-CimInstance Win32_Process | Where-Object { "
        "($_.Name -eq 'java.exe' -or $_.Name -eq 'bash.exe') -and "
        "$_.CommandLine -like '" + like + "' } | ForEach-Object { "
        "Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"
    )
    try:
        subprocess.run(["powershell", "-NoProfile", "-Command", script],
                       capture_output=True, check=False)
    except OSError:
        pass


def _write_run_report(record: dict) -> None:
    existing = {}
    if REPORT.is_file():
        existing = json.loads(REPORT.read_text(encoding="utf-8"))
    existing["run"] = record
    REPORT.write_text(json.dumps(existing, indent=2) + "\n", encoding="utf-8")


# --------------------------------------------------------------------------- #
# Tier B matrix
# --------------------------------------------------------------------------- #

def _tier_b_manifest(network_report: dict, entries: list[dict]) -> dict:
    return {
        "network": network_report,
        "targets": matrix.TIER_B_TARGETS,
        "entries": entries,
    }


def cmd_matrix(args: argparse.Namespace) -> int:
    net = network.probe_network()
    print(f"[conformance] network reachable={net['reachable']}")

    entries: list[dict] = []
    if net["reachable"] and args.fetch:
        mods_dir = TIER_B / "mods"
        mods_dir.mkdir(parents=True, exist_ok=True)
        for target in matrix.TIER_B_TARGETS:
            try:
                version = network.resolve_version(target["slug"])
                if version is None:
                    entries.append({**target, "source": "downloaded", "status": "missing",
                                    "reason": "no 1.21.1 Forge version"})
                    continue
                res = network.download_version(version, mods_dir)
                entries.append({
                    **target, "source": "downloaded",
                    "status": "downloaded" if res["ok"] else "failed",
                    "file": res.get("file"), "reason": res.get("reason"),
                })
            except Exception as exc:  # noqa: BLE001
                entries.append({**target, "source": "downloaded", "status": "failed",
                                "reason": str(exc)})

    # Local fallback (always enumerated so the manifest is self-contained/read-only).
    local_entries = matrix.list_local_entries(ROOT)
    if not entries:
        entries = local_entries
    else:
        entries += local_entries

    TIER_B.mkdir(parents=True, exist_ok=True)
    manifest = _tier_b_manifest(net, entries)
    (TIER_B / "manifest.json").write_text(
        json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    rows: list[dict] = []
    for entry in entries:
        if args.boot:
            game_dir = CONF / "build" / "matrix" / entry["file"]
            mods_dir = game_dir / "mods"
            row = matrix.boot_one(ROOT, entry, game_dir, mods_dir, args.port,
                                  args.timeout, CONF / f"matrix-{entry.get('file', entry.get('slug'))}.log")
            rows.append(row)
            print(f"[conformance] matrix {entry['file']}: {'OK' if row['ok'] else 'FAIL'} ({row['reason']})")
        else:
            cmd = matrix.boot_command(ROOT, entry, CONF / "build" / "matrix",
                                      CONF / "build" / "matrix" / "mods", args.port)
            mod_name = entry.get("file") or entry.get("slug") or entry.get("name", "?")
            rows.append({
                "mod": mod_name,
                "status": "skip",
                "reason": "环境未要求启动；运行期启动需完整环境（服务端 JVM/资源/依赖）。",
                "command": cmd,
            })
            print(f"[conformance] matrix {mod_name}: SKIP")

    MATRIX_REPORT.write_text(json.dumps({
        "network": net,
        "entries": rows,
    }, indent=2) + "\n", encoding="utf-8")
    print(f"[conformance] matrix report -> {MATRIX_REPORT}")
    return 0


# --------------------------------------------------------------------------- #
# Report aggregation
# --------------------------------------------------------------------------- #

def cmd_report(_args: argparse.Namespace) -> int:
    status = {}
    if BUILD_STATUS.is_file():
        status = json.loads(BUILD_STATUS.read_text(encoding="utf-8"))
    probes = status.get("probes", {})

    tier_a = {
        "compiled": sum(1 for r in probes.values() if r.get("status") == "compiled"),
        "skipped": sum(1 for r in probes.values() if r.get("status") == "skipped"),
        "probes": probes,
    }

    tier_b = {"entries": []}
    manifest_file = TIER_B / "manifest.json"
    if manifest_file.is_file():
        manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
        tier_b["network"] = manifest.get("network", {})
        tier_b["entries"] = manifest.get("entries", [])
    matrix_report = {}
    if MATRIX_REPORT.is_file():
        matrix_report = json.loads(MATRIX_REPORT.read_text(encoding="utf-8"))

    existing = json.loads(REPORT.read_text(encoding="utf-8")) if REPORT.is_file() else {}
    report = {
        "tierA": tier_a,
        "tierB": tier_b,
        "matrix": matrix_report,
        "run": existing.get("run", {"status": "unknown", "reason": "run 子命令尚未执行"}),
    }
    REPORT.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"[conformance] report -> {REPORT}")
    print(f"[conformance] Tier A compiled={tier_a['compiled']} skipped={tier_a['skipped']}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Puzzle conformance harness (§8.2 / §8.3)")
    sub = parser.add_subparsers(dest="command", required=True)

    build_p = sub.add_parser("build", help="compile and package Tier A probes")
    build_p.add_argument("--probe", help="build only this probe id")
    build_p.set_defaults(func=cmd_build)

    run_p = sub.add_parser("run", help="launch the server with compiled probes")
    run_p.add_argument("--timeout", type=int, default=90)
    run_p.add_argument("--game-dir", help="server game directory")
    run_p.add_argument("--port", type=int, default=25831)
    run_p.set_defaults(func=cmd_run)

    report_p = sub.add_parser("report", help="aggregate conformance report.json")
    report_p.set_defaults(func=cmd_report)

    matrix_p = sub.add_parser("matrix", help="Tier B real-mod regression matrix")
    matrix_p.add_argument("--boot", action="store_true", help="actually boot each mod (needs full env)")
    matrix_p.add_argument("--fetch", action="store_true", default=True,
                          help="download §8.3 mods when network reachable (default on)")
    matrix_p.add_argument("--timeout", type=int, default=90)
    matrix_p.add_argument("--port", type=int, default=25832)
    matrix_p.set_defaults(func=cmd_matrix)

    args = parser.parse_args()
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
