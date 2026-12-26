#!/usr/bin/env python3
"""The rules that keep an untested version from being released, checked on every push (build.yml).

A release no longer tests the screens or builds the app again when this exact commit has already been through
it. That is only as safe as four things, all checked here in a second: the answer to "has it?"
(already_done.py), the judgement on a phone's tests (run_screens.py), what the fast lane lets through
(fast_lane.py), and the wiring of the workflows.
A release runs this too, on itself.
"""
import contextlib
import io
import json
import os
import re
import sys
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).parent))
import already_done  # noqa: E402
import fast_lane  # noqa: E402
from already_done import app, ours, screens  # noqa: E402
from run_screens import judge, state  # noqa: E402

WORKFLOWS = Path(__file__).resolve().parent.parent / "workflows"
problems = []


def check(what, got, want):
    if got != want:
        problems.append(f"{what}: expected {want!r}, got {got!r}")


def job(name, conclusion="success", status=None):
    return {"name": name, "status": status or "completed", "conclusion": conclusion if not status else None}


def phones(*conclusions, of=3):
    return [job(f"rendering / phone {i} of {of}", c) for i, c in enumerate(conclusions, 1)]


LOOK, BUILD = job("rendering / look"), job("build")
BUILDING = job("build", status="in_progress")
ok, bad = "success", "failure"
NOT_A_PASS = (bad, "cancelled", "timed_out", "skipped", "neutral", None)

# ---- the screens: what counts as proof --------------------------------------------------------------------
check("all three phones passed", screens("completed", [BUILD, LOOK, *phones(ok, ok, ok)]), "passed")
check("the rest of the run does not matter", screens("in_progress", [BUILDING, LOOK, *phones(ok, ok, ok)]), "passed")
for broken in NOT_A_PASS:
    for at in range(3):
        three = [ok, ok, ok]
        three[at] = broken
        check(f"phone {at + 1} said {broken}", screens("completed", [LOOK, *phones(*three)]), "no")
check("a phone is missing", screens("completed", [LOOK, *phones(ok, ok)]), "no")
check("the first phone is missing", screens("completed", [LOOK, *phones(ok, ok, ok)[1:]]), "no")
check("phones of two different splits", screens("completed", [LOOK, *phones(ok, ok, ok), *phones(ok, ok, ok, ok, of=4)[3:]]), "no")
check("nothing but the build", screens("completed", [BUILD]), "no")
check("no jobs at all", screens("completed", []), "no")
check("took over a result, tested nothing itself", screens("completed", [LOOK, job("rendering / phone ${{ matrix.part }} of 3", "skipped")]), "no")
check("a push on a working branch does not test", screens("completed", [BUILD, job("rendering", "skipped")]), "no")
check("the names from before 23 Dec 2026", screens("completed", [BUILD, job("rendering")]), "no")
check("somebody else's phone", screens("completed", [job("other / phone 1 of 1")]), "no")

# ---- the screens: what is worth waiting for ---------------------------------------------------------------
check("just begun", screens("queued", []), "running")
check("still looking", screens("in_progress", [BUILD, job("rendering / look", status="in_progress")]), "running")
check("looked, phones not listed yet", screens("in_progress", [BUILDING, LOOK]), "running")
check("one phone still busy", screens("in_progress", [LOOK, *phones(ok, ok), job("rendering / phone 3 of 3", status="in_progress")]), "running")
check("busy, but one has already failed", screens("in_progress", [LOOK, *phones(bad, ok), job("rendering / phone 3 of 3", status="in_progress")]), "no")
check("a working branch that only builds", screens("in_progress", [BUILDING, job("rendering", "skipped")]), "no")

# ---- the app: what counts as proof ------------------------------------------------------------------------
rehearsal = {"path": ".github/workflows/publish.yml", "status": "completed", "conclusion": ok}
APP = [job("app"), LOOK, *phones(ok, ok, ok)]
kept = [{"name": "screens-app", "expired": False}, {"name": "AppBlocker-v1.212", "expired": False}]
check("a rehearsal built this version", app(rehearsal, APP, kept, "v1.212"), True)
check("the phones are still busy, the app is done", app({**rehearsal, "status": "in_progress"}, [job("app"), LOOK], kept, "v1.212"), True)
check("it built another version", app(rehearsal, APP, kept, "v1.213"), False)
check("a name that only begins the same", app(rehearsal, APP, kept, "v1.21"), False)
check("it kept nothing", app(rehearsal, APP, [], "v1.212"), False)
check("GitHub has thrown it away since", app(rehearsal, APP, [{**kept[1], "expired": True}], "v1.212"), False)
check("still building", app(rehearsal, [job("app", status="in_progress")], kept, "v1.212"), False)
check("no such job", app(rehearsal, APP[1:], kept, "v1.212"), False)
check("a file of that name from the Build check", app({**rehearsal, "path": ".github/workflows/build.yml"}, APP, kept, "v1.212"), False)
for broken in NOT_A_PASS:
    check(f"the building ended with {broken}", app(rehearsal, [job("app", broken)], kept, "v1.212"), False)


