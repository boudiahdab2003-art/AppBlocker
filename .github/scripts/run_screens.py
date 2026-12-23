#!/usr/bin/env python3
"""run_screens.py PART OF: one simulated phone's share of the rendering tests (app/src/androidTest).

The app and its tests are built once, on a machine of their own (screens.yml, "build"), while the phones start.
Building beside a starting phone took five minutes instead of three. This waits for the two files, installs
them and starts the tests as `gradle connectedGithubDebugAndroidTest` does on a PC, with the same runner and the
same options, but without Gradle, which a phone would otherwise spend another minute and a half on.

The judgement is strict because a release hangs on it. Passed means: the runner said how many tests there are,
every one of them came back, none failed, and the runner reached its own end and called it OK. A phone that
dies half-way, an app that crashes, not a single test: all of that is a failure.
"""
import glob
import json
import os
import re
import subprocess
import sys
import tempfile
import time

APP, RUNNER = "com.appblocker", "androidx.test.runner.AndroidJUnitRunner"
SAYS = {0: "ok", -1: "FAILED", -2: "FAILED", -3: "skipped", -4: "skipped"}


def judge(lines, say=print):
    """What is wrong with a run, as a list; empty means passed. [lines] is what `am instrument -r` prints."""
    wrong, total, back, at_end, ok = [], None, 0, None, False
    now, key, since, inside = {}, None, time.time(), None
    for line in lines:
        line = line.rstrip("\r\n")
        if line.startswith("INSTRUMENTATION_STATUS: "):
            key, _, value = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
            now[key] = value
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
            code, key = int(line.split(": ")[1]), None
            if "numtests" in now:
                total = int(now["numtests"])
            test = f"{now.get('class', '?').split('.')[-1]}.{now.get('test', '?')}"
            if code == 1:
                since, inside = time.time(), test
            else:
                back, inside = back + 1, None
                say(f"{back:4} of {total}  {time.time() - since:5.1f} s  {SAYS.get(code, code)}  {test}")
                if code not in (0, -3, -4):
                    wrong.append(f"{test}: {now.get('stack', 'no reason given').strip()}")
            now = {}
        elif line.startswith("INSTRUMENTATION_CODE: "):
            at_end, key = int(line.split(": ")[1]), None
        elif line.startswith(("INSTRUMENTATION_FAILED", "INSTRUMENTATION_ABORTED")) or re.match(r"INSTRUMENTATION_RESULT: (short|long)Msg=", line):
            wrong.append(line)
        elif key:
            now[key] += "\n" + line
        ok = ok or re.match(r"OK \([1-9]\d* tests?\)$", line) is not None
    if not total:
        wrong.append("Not a single test ran.")
    elif back != total:
        wrong.append(f"Only {back} of {total} tests came back.")
    if at_end != -1:
        wrong.append(f"The tests broke off in {inside}." if inside else "The tests broke off before their end.")
    elif not ok and not wrong:
        wrong.append("The runner did not call it OK.")
    return wrong


def gh(*args):
    out = subprocess.run(["gh", *args], capture_output=True, text=True, timeout=120)
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip()[:300])
    return out.stdout


def state(jobs, files):
    """'there', 'failed' or 'busy': the build of this very run."""
    if any(f["name"] == "screens-app" and not f["expired"] for f in files):
        return "there"
    done = [j["conclusion"] for j in jobs if j["name"] == "rendering / build" and j["status"] == "completed"]
    return "failed" if done and done[0] != "success" else "busy"


def fetch(into):
    """Wait for the app and its tests, and return the two files."""
    here = f"repos/{os.environ['GITHUB_REPOSITORY']}/actions/runs/{os.environ['GITHUB_RUN_ID']}"
    start = time.time()
    while time.time() - start < 20 * 60:
        try:
            now = state(*(json.loads(gh("api", f"{here}/{what}?per_page=100"))[what] for what in ("jobs", "artifacts")))
            if now == "there":
                gh("run", "download", os.environ["GITHUB_RUN_ID"], "--repo", os.environ["GITHUB_REPOSITORY"], "-n", "screens-app", "-D", into)
                print(f"The phone was ready {time.time() - start:.0f} s before the app.", flush=True)
                found = sorted(glob.glob(f"{into}/**/*.apk", recursive=True), key=lambda f: "androidTest" in f)
                assert len(found) == 2, f"expected the app and its tests, got {found}"
                return found
            if now == "failed":
                sys.exit("::error::The app could not be built. The reason is in the job \"rendering / build\".")
        except RuntimeError as e:
            print(f"GitHub did not answer ({e}), asking again.", flush=True)
        time.sleep(5)
    sys.exit("::error::The app never arrived.")


def main(part, of):
    adb = os.path.join(os.environ["ANDROID_HOME"], "platform-tools", "adb")
    for apk in fetch(tempfile.mkdtemp()):
        subprocess.run([adb, "install", "-r", "-t", apk], check=True, timeout=300)
    # AndroidJUnitRunner splits by a hash of each test's name, so every test is on exactly one phone.
    run = subprocess.Popen(
        [adb, "shell", "am", "instrument", "-w", "-r", "-e", "numShards", str(of), "-e", "shardIndex", str(part - 1), f"{APP}.test/{RUNNER}"],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace",
    )
    wrong = judge(run.stdout, say=lambda s: print(s, flush=True))
    if run.wait() != 0:
        wrong.append(f"adb ended with {run.returncode}.")
    for w in wrong:
        # The first line names the test and what it measured; the rest is for whoever looks closer.
        print(f"::error::{w.splitlines()[0]}\n{w}\n", flush=True)
    if wrong:
        subprocess.run([adb, "logcat", "-d", "-b", "crash", "-t", "200"], timeout=60)
        sys.exit(1)
    print(f"Phone {part} of {of}: passed.")


if __name__ == "__main__":
    main(int(sys.argv[1]), int(sys.argv[2]))
