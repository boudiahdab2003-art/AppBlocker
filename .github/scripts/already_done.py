#!/usr/bin/env python3
"""What has this exact commit already been through? Asked by a release, so nothing is done twice.

Until 23 Dec 2026 every release tested the screens a second time, eight to eleven minutes, on a commit the
Build check had already passed: ten of the last ten. And then it built the app, four minutes, while the owner
waited. Both can be done before he says "publish": this finds the results.

    already_done.py screens        have the screens of this commit passed on every simulated phone?
    already_done.py app v1.212     has a rehearsal built and signed exactly this version of this commit?
                                   Then its app is put here, as AppBlocker.apk.

Both need proof, from runs of our own workflows on this very commit. Everything else (no such run, one phone
missing, failed or skipped, GitHub not answering, a mistake in here) is "false", and then the release does the
work itself. So doubt costs minutes, never a release that was not tested.

For the screens, REUSE says how far to go:
    no      do not look, always test
    yes     take over a finished result
    wait    the same, and if the Build check is testing this commit right now, wait for it
Only the Build check is ever waited for, and it never waits itself: two runs cannot wait for each other.
"""
import json
import os
import re
import subprocess
import sys
import time

BUILD_CHECK = ".github/workflows/build.yml"
PUBLISH = ".github/workflows/publish.yml"
PHONE = re.compile(r"^rendering / phone (\d+) of (\d+)$")
WAIT_SECONDS = 25 * 60
ASK_EVERY = 15


def ours(run, repo, sha, me):
    """A run of this repository's own code on this commit. A pull request tests a merge, not the commit."""
    return (
        run["head_sha"] == sha
        and run["path"] in (BUILD_CHECK, PUBLISH)
        and run["event"] in ("push", "workflow_dispatch")
        and (run.get("head_repository") or {}).get("full_name") == repo
        and str(run["id"]) != me
    )


def screens(run_status, jobs):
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


def app(run, jobs, kept, tag):
    """True if this run built, tested and signed [tag] and still has it. Its job "app" ends with keeping the
    app, so that job's success is the proof; what became of the phones is the other question."""
    built = any(j["name"] == "app" and j["status"] == "completed" and j["conclusion"] == "success" for j in jobs)
    return run["path"] == PUBLISH and built and any(k["name"] == name_of(tag) and not k["expired"] for k in kept)


def name_of(tag):
    return f"AppBlocker-{tag}"


def gh(*args):
    """GitHub's answer. A hiccup gets two more tries: giving up would cost six minutes of testing again."""
    for pause in (3, 6, 0):
        out = subprocess.run(["gh", *args], capture_output=True, text=True, timeout=120)
        if out.returncode == 0:
            return out.stdout
        time.sleep(pause)
    raise RuntimeError(out.stderr.strip()[:300])


def ask(repo, path, what):
    return json.loads(gh("api", f"repos/{repo}/actions/{path}per_page=100"))[what]


def runs_of(repo, sha, me):
    return [r for r in ask(repo, f"runs?head_sha={sha}&", "workflow_runs") if ours(r, repo, sha, me)]


def say(run, what):
    print(f"  {run['html_url']} ({run['event']} on {run['head_branch']}): {what}", flush=True)


def find_screens(repo, sha, me, reuse):
    if reuse not in ("yes", "wait"):
        print("Asked for a fresh test.")
        return False
    until = time.time() + WAIT_SECONDS
    while True:
        busy = False
        for run in runs_of(repo, sha, me):
            said = screens(run["status"], ask(repo, f"runs/{run['id']}/jobs?", "jobs"))
            say(run, said)
            if said == "passed":
                return True
            busy = busy or (said == "running" and run["path"] == BUILD_CHECK)
        if not busy or reuse != "wait" or time.time() > until:
            return False
        print("The Build check is testing this commit right now, waiting for it.", flush=True)
        time.sleep(ASK_EVERY)


def find_app(repo, sha, me, tag):
    for run in runs_of(repo, sha, me):
        files = [ask(repo, f"runs/{run['id']}/{what}?", what) for what in ("jobs", "artifacts")]
        found = app(run, *files, tag)
        say(run, f"has {tag}" if found else "no")
        if found:
            gh("run", "download", str(run["id"]), "--repo", repo, "-n", name_of(tag))
            return True
    return False


def main(what, *rest):
    repo, sha, me = (os.environ.get(k, "") for k in ("GITHUB_REPOSITORY", "GITHUB_SHA", "GITHUB_RUN_ID"))
    print(f"Looking for {' '.join((what, *rest))} of {sha}")
    if what == "screens":
        return find_screens(repo, sha, me, os.environ.get("REUSE", "no"))
    return find_app(repo, sha, me, *rest)


def answer(*asked):
    try:
        return main(*asked)
    except Exception as e:  # whatever it was: not a proof
        print(f"Could not find out ({type(e).__name__}: {e}).")
        return False


if __name__ == "__main__":
    asked, done = sys.argv[1], answer(*sys.argv[1:])
    print(f"{asked}: " + ("already done, taking it over." if done else "not done yet, doing it now."))
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            f.write(f"{asked}={'true' if done else 'false'}\n")
