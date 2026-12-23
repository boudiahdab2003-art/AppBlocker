#!/usr/bin/env python3
"""The rules that keep an untested version from being released, checked on every push (build.yml).

A release no longer tests the screens again when this exact commit has already passed. That is only as safe as
the answer to "has it?", and as the wiring of the workflows around it. Both are checked here, in a second.
"""
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from screens_passed import ours, verdict  # noqa: E402

HERE = Path(__file__).resolve().parent.parent
REPO = "someone/AppBlocker"
problems = []


def check(what, got, want):
    if got != want:
        problems.append(f"{what}: expected {want!r}, got {got!r}")


def job(name, conclusion="success", status=None):
    return {"name": name, "status": status or "completed", "conclusion": conclusion if not status else None}


def phones(*conclusions, of=3):
    return [job(f"rendering / phone {i} of {of}", c) for i, c in enumerate(conclusions, 1)]


LOOK, BUILD = job("rendering / look"), job("build")
ok, bad = "success", "failure"

# ---- what counts as proof ---------------------------------------------------------------------------------
check("all three phones passed", verdict("completed", [BUILD, LOOK, *phones(ok, ok, ok)]), "passed")
check("the rest of the run does not matter", verdict("in_progress", [job("build", status="in_progress"), LOOK, *phones(ok, ok, ok)]), "passed")
for broken in (bad, "cancelled", "timed_out", "skipped", "neutral", None):
    for at in range(3):
        three = [ok, ok, ok]
        three[at] = broken
        check(f"phone {at + 1} said {broken}", verdict("completed", [LOOK, *phones(*three)]), "no")
check("a phone is missing", verdict("completed", [LOOK, *phones(ok, ok)]), "no")
check("the first phone is missing", verdict("completed", [LOOK, *phones(ok, ok, ok)[1:]]), "no")
check("phones of two different splits", verdict("completed", [LOOK, *phones(ok, ok, ok), *phones(ok, ok, ok, ok, of=4)[3:]]), "no")
check("nothing but the build", verdict("completed", [BUILD]), "no")
check("no jobs at all", verdict("completed", []), "no")
check("took over a result, tested nothing itself", verdict("completed", [LOOK, job("rendering / phone ${{ matrix.part }} of 3", "skipped")]), "no")
check("a push on a working branch does not test", verdict("completed", [BUILD, job("rendering", "skipped")]), "no")
check("the names from before 23 Dec 2026", verdict("completed", [BUILD, job("rendering")]), "no")
check("somebody else's phone", verdict("completed", [job("other / phone 1 of 1")]), "no")

# ---- what is worth waiting for ----------------------------------------------------------------------------
check("just begun", verdict("queued", []), "running")
check("still looking", verdict("in_progress", [BUILD, job("rendering / look", status="in_progress")]), "running")
check("looked, phones not listed yet", verdict("in_progress", [job("build", status="in_progress"), LOOK]), "running")
check("one phone still busy", verdict("in_progress", [LOOK, *phones(ok, ok), job("rendering / phone 3 of 3", status="in_progress")]), "running")
check("busy, but one has already failed", verdict("in_progress", [LOOK, *phones(bad, ok), job("rendering / phone 3 of 3", status="in_progress")]), "no")
check("a working branch that only builds", verdict("in_progress", [job("build", status="in_progress"), job("rendering", "skipped")]), "no")

# ---- whose runs count -------------------------------------------------------------------------------------
run = {"id": 7, "path": ".github/workflows/build.yml", "event": "push", "head_repository": {"full_name": REPO}}
check("our own", ours(run, REPO, "8"), True)
check("this very run", ours(run, REPO, "7"), False)
check("a pull request tests a merge, not the commit", ours({**run, "event": "pull_request"}, REPO, "8"), False)
check("a copy of the project", ours({**run, "head_repository": {"full_name": "stranger/AppBlocker"}}, REPO, "8"), False)
check("a deleted copy", ours({**run, "head_repository": None}, REPO, "8"), False)
check("another workflow", ours({**run, "path": ".github/workflows/other.yml"}, REPO, "8"), False)


# ---- the wiring ---------------------------------------------------------------------------------------------
def text(name):
    return re.sub(r"(?m)^\s*#.*\n", "", (HERE / "workflows" / name).read_text(encoding="utf-8"))


def jobs_of(name):
    """job id -> its text"""
    body = text(name).split("\njobs:\n", 1)[1]
    parts = re.split(r"(?m)^  (\w+):\n", body)
    return dict(zip(parts[1::2], parts[2::2]))


def steps_of(body):
    """step name -> its text"""
    parts = re.split(r"(?m)^      - ", body)[1:]
    return {(re.search(r"(?m)^(?:\s*)name: (.+)$", p) or [None, p.split("\n")[0]])[1].strip(): p for p in parts}


screens, build, publish = jobs_of("screens.yml"), jobs_of("build.yml"), jobs_of("publish.yml")
count = re.search(r"part: \[([\d, ]+)\]", screens["phone"])
parts = [int(x) for x in count.group(1).split(",")]
check("the parts count up from 1", parts, list(range(1, len(parts) + 1)))
check("the phones are named as screens_passed.py reads them", f"name: phone ${{{{ matrix.part }}}} of {len(parts)}\n" in screens["phone"], True)
check("each phone is told how many there are", f"run_screens.sh ${{{{ matrix.part }}}} {len(parts)}\n" in screens["phone"], True)
check("the phones run unless the answer is exactly true", "    if: needs.look.outputs.passed != 'true'\n" in screens["phone"], True)
check("nothing may excuse a failing test", "continue-on-error" in "".join(map(text, ("screens.yml", "build.yml", "publish.yml"))), False)
for name, jobs in (("build.yml", build), ("publish.yml", publish)):
    check(f"{name} tests the screens in the shared file", "    uses: ./.github/workflows/screens.yml\n" in jobs["rendering"], True)
check("a release waits for the screens", "    needs: rendering\n" in publish["publish"], True)
check("and has no way around them", re.search(r"(?m)^    if:|always\(\)|failure\(\)|cancelled\(\)", publish["publish"]), None)
check("only the release waits for another run", re.findall(r"reuse: (.+)", text("build.yml")), ["${{ github.event_name == 'push' && 'yes' || 'no' }}"])

# Everything that leaves the machine happens on master only, so a release can be rehearsed on any other branch.
steps = steps_of(publish["publish"])
outward = {n for n, s in steps.items() if re.search(r"git push|git tag|gh release|gh api|curl |upload-artifact", s)}
check("the steps that publish", outward, {"Update changelog, commit and tag", "Publish GitHub release", "Push the version bump to master"})
for n in sorted(outward):
    check(f"'{n}' is locked to master", "        if: github.ref == 'refs/heads/master'\n" in steps[n], True)
names = list(steps)
check("the tests and the signature come first", max(names.index("Run unit tests and build the signed APK"), names.index("Verify release signature")) < min(names.index(n) for n in outward) if outward else None, True)

for p in problems:
    print(f"::error::{p}")
print(f"{len(problems)} problems" if problems else "The release gate holds.")
sys.exit(1 if problems else 0)
