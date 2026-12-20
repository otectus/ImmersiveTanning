#!/usr/bin/env python3
"""Full-modpack acceptance test for Immersive Tanning against the Ultima CurseForge instance.

Launches an isolated copy of the pack offline, using the launcher's installed libraries (same approach as
UltimaKingdoms/tools/client-test/production_client.py). The real instance is never modified: jars are cloned
privately, everything else is copied into build/packtest/<label>/.

While the client runs, the game window's real on-screen pixels are captured with grim (Hyprland), so a window that
stops presenting (for example stuck on Forge's early loading screen) is detected even when the log shows the game
reaching the title screen. The immersive_tanning_smoketest agent (build/libs/*-smoketest.jar) then creates a flat world,
checks the tanning data and the pack integration (--expect groups, see src/smokeTest/.../PackChecks.java), stages real
kills, takes framebuffer screenshots and quits.

Usage:
  python3 tools/packtest/ultima_pack_test.py [--label NAME] [--without-mod] [--mod-jar PATH]
         [--early-window-control true|false] [--expect dragn,lycanites,alexsmobs,butchery,magic,bench,trades,iceandfire,knife]
         [--extra-mod JAR ...] [--genetic-animals] [--pack-mods PREFIX,PREFIX|none] [--timeout 900]
Exit code 0 = PASS.

--extra-mod adds a jar the pack does not have to the copy; --genetic-animals adds the pinned Genetic Animals release
(build/compat/, from `gradlew geneticAnimalsJar`, hash-checked there) for the `geneticanimals` group. --pack-mods keeps only the pack's jars whose file names start with one of the
prefixes (`none`: no pack jars), for a small isolated instance on the same Forge install, e.g. `--genetic-animals
--pack-mods jei,butchery --expect geneticanimals`.
"""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parents[2]
INSTALL = pathlib.Path('/home/otectus/Documents/curseforge/minecraft/Install')
sys.path.insert(0, str(ROOT.parents[1] / '.mcmod-tools'))
from pack_launcher import analyse, capture, forge_command
from test_workspace import record, stage_pack, ultima_pack

PACK = ultima_pack()
FORGE_VERSION = 'forge-47.4.23'
HEAP = '10624M'  # the instance's allocatedMemory
# Installed builds of this mod are left out of the copy.
OWN_JAR_PREFIXES = ('immersive-tanning', 'immersive_tanning')
# The title screen: ModernFix's start-up line in the pack, the agent's own line in a --pack-mods instance without it.
TITLE_MARKERS = ('seconds to start', 'SMOKETEST title screen reached')


def build_instance(work, mod_jar, agent_jar, early_window_control, extra_mods=(), pack_mods=None, left_out=()):
    def selected(jar):
        if not jar.name.endswith('.jar') or jar.name.startswith(OWN_JAR_PREFIXES) or jar.name.startswith(tuple(left_out)):
            return False
        if pack_mods is not None and not jar.name.lower().startswith(tuple(pack_mods)):
            return False
        return True

    jars = (jar for jar in sorted((PACK / 'mods').iterdir()) if selected(jar))
    staged = stage_pack(PACK, work, jars, [mod_jar, agent_jar, *extra_mods])
    options = work / 'options.txt'
    if options.exists():
        lines = options.read_text().splitlines()
        overrides = {'fullscreen': 'false', 'pauseOnLostFocus': 'false', 'soundCategory_master': '0.0',
                     'onboardAccessibility': 'false', 'skipMultiplayerWarning': 'true', 'joinedFirstServer': 'true'}
        seen = set()
        for i, line in enumerate(lines):
            key = line.split(':', 1)[0]
            if key in overrides:
                lines[i] = f'{key}:{overrides[key]}'
                seen.add(key)
        lines += [f'{k}:{v}' for k, v in overrides.items() if k not in seen]
        options.write_text('\n'.join(lines) + '\n')
    fml = work / 'config' / 'fml.toml'
    if early_window_control is not None and fml.exists():
        text = re.sub(r'earlyWindowControl\s*=\s*\w+', f'earlyWindowControl = {early_window_control}', fml.read_text())
        fml.write_text(text)
    # MCA's first-join destiny flow can teleport the player away from the stations the agent stages; the copy skips
    # it. (Origins' choice is made by the agent, as a player would.) Unlink first so a linked file is never written.
    mca = work / 'config' / 'mca.json'
    if mca.exists():
        text = re.sub(r'"launchIntoDestiny"\s*:\s*true', '"launchIntoDestiny": false', mca.read_text())
        mca.unlink()
        mca.write_text(text)
    return staged


def launch_command(work, props):
    return forge_command(work, props, 'ImmersiveTanningPackTest', INSTALL, FORGE_VERSION, HEAP)