# ---- a phone's tests: what counts as passed ---------------------------------------------------------------
def said(code, test="fits", total=3, **more):
    fields = {"class": "com.appblocker.FontScaleTest", "current": 1, "numtests": total, "test": test, **more}
    return [f"INSTRUMENTATION_STATUS: {k}={v}" for k, v in fields.items()] + [f"INSTRUMENTATION_STATUS_CODE: {code}"]


def report(*codes, total=3, end=-1, last="OK (3 tests)"):
    lines = [line for c in codes for line in said(1, total=total) + said(c, total=total, stack="java.lang.AssertionError: 312 px wide\n\tat x")]
    return "\n".join(lines + ["INSTRUMENTATION_RESULT: stream=", "", "Time: 9.1", "", last, "", ""] * (last is not None)
                     + [f"INSTRUMENTATION_CODE: {end}"] * (end is not None)).split("\n")


def wrong(*codes, **how):
    return [w.split("\n")[0] for w in judge(report(*codes, **how), say=lambda _: None)]


check("three tests passed", wrong(0, 0, 0), [])
check("one is not meant for this phone", wrong(0, -4, 0), [])
check("one is switched off", wrong(0, -3, 0, last="OK (2 tests)"), [])
check("a single test", wrong(0, total=1, last="OK (1 test)"), [])
check("one failed", wrong(0, -2, 0, last="FAILURES!!!"), ["FontScaleTest.fits: java.lang.AssertionError: 312 px wide"])
check("one threw", wrong(0, -1, 0, last="FAILURES!!!"), ["FontScaleTest.fits: java.lang.AssertionError: 312 px wide"])
check("one failed and the runner says OK all the same", wrong(0, -2, 0), ["FontScaleTest.fits: java.lang.AssertionError: 312 px wide"])
check("an answer nobody knows", len(wrong(0, 7, 0)), 1)
check("the phone died after two", wrong(0, 0, last=None, end=None), ["Only 2 of 3 tests came back.", "The tests broke off before their end."])
dies = [line for part in (said(1, "a"), said(0, "a"), said(1, "b")) for line in part] + ["INSTRUMENTATION_RESULT: shortMsg=Process crashed.", "INSTRUMENTATION_CODE: 0"]
check("the app crashed, and in which test", judge(dies, say=lambda _: None), ["INSTRUMENTATION_RESULT: shortMsg=Process crashed.", "Only 1 of 3 tests came back.", "The tests broke off in FontScaleTest.b."])
check("the app crashed in the third", wrong(0, 0, last=None, end=0), ["Only 2 of 3 tests came back.", "The tests broke off before their end."])
check("all came back, but it broke off", wrong(0, 0, 0, end=None), ["The tests broke off before their end."])
check("all came back, but it never said OK", wrong(0, 0, 0, last="Time: 9.1"), ["The runner did not call it OK."])
check("no tests at all", wrong(total=0, last="OK (0 tests)"), ["Not a single test ran."])
check("every single one switched off", wrong(-3, -3, -3, last="OK (0 tests)"), ["The runner did not call it OK."])
check("silence", judge([], say=None), ["Not a single test ran.", "The tests broke off before their end."])
crash = report(0, 0, 0)[:-1] + ["INSTRUMENTATION_RESULT: shortMsg=Process crashed.", "INSTRUMENTATION_CODE: -1"]
check("crashed at the very end", judge(crash, say=lambda _: None), ["INSTRUMENTATION_RESULT: shortMsg=Process crashed."])
check("not installed", "INSTRUMENTATION_FAILED: x/y" in judge(["INSTRUMENTATION_FAILED: x/y"], say=None), True)

