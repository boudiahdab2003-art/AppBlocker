#!/usr/bin/env python3
"""May this release go out without the simulated phones? Only asked when the owner wants it fast ("fast" ticked).

The phones are the longest part of a release, and what they do is measure screens. When nothing they measure has
changed since they last passed, they have nothing new to say. So this looks for the last commit they passed on and
reads every file that has changed since. One file it cannot vouch for, and the phones run as always.

It answers "no" to whatever it does not know. The unit tests, the release key and the version are not its business:
they are checked on every release, fast or not. A fast release is never proof for a later one (already_done.py
wants phones that passed), so the next look goes back to the last commit that really was on the phones.
"""
import os
import re
import subprocess
import sys

from already_done import PHONE, ask, runs_of, screens

# How far back to look for a commit the phones have passed. Every push to master is put on them.
COMMITS = 30

APP = "app/src/main/java/com/appblocker/"
PHONE_TESTS = "app/src/androidTest"

# Nothing in these is part of the app, or of what the phones do.
APART = re.compile(r"^(docs/.*|store/.*|[^/]+\.md|app/src/test/.*)$")

# A file of ours that puts something on the screen, or into the database (which is tested on a phone too).
# Reading other apps' screens is not drawing: that is android.view.accessibility, and Rect, which is four numbers.
DRAWS = re.compile(
    r"androidx\.compose|androidx\.room|android\.(widget|animation|text|webkit)\b"
    r"|android\.view\.(?!accessibility\b)|android\.graphics\.(?!Rect\b)"
    r"|android\.app\.(Notification|Dialog|Activity|AlertDialog)\b|NotificationCompat|androidx\.activity"
)

# The tests on the phones use these two, but not to test them. SettingsStore sets the scene; the "What's new" list
# is new in every release, and ChangelogTest holds its length.
ONLY_USED = {APP + "data/SettingsStore.kt", APP + "data/Changelog.kt"}


def without_comments(text):
    """[text] without the lines that are nothing but comment. In doubt a line stays."""
    text = text.replace("\r\n", "\n")
    if '"""' in text:
        return text.split("\n")
    kept, inside = [], False
    for line in text.split("\n"):
        bare = line.strip()
        if inside or bare.startswith("/*"):
            inside = "*/" not in bare
            if inside or bare.endswith("*/"):
                continue
        elif not bare or bare.startswith("//"):
            continue
        kept.append(line.rstrip())
    return kept


def declares(text, names):
    """Whether [text] is where one of [names] comes from: declared at the top level of the file."""
    top = "\n".join(line for line in text.split("\n") if line[:1].strip())
    return any(
        re.search(rf"\b(class|object|interface|fun|val|var|typealias)\s+(<[^>]*>\s*)?([\w<>?]+\.)?{re.escape(n)}\b", top)
        for n in names
    )


def harmless(path, old, new, names):
    """Whether the phones have nothing to say about this change. [old] or [new] is None for a file that was not
    there; [names]: what their tests take from the app's data and service parts."""
    if APART.match(path):
        return True
    if path == "app/build.gradle.kts" and old and new:
        def rest(text):
            return re.sub(r'(?m)^(\s*version(Code|Name) = )("[\d.]+"|\d+)\r?$', r"\1", text).replace("\r\n", "\n")
        return rest(old) == rest(new)
    if not (path.startswith(APP) and path.endswith(".kt")):
        return False
    if old and new and without_comments(old) == without_comments(new):
        return True
    if not path.startswith((APP + "data/", APP + "service/")):
        return False
    both = [t for t in (old, new) if t is not None]
    if not both or any(DRAWS.search(t) for t in both):
        return False
    return path in ONLY_USED or not any(declares(t, names) for t in both)


def names_in(tests):
    """What the phones' tests take from the app's data and service parts, or None if that cannot be told."""
    if re.search(r"com\.appblocker\.(data|service)\.\*", tests):
        return None
    return set(re.findall(r"com\.appblocker\.(?:data|service)\.(\w+)", tests))


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, check=True, timeout=60).stdout.decode("utf-8", "replace")


def at(commit, path):
    try:
        return git("show", f"{commit}:{path}")
    except subprocess.CalledProcessError:
        return None


def last_on_the_phones(repo, me, commits):
    """The newest of [commits] all the phones have passed. None if there is none, or if a phone has said no to a
    newer one: that is a fault nobody has shown to be gone."""
    for sha in commits:
        looks = [(run, ask(repo, f"runs/{run['id']}/jobs?", "jobs")) for run in runs_of(repo, sha, me)]
        if any(screens(run["status"], jobs) == "passed" for run, jobs in looks):
            return sha
        if any(PHONE.match(j["name"]) and j["conclusion"] in ("failure", "timed_out") for _, jobs in looks for j in jobs):
            print(f"A phone said no to {sha[:7]}.")
            return None
    print("The phones have not passed any recent commit.")
    return None


def main():
    if os.environ.get("FAST") != "true":
        print("Not asked for.")
        return False
    repo, me = os.environ["GITHUB_REPOSITORY"], os.environ["GITHUB_RUN_ID"]
    since = last_on_the_phones(repo, me, git("log", "--format=%H", f"-{COMMITS}", "HEAD").split())
    if not since:
        return False
    names = names_in(git("grep", "-h", "com.appblocker", "HEAD", "--", PHONE_TESTS))
    if names is None:
        print("Their tests take everything at once, so there is no telling what they need.")
        return False
    print(f"The phones passed {since[:7]}. Changed since:")
    changed = [p for p in git("diff", "--name-only", "--no-renames", "-z", since, "HEAD").split("\0") if p]
    answers = {p: harmless(p, at(since, p), at("HEAD", p), names) for p in changed}
    for path, fine in answers.items():
        print(f"  {'nothing for them' if fine else 'NEEDS THE PHONES'}: {path}")
    return all(answers.values())


def answer():
    try:
        return main()
    except Exception as e:  # whatever it was: then the phones run
        print(f"Could not find out ({type(e).__name__}: {e}).")
        return False


if __name__ == "__main__":
    fast = answer()
    print("Fast lane: " + ("yes, without the phones." if fast else "no."))
    if fast:
        print("::notice::No screen has changed since the phones last passed, so this goes without them.")
    elif os.environ.get("FAST") == "true":
        print("::notice::The fast lane was asked for, but this change needs the phones.")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as f:
            f.write(f"fast={'true' if fast else 'false'}\n")
    sys.exit(0)