def pinned(title, jar_name, sha1, task):
    """A pinned optional mod from build/compat/, checked against gradle.properties."""
    jar = ROOT / 'build' / 'compat' / jar_name
    if not jar.exists():
        raise SystemExit(f'Missing {jar}: run the {task} Gradle task first')
    if hashlib.sha1(jar.read_bytes()).hexdigest() != sha1:
        raise SystemExit(f'{jar} is not the verified {title} release (SHA-1 differs from gradle.properties)')
    return jar


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--label', default=time.strftime('%Y%m%d-%H%M%S'))
    parser.add_argument('--mod-jar', type=pathlib.Path)
    parser.add_argument('--without-mod', action='store_true')
    parser.add_argument('--early-window-control', choices=['true', 'false'])
    parser.add_argument('--expect', default='')
    parser.add_argument('--timeout', type=int, default=900)
    parser.add_argument('--extra-mod', type=pathlib.Path, action='append', default=[],
                        help='another mod jar to add to the copy (repeatable)')
    parser.add_argument('--genetic-animals', action='store_true',
                        help='add the pinned Genetic Animals release from build/compat/')
    parser.add_argument('--pack-mods', help='only the pack jars starting with these comma-separated prefixes, or none')
    parser.add_argument('--observe-after-title', type=int, default=30,
                        help='seconds to keep watching after the title screen when no agent runs')
    args = parser.parse_args()

    libs = ROOT / 'build' / 'libs'
    mod_jar = agent_jar = None
    if not args.without_mod:
        mod_jar = args.mod_jar or max((p for p in libs.glob('immersive-tanning-*.jar') if not p.stem.endswith('-smoketest')),
                                      key=lambda p: p.stat().st_mtime)
        agent_jar = max(libs.glob('immersive-tanning-*-smoketest.jar'), key=lambda p: p.stat().st_mtime)
    extra_mods = list(args.extra_mod)
    versions = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text().splitlines()
                    if '=' in line and not line.startswith('#'))
    if args.genetic_animals:
        extra_mods.append(pinned('Genetic Animals', f"genetic-animals-{versions['genetic_animals_version']}.jar",
                                 versions['genetic_animals_sha1'], 'geneticAnimalsJar'))
    for extra in extra_mods:
        if not extra.is_file():
            raise SystemExit(f'Missing extra mod {extra}')
    pack_mods = None
    if args.pack_mods is not None:
        pack_mods = [] if args.pack_mods == 'none' else [p.strip().lower() for p in args.pack_mods.split(',') if p.strip()]
    work = ROOT / 'build' / 'packtest' / args.label
    if work.exists():
        raise SystemExit(f'Refusing to reuse {work}')
    work.mkdir(parents=True)
    linked = build_instance(work, mod_jar, agent_jar, args.early_window_control, extra_mods, pack_mods)
    props = {}
    if agent_jar:
        props = {'immersive_tanning.smoketest.output': str(work), 'immersive_tanning.smoketest.expect': args.expect}
    cmd = launch_command(work, props)
    artifacts = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in [mod_jar, agent_jar, *extra_mods] if p}
    (work / 'launch.json').write_text(json.dumps({'pack_source': str(PACK), 'command': cmd, 'artifacts': artifacts, 'pack_jars': linked,
                                                  'pack_mods_filter': pack_mods, 'extra_mods': [p.name for p in extra_mods],
                                                  'early_window_control': args.early_window_control}, indent=2))
    print(f'[packtest] {work.name}: {linked} pack jars, mod={mod_jar.name if mod_jar else "none"}, '
          f'extra={[p.name for p in extra_mods]}, earlyWindowControl={args.early_window_control or "pack default"}', flush=True)

    captures = work / 'captures'
    captures.mkdir()
    log_path = work / 'client.log'
    start = time.time()
    title_at = None
    frames = []  # (seconds, red fraction, digest, file)
    with log_path.open('w') as log:
        proc = subprocess.Popen(cmd, cwd=work, stdout=log, stderr=subprocess.STDOUT)
        next_capture = 0.0
        while proc.poll() is None:
            now = time.time() - start
            if now > args.timeout:
                proc.terminate()
                try:
                    proc.wait(20)
                except subprocess.TimeoutExpired:
                    proc.kill()
                break
            if title_at is None and any(marker in log_path.read_text(errors='replace') for marker in TITLE_MARKERS):
                title_at = now
                print(f'[packtest] title screen logged at {now:.0f}s', flush=True)
            if now >= next_capture:
                next_capture = now + 5
                shot = capture(proc.pid, captures / f'{int(now):04d}.png')
                if shot:
                    red, digest = analyse(shot)
                    frames.append((round(now, 1), round(red, 3), digest, shot.name))
            if agent_jar is None and title_at is not None and now - title_at > args.observe_after_title:
                proc.terminate()
                try:
                    proc.wait(20)
                except subprocess.TimeoutExpired:
                    proc.kill()
                break
            time.sleep(1)
    elapsed = time.time() - start

    # Verdicts.
    text = log_path.read_text(errors='replace')
    after_title = [f for f in frames if title_at is not None and f[0] >= title_at + 20]
    if title_at is None:
        freeze = 'NO_TITLE'
    elif len(after_title) < 3:
        freeze = 'UNOBSERVED'
    elif all(f[1] > 0.5 for f in after_title):
        freeze = 'FROZEN'
    else:
        freeze = 'OK'
    handoff_error = 'trouble handing off the window' in text or 'ERROR DISPLAY' in text
    if handoff_error:
        freeze = 'EARLY_DISPLAY_HANDOFF_FAILED'
    own_frames = sorted(set(own_traces(text)))
    crashes = sorted(p.name for p in (work / 'crash-reports').glob('*.txt')) if (work / 'crash-reports').is_dir() else []
    own_errors = [line for line in text.splitlines()
                  if ('/ERROR]' in line or '/FATAL]' in line) and ('immersive_tanning' in line or 'immersivetanning' in line)]
    result = None
    if (work / 'smoketest-result.json').exists():
        result = json.loads((work / 'smoketest-result.json').read_text())
    passed = (freeze in ('OK', 'UNOBSERVED') and title_at is not None and not own_frames and not own_errors and not crashes
              and (agent_jar is None or (result is not None and result.get('pass'))))
    summary = {'pass': passed, 'freeze': freeze, 'title_seconds': title_at, 'elapsed_seconds': round(elapsed),
               'exit_code': proc.returncode, 'agent_result': result, 'own_stack_frames': own_frames[:20],
               'own_error_lines': own_errors[:20], 'crash_reports': crashes, 'frames': frames}
    record(ROOT.name, work, summary)
    print(f'[packtest] {"PASS" if passed else "FAIL"}: freeze={freeze}, title={title_at and round(title_at)}s, '
          f'agent={result and result.get("pass")}, own stack traces={len(own_frames)}, own errors={len(own_errors)}, '
          f'crash reports={len(crashes)}')
    print(f'[packtest] evidence: {work}/summary.json, {work}/client.log, {captures}/')
    sys.exit(0 if passed else 1)