there = [{"name": "screens-app", "expired": False}]
check("the app is there", state([], there), "there")
check("it is still being built", state([job("rendering / build", status="in_progress")], []), "busy")
check("its machine is just tidying up", state([job("rendering / build", status="in_progress")], there), "there")
check("nothing listed yet", state([], []), "busy")
check("the release's own app is another one", state([], kept[1:]), "busy")
for broken in NOT_A_PASS:
    check(f"building ended with {broken}", state([job("rendering / build", broken)], []), "failed")

# ---- whose runs count, for both ---------------------------------------------------------------------------
REPO, SHA = "someone/AppBlocker", "a" * 40
run = {"id": 7, "head_sha": SHA, "path": ".github/workflows/build.yml", "event": "push", "head_repository": {"full_name": REPO}}
check("our own", ours(run, REPO, SHA, "8"), True)
check("a rehearsal", ours({**run, "path": ".github/workflows/publish.yml", "event": "workflow_dispatch"}, REPO, SHA, "8"), True)
check("this very run", ours(run, REPO, SHA, "7"), False)
check("another commit", ours(run, REPO, "b" * 40, "8"), False)
check("a pull request tests a merge, not the commit", ours({**run, "event": "pull_request"}, REPO, SHA, "8"), False)
check("a copy of the project", ours({**run, "head_repository": {"full_name": "stranger/AppBlocker"}}, REPO, SHA, "8"), False)
check("a deleted copy", ours({**run, "head_repository": None}, REPO, SHA, "8"), False)
check("another workflow", ours({**run, "path": ".github/workflows/other.yml"}, REPO, SHA, "8"), False)


# ---- the asking itself, with a pretend GitHub and a pretend clock -----------------------------------------
class Clock:
    now = 0

    def time(self):
        return self.now

    def sleep(self, seconds):
        self.now += seconds


def hiccups(times):
    """What `gh` gives back when the first [times] calls fail, and how often it was called."""
    calls, already_done.time = [], Clock()

    def run(command, **_):
        calls.append(command)
        return SimpleNamespace(returncode=int(len(calls) <= times), stdout="an answer", stderr="HTTP 502")

    already_done.subprocess = SimpleNamespace(run=run)
    try:
        return already_done.gh("api", "x"), len(calls)
    except RuntimeError as e:
        return str(e), len(calls)


check("GitHub answers", hiccups(0), ("an answer", 1))
check("GitHub answers at the third try", hiccups(2), ("an answer", 3))
check("GitHub stays down", hiccups(9), ("HTTP 502", 3))


def asks(what, runs=(), jobs=(), files=(), reuse="wait", download=True):
    """(the answer, seconds waited, what was downloaded). [jobs]: what each look at them shows, the last for good."""
    looks, taken, already_done.time = list(jobs), [], Clock()

    def gh(*args):
        if args[0] == "run":
            if not download:
                raise RuntimeError("HTTP 502")
            return taken.append(args[2:]) or ""
        found = {"/jobs?": ("jobs", looks[0] if looks else []), "/artifacts?": ("artifacts", files), "/runs?": ("workflow_runs", runs)}
        what, value = next(v for k, v in found.items() if k in args[1])
        if value == "down":
            raise RuntimeError("HTTP 502")
        if what == "jobs" and len(looks) > 1:
            looks.pop(0)
        return json.dumps({what: value})

    already_done.gh = gh
    os.environ.update(GITHUB_REPOSITORY=REPO, GITHUB_SHA=SHA, GITHUB_RUN_ID="8", REUSE=reuse)
    with contextlib.redirect_stdout(io.StringIO()):
        return already_done.answer(*what), already_done.time.now, taken


