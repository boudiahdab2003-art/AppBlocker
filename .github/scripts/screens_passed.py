#!/usr/bin/env python3
"""Has this exact commit already passed the screen tests?

Until 23 Dec 2026 every release tested the screens a second time, eight to eleven minutes, on a commit the
Build check had already passed minutes before: ten of the last ten. This asks GitHub for that first result.

"Passed" needs proof: ONE run of our own workflows, on this very commit, in which EVERY phone ("phone 1 of 3",
"phone 2 of 3", "phone 3 of 3") finished with success. Anything else (no such run, a phone missing, failed or
skipped, GitHub not answering, a mistake in here) is "false", and screens.yml runs the tests. So doubt costs
minutes, never a release that was not tested.

    REUSE=no     do not look, always test
    REUSE=yes    take over a finished result
    REUSE=wait   the same, and if the Build check is testing this commit right now, wait for it

Only the Build check is ever waited for, and it never waits itself: two runs cannot wait for each other.
"""
import json
import os
import re
import subprocess
import sys
import time

PHONE = re.compile(r"^rendering / phone (\d+) of (\d+)$")
OURS = (".github/workflows/build.yml", ".github/workflows/publish.yml")
BUILD_CHECK = OURS[0]
WAIT_SECONDS = 25 * 60
ASK_EVERY = 15


def verdict(run_status, jobs):
    """'passed', 'running' or 'no' for one run, from its jobs as GitHub lists them."""
    mine = [j for j in jobs if j["name"].split(" / ")[0] == "rendering"]
    phones, total = {}, set()
    for j in mine:
        m = PHONE.match(j["name"])
        if m:
            phones[int(m.group(1))] = j
            total.add(int(m.group(2)))
    if any(p["status"] == "completed" and p["conclusion"] != "success" for p in phones.values()):
        return "no"
    if any(j["status"] != "completed" for j in mine):
        return "running"
    if phones:
        whole = len(total) == 1 and set(phones) == set(range(1, max(total) + 1))
        return "passed" if whole else "no"
    # No phone in the list. Either this run does not test the screens (its job says "skipped"), or it has
    # only just begun and GitHub has not listed its phones yet.
    skipped = any(j["conclusion"] == "skipped" for j in mine)
    begun = run_status != "completed" and not skipped and (bool(mine) or not jobs)
    return "running" if begun else "no"


def ours(run, repo, me):
    """Runs of this repository's own code on this commit. A pull request tests a merge, not the commit."""
    return (
        run["path"] in OURS
        and run["event"] in ("push", "workflow_dispatch")
        and (run.get("head_repository") or {}).get("full_name") == repo
        and str(run["id"]) != me
    )


def ask(path):
    out = subprocess.run(["gh", "api", path], capture_output=True, text=True, timeout=60)
    if out.returncode != 0:
        raise RuntimeError(out.stderr.strip()[:300])
    return json.loads(out.stdout)


def look(repo, sha, me, waiting):
    """One look at every run of this commit: 'passed', 'running' or 'no'."""
    found = "no"
    for run in ask(f"repos/{repo}/actions/runs?head_sha={sha}&per_page=100")["workflow_runs"]:
        if run["head_sha"] != sha or not ours(run, repo, me):
            continue
        said = verdict(run["status"], ask(f"repos/{repo}/actions/runs/{run['id']}/jobs?per_page=100")["jobs"])
        print(f"  {run['html_url']} ({run['event']} on {run['head_branch']}): {said}", flush=True)
        if said == "passed":
            return "passed"
        if said == "running" and waiting and run["path"] == BUILD_CHECK:
            found = "running"
    return found


def main():
    reuse = os.environ.get("REUSE", "no")
    if reuse not in ("yes", "wait"):
        print("Asked for a fresh test.")
        return False
    repo, sha = os.environ["GITHUB_REPOSITORY"], os.environ["GITHUB_SHA"]
    me = os.environ.get("GITHUB_RUN_ID", "")
    print(f"Looking for a passed screen test of {sha}")
    until = time.time() + WAIT_SECONDS
    while True:
        found = look(repo, sha, me, waiting=reuse == "wait")
        if found != "running":
            return found == "passed"
        if time.time() > until:
            print("Waited long enough.")
            return False
        print("The Build check is testing this commit right now, waiting for it.", flush=True)
        time.sleep(ASK_EVERY)


if __name__ == "__main__":
    try:
        passed = main()
    except Exception as e:  # whatever it was: not a proof
        print(f"Could not find out ({type(e).__name__}: {e}), so the screens are tested.")
        passed = False
    print("Already passed, not testing it again." if passed else "Not passed yet: the screens are tested now.")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            f.write(f"passed={'true' if passed else 'false'}\n")
    sys.exit(0)