# Frames from these packages never decide who threw: the first frame outside them names the responsible mod.
PLATFORM_PACKAGES = ('java.', 'javax.', 'jdk.', 'sun.', 'net.minecraft.', 'com.mojang.', 'net.minecraftforge.',
                     'cpw.mods.', 'org.spongepowered.', 'com.llamalad7.', 'com.google.', 'it.unimi.', 'io.netty.',
                     'org.apache.', 'org.lwjgl.')


# Our wrappers that only delegate to another mod's (or vanilla's) code: villager trade listings. When the exception was
# thrown deeper, in the listing they wrap (JustEnoughResources asks every listing for an offer with no trader), they
# are skipped like platform frames; as the innermost frame they still count.
PASS_THROUGH_FRAMES = ('com.otectus.immersivetanning.leather.BindingLeather.lambda$trade$',
                       'com.otectus.immersivetanning.compat.villager.TanningVillagerTrades.lambda$villageMade$',
                       # The agent, as a caller only (creating its world, other mods' data errors are logged from
                       # inside it: Butchery's Farmer's Delight recipes in a --pack-mods instance). Its own throws count.
                       'com.otectus.immersivetanning.smoketest.')
# How the agent marks an intentional test failure.
EXPECTED_FAILURE = '(expected in this test)'


def own_traces(text):
    """Innermost non-platform frame of every stack trace (and each Caused by) that belongs to Immersive Tanning.

    Our frames deeper in a stack do not count: the pack-test agent creating a world is on the stack whenever
    another mod's reload listener logs an exception, and that exception is not ours."""
    found, current, message = [], [], ''
    for line in text.splitlines() + ['']:
        stripped = line.strip()
        if stripped.startswith('at '):
            current.append(stripped)
            continue
        if current:
            first = next((f for i, f in enumerate(current) if not f[3:].startswith(PLATFORM_PACKAGES)
                          and not (i > 0 and f[3:].startswith(PASS_THROUGH_FRAMES))), None)
            if first and first[3:].startswith('com.otectus.immersivetanning') and not message.endswith(EXPECTED_FAILURE):
                found.append(first)
            current = []
        message = stripped
    return found


if __name__ == '__main__':
    main()