checking = {**run, "status": "in_progress", "conclusion": None, "html_url": "", "head_branch": "x"}
rehearsing = {**checking, "path": ".github/workflows/publish.yml", "event": "workflow_dispatch"}
PASSED, BUSY = [LOOK, *phones(ok, ok, ok)], [LOOK, job("rendering / phone 1 of 3", status="in_progress")]
SCREENS, THE_APP = ("screens",), ("app", "v1.212")
check("a finished result is taken over", asks(SCREENS, [checking], [PASSED], reuse="yes"), (True, 0, []))
check("'no' means no, even then", asks(SCREENS, [checking], [PASSED], reuse="no"), (False, 0, []))
check("nobody has tested this commit", asks(SCREENS), (False, 0, []))
check("waits for the Build check, which passes", asks(SCREENS, [checking], [BUSY, BUSY, PASSED]), (True, 30, []))
check("waits for the Build check, which fails", asks(SCREENS, [checking], [BUSY, [LOOK, *phones(ok, bad, ok)]]), (False, 15, []))
check("does not wait when it was not told to", asks(SCREENS, [checking], [BUSY], reuse="yes"), (False, 0, []))
check("never waits for another release or rehearsal", asks(SCREENS, [rehearsing], [BUSY]), (False, 0, []))
check("does not wait forever", asks(SCREENS, [checking], [BUSY]), (False, already_done.WAIT_SECONDS + already_done.ASK_EVERY, []))
check("GitHub does not answer", asks(SCREENS, "down"), (False, 0, []))
check("GitHub stops answering while waiting", asks(SCREENS, [checking], [BUSY, "down"]), (False, 15, []))
check("the app is fetched from the run that built it", asks(THE_APP, [rehearsing], [APP], kept), (True, 0, [("7", "--repo", REPO, "-n", "AppBlocker-v1.212")]))
check("but only for this version", asks(("app", "v1.213"), [rehearsing], [APP], kept), (False, 0, []))
check("the fetching fails", asks(THE_APP, [rehearsing], [APP], kept, download=False), (False, 0, []))
check("GitHub does not answer about the app", asks(THE_APP, [rehearsing], ["down"], kept), (False, 0, []))


# ---- the fast lane: which changes the phones have nothing to say about ---------------------------------------
MAIN = "app/src/main/java/com/appblocker/"
PLAIN = 'package x\n\nimport android.graphics.Rect\nimport android.view.accessibility.AccessibilityEvent\n\nobject WordSkip {\n    val A = setOf("a")\n}\n'
OTHER = PLAIN.replace('"a"', '"b"')
NAMES = {"BlockThemes", "todayStamp", "SettingsStore", "changelog"}


def fine(path, old=PLAIN, new=OTHER):
    return fast_lane.harmless(path, old, new, NAMES)


check("a rule about blocking", fine(MAIN + "data/WordSkip.kt"), True)
check("the watcher itself", fine(MAIN + "service/BlockerAccessibilityService.kt"), True)
check("a new file of that kind", fine(MAIN + "data/New.kt", old=None), True)
check("one that is gone", fine(MAIN + "data/Old.kt", new=None), True)
check("the settings, and what is new", [fine(MAIN + f"data/{n}.kt", new=OTHER + f"val {v} = 1") for n, v in (("SettingsStore", "SettingsStore"), ("Changelog", "changelog"))], [True, True])
check("notes and unit tests", [fine(p) for p in ("docs/a/b.md", "CLAUDE.md", "store/listing.md", "app/src/test/java/com/appblocker/XTest.kt")], [True] * 4)
for path in (
    MAIN + "ui/WordSkipPicker.kt", MAIN + "MainActivity.kt", MAIN + "admin/AppBlockerAdminReceiver.kt", MAIN + "data/a.txt",
    "app/src/main/res/values/strings.xml", "app/src/main/assets/adult_words_pack.txt", "app/src/main/AndroidManifest.xml",
    "app/src/github/java/com/appblocker/Dist.kt", "app/src/androidTest/java/com/appblocker/FontScaleTest.kt", "app/proguard-rules.pro",
    "app/schemas/com.appblocker.data.BlockerDatabase/11.json", "build.gradle.kts", "gradle.properties", "settings.gradle.kts",
    ".github/workflows/screens.yml", ".github/scripts/run_screens.py", ".github/scripts/fast_lane.py", "something/new.kt", "tools/x.md/y",
):
    check(f"needs the phones: {path}", fine(path), False)
for line in (
    "import androidx.compose.ui.Modifier", "import android.view.View", "import android.view.WindowManager", "import android.widget.TextView",
    "import android.graphics.Canvas", "import androidx.room.Entity", "import android.app.Notification", "import androidx.core.app.NotificationCompat",
    "    val v = android.view.View(c)",
):
    check(f"draws: {line}", fine(MAIN + "service/X.kt", new=PLAIN + line), False)
    check(f"drew until now: {line}", fine(MAIN + "service/X.kt", old=PLAIN + line), False)
for line in ("object BlockThemes {", "internal data class BlockThemes(", "fun todayStamp(): String", "fun Context.todayStamp() = 1", "fun <T> todayStamp() = 1", "val todayStamp = 1"):
    check(f"the phones' tests take it from here: {line}", fine(MAIN + "data/X.kt", new=PLAIN + line), False)
check("it only uses what they take", fine(MAIN + "data/X.kt", new=PLAIN + "private fun x() = BlockThemes.of(todayStamp())"), True)

check("only the comments of a screen", fine(MAIN + "ui/X.kt", "/** Old. */\nval a = 1\n// old\n", "/**\n * New.\n */\nval a = 1\n    // new\n"), True)
check("only its line ends", fine(MAIN + "ui/X.kt", "val a = 1\r\nval b = 2\r\n", "val a = 1\nval b = 2\n"), True)
for new in ("/* x */ val a = 2", "val a = 2 // x", "/* x\n*/ val a = 2", "val a = 1\n*b", 'val a = """\n// shown\n"""'):
    check(f"more than a comment: {new!r}", fine(MAIN + "ui/X.kt", 'val a = """\n// old\n"""' if '"""' in new else "val a = 1", new), False)
GRADLE = 'android {\n        versionCode = 217\n        versionName = "1.216"\n        minSdk = 26\n}\n'
check("the version number moved on", fine("app/build.gradle.kts", GRADLE, GRADLE.replace("217", "218").replace("1.216", "1.217")), True)
check("something else in that file", fine("app/build.gradle.kts", GRADLE, GRADLE.replace("217", "218").replace("26", "27")), False)
check("what the tests take", fast_lane.names_in("import com.appblocker.data.BlockThemes\nimport com.appblocker.ui.Home\nx = com.appblocker.service.KNOWN.y"), {"BlockThemes", "KNOWN"})
check("they take everything", fast_lane.names_in("import com.appblocker.data.BlockThemes\nimport com.appblocker.service.*"), None)


def lane(looks, changed=(MAIN + "data/WordSkip.kt",), fast="true", tests="import com.appblocker.data.BlockThemes"):
    """The answer for the commits c0 (the newest), c1, ...: [looks] has the jobs of the run on each of them."""
    def git(*args):
        if args[0] == "show":
            return PLAIN if args[1].startswith("HEAD:") else OTHER
        return {"log": "\n".join(f"c{i}" for i in range(len(looks))), "grep": tests, "diff": "\0".join(changed) + "\0"}[args[0]]

    def ask(_repo, path, _what):
        if looks[int(path.split("/")[1])] == "down":
            raise RuntimeError("HTTP 502")
        return looks[int(path.split("/")[1])]

    fast_lane.git, fast_lane.ask = git, ask
    fast_lane.runs_of = lambda _repo, sha, _me: [{"id": int(sha[1:]), "status": "completed"}] if looks[int(sha[1:])] else []
    os.environ.update(GITHUB_REPOSITORY=REPO, GITHUB_RUN_ID="8", FAST=fast)
    with contextlib.redirect_stdout(io.StringIO()):
        return fast_lane.answer()


NOTHING, FAILED = [BUILD], [LOOK, *phones(ok, bad, ok)]
check("nothing for the phones since they passed", lane([NOTHING, None, PASSED]), True)
check("nobody asked for the fast lane", [lane([PASSED], fast=f) for f in ("false", "", "True")], [False] * 3)
check("one of the changes needs them", lane([NOTHING, PASSED], changed=(MAIN + "data/WordSkip.kt", MAIN + "ui/X.kt")), False)
check("they have never passed", lane([NOTHING, None, NOTHING]), False)
check("one of them said no since", lane([NOTHING, FAILED, PASSED]), False)
check("one said no, and that was put right", lane([NOTHING, PASSED, FAILED]), True)
check("they were stopped before the end", lane([[LOOK, *phones(ok, "cancelled", ok)], PASSED]), True)
check("GitHub does not answer about one of them", lane([NOTHING, "down", PASSED]), False)
check("no telling what their tests take", lane([PASSED], tests="import com.appblocker.data.*"), False)


# ---- the wiring ---------------------------------------------------------------------------------------------
def text(name):
    return re.sub(r"(?m)^\s*#.*\n", "", (WORKFLOWS / name).read_text(encoding="utf-8"))


def jobs_of(name):
    """job id -> its text"""
    parts = re.split(r"(?m)^  (\w+):\n", text(name).split("\njobs:\n", 1)[1])
    return dict(zip(parts[1::2], parts[2::2]))


def steps_of(body):
    """step name (or the action it uses) -> its text, in order"""
    parts = re.split(r"(?m)^      - ", body)[1:]
    return {re.search(r"(?m)^\s*(?:name|uses): ([^@\n]+)", p)[1]: p for p in parts}


def condition(step):
    found = re.search(r"(?m)^        if: (.+)$", step)
    return found and found[1]


test, build, release = jobs_of("screens.yml"), jobs_of("build.yml"), jobs_of("publish.yml")
parts = [int(x) for x in re.search(r"part: \[([\d, ]+)\]", test["phone"])[1].split(",")]
check("the parts count up from 1", parts, list(range(1, len(parts) + 1)))
check("the phones are named as already_done.py reads them", f"name: phone ${{{{ matrix.part }}}} of {len(parts)}\n" in test["phone"], True)
check("each phone is told how many there are", f"run_screens.py ${{{{ matrix.part }}}} {len(parts)}\n" in test["phone"], True)
for name in ("build", "phone"):
    check(f"'{name}' runs unless one of the two answers is exactly true",
          "    if: needs.look.outputs.passed != 'true' && needs.look.outputs.unchanged != 'true'\n" in test[name], True)
check("where the two answers come from", re.findall(r"(?m)^      (\w+: \$.+)$", test["look"]),
      ["passed: ${{ steps.look.outputs.screens }}", "unchanged: ${{ steps.fast.outputs.fast }}"])
check("the steps of the look", [(n, condition(s)) for n, s in steps_of(test["look"]).items()],
      [("actions/checkout", None), ("May the fast lane leave the phones out?", None), ("Has this commit already passed?", "steps.fast.outputs.fast != 'true'")])
check("the fast lane is only for a release, and only when asked for", re.findall(r"(?m)^ +fast:.*(?:\n {8,}.+)*", "".join(map(text, ("build.yml", "publish.yml")))),
      ['      fast:\n        description: "Fast lane: leave out the simulated phones if no screen has changed since they last passed"\n        type: boolean\n        default: false', "      fast: ${{ inputs.fast }}"])
everything = "".join(map(text, ("screens.yml", "build.yml", "publish.yml")))
check("nothing may excuse a failure or go on after one", re.findall(r"continue-on-error|always\(\)|failure\(\)|cancelled\(\)", everything), [])
for name, jobs in (("build.yml", build), ("publish.yml", release)):
    check(f"{name} tests the screens in the shared file", "    uses: ./.github/workflows/screens.yml\n" in jobs["rendering"], True)
check("only the release waits for another run", re.findall(r"reuse: (.+)", text("build.yml")), ["${{ github.event_name == 'push' && 'yes' || 'no' }}"])
check("a release needs the screens and the app", re.findall(r"(?m)^    (?:needs|if): .+$", release["publish"]), ["    needs: [rendering, app]"])

# Every condition in the release, word for word. Tag, release and version bump happen on master only, so all
# the rest can be rehearsed on any other branch; and the signature is checked whoever built the app.
MASTER, OURSELVES = "github.ref == 'refs/heads/master'", "steps.rehearsed.outputs.app != 'true'"
WANTED = {
    "app": {
        "Check secrets are configured": None,
        "actions/checkout": None,
        "Check the release gate": None,
        "Bump version": None,
        "Has a rehearsal already built it?": None,
        "actions/setup-java": OURSELVES,
        "gradle/actions/setup-gradle": OURSELVES,
        "Write signing config": OURSELVES,
        "Run unit tests and build the signed APK": OURSELVES,
        "Keep the app for the release": None,
    },
    "publish": {
        "actions/checkout": None,
        "Bump version": None,
        "Fetch the app": None,
        "Verify release signature": None,
        "Rehearsal ends here": "github.ref != 'refs/heads/master'",
        "Update changelog, commit and tag": MASTER,
        "Publish GitHub release": MASTER,
        "Push the version bump to master": MASTER,
    },
}
check("the jobs of a release", list(release), ["rendering", *WANTED])
check("only the job that publishes may write", re.findall(r"\w+: write", text("publish.yml")) == ["contents: write"] and "contents: write" in release["publish"], True)
for name, wanted in WANTED.items():
    steps = steps_of(release[name])
    check(f"the steps of '{name}', in order, and what each depends on", [(n, condition(s)) for n, s in steps.items()], list(wanted.items()))
    out = {n for n, s in steps.items() if re.search(r"git push|git tag|gh release|gh api|curl |upload-artifact", s)}
    check(f"what '{name}' sends out", out, {"Keep the app for the release"} if name == "app" else {n for n, c in wanted.items() if c == MASTER})
check("the unit tests are part of building", ":app:testGithubReleaseUnitTest :app:assembleGithubRelease\n" in release["app"], True)

for p in problems:
    print(f"::error::{p}")
print(f"{len(problems)} problems" if problems else "The release gate holds.")
sys.exit(1 if problems else 0)
