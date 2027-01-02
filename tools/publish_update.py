#!/usr/bin/env python3
"""Publish a signed release APK as the update that the installed app offers.

    python3 tools/publish_update.py needed
        prints "true" when the newest version of VERSIONI.md is not published yet
    GH_TOKEN=... python3 tools/publish_update.py publish name dir-with-the-apk

Commits apk/<name>.apk and apk/versione.json (version, size, SHA-256, notes)
to the branch "aggiornamenti", where the app looks: the APK first, then the
versione.json, which names the commit of the APK. Never forces a push and
refuses a versionCode that is not higher than the published one.

Nothing here is specific to this app: another app needs this script,
versions.py, publish.yml, tags.yml and the classes Update*.java and Updater.kt.
"""
import hashlib
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

import versions

BRANCH = "aggiornamenti"
INFO = "versione.json"
# Versions up to 2.6.1 look for their update on this release instead.
OLD_RELEASE = "app-latest"


def run(*cmd, cwd=None):
    return subprocess.run(cmd, check=True, stdout=subprocess.PIPE, text=True, cwd=cwd).stdout.strip()


def fetch():
    """Fetches the branch; False when it does not exist yet."""
    if not run("git", "ls-remote", "--heads", "origin", "refs/heads/" + BRANCH):
        return False
    run("git", "fetch", "--depth=1", "origin", f"+refs/heads/{BRANCH}:refs/remotes/origin/{BRANCH}")
    return True


def published():
    """versionCode on the branch, 0 when there is none."""
    if not fetch():
        return 0
    return json.loads(run("git", "show", f"origin/{BRANCH}:apk/{INFO}"))["versionCode"]


def publish(name, folder):
    version = versions.load()[0]
    meta_file = next(pathlib.Path(folder).rglob("output-metadata.json"))
    element = json.loads(meta_file.read_text())["elements"][0]
    if (element["versionName"], element["versionCode"]) != (version.name, version.code):
        sys.exit(f"the APK is {element['versionName']} ({element['versionCode']}), not {version.name} ({version.code})")
    before = published()
    if before >= version.code:
        sys.exit(f"{version.code} is not higher than the published {before}")

    tree = pathlib.Path(tempfile.mkdtemp()) / "tree"
    if before:
        run("git", "worktree", "add", "--detach", str(tree), "origin/" + BRANCH)
    else:
        run("git", "worktree", "add", "--detach", "--no-checkout", str(tree), "HEAD")
        run("git", "checkout", "--orphan", "first-update", cwd=tree)
        run("git", "rm", "-rfq", "--cached", ".", cwd=tree)
    target = tree / "apk"
    target.mkdir(exist_ok=True)
    apk = target / f"{name}.apk"
    shutil.copy(meta_file.parent / element["outputFile"], apk)
    run("git", "add", "-f", "apk", cwd=tree)
    run("git", "commit", "-qm", f"{version.name} ({version.code}), APK", cwd=tree)
    info = {
        "versionCode": version.code,
        "versionName": version.name,
        "file": apk.name,
        # the app takes the APK from this commit: files of a branch may be
        # served up to five minutes old, the new INFO with the old APK
        "commit": run("git", "rev-parse", "HEAD", cwd=tree),
        "size": apk.stat().st_size,
        "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "notes": version.notes,
    }
    (target / INFO).write_text(json.dumps(info, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    run("git", "add", "-f", "apk", cwd=tree)
    run("git", "commit", "-qm", f"{version.name} ({version.code})", cwd=tree)
    run("git", "push", "origin", "HEAD:refs/heads/" + BRANCH, cwd=tree)
    print(f"{version.name} ({version.code}) published")


def old_release(name):
    """Copies what is on the branch to the release, for the versions up to 2.6.1."""
    if not published():
        sys.exit("nothing published yet")
    tmp = pathlib.Path(tempfile.mkdtemp())
    # APK first: versione.json must never name a file that is not there yet
    for file in (f"{name}.apk", INFO):
        with open(tmp / file, "wb") as out:
            subprocess.run(["git", "show", f"origin/{BRANCH}:apk/{file}"], check=True, stdout=out)
        run("gh", "release", "upload", OLD_RELEASE, str(tmp / file), "--clobber", "-R", os.environ["GITHUB_REPOSITORY"])
    print("copied to " + OLD_RELEASE)


def gh(*args):
    return run("gh", "api", *args)


def releases(name):
    """A GitHub release for every version that has a tag but no release yet.

    With the APK, for those that were published on the branch."""
    repo = "repos/" + os.environ["GITHUB_REPOSITORY"]
    done = set(gh(repo + "/releases?per_page=100", "--jq", ".[].tag_name").split())
    tags = set(gh(repo + "/git/matching-refs/tags/v", "--jq", ".[].ref").split())
    run("git", "fetch", "origin", f"+refs/heads/{BRANCH}:refs/remotes/origin/{BRANCH}",
        *(["--unshallow"] if run("git", "rev-parse", "--is-shallow-repository") == "true" else []))
    apks = {}  # versionCode -> path of the APK in git
    for commit in run("git", "log", "--format=%H", "origin/" + BRANCH, "--", "apk/" + INFO).split():
        info = json.loads(run("git", "show", f"{commit}:apk/{INFO}"))
        apks[info["versionCode"]] = f"{commit}:apk/{info['file']}"
    listed = versions.load()
    for v in reversed(listed):
        tag = "v" + v.name
        # without its tag GitHub would make one, on the wrong commit
        if tag in done or "refs/tags/" + tag not in tags:
            continue
        body = "\n".join("- " + n for n in v.notes) + f"\n\nversionCode {v.code}, {v.date}"
        gh(repo + "/releases", "-f", "tag_name=" + tag, "-f", "name=" + v.name, "-f", "body=" + body,
           "-f", "make_latest=" + str(v is listed[0]).lower())
        if v.code in apks:
            apk = pathlib.Path(tempfile.mkdtemp()) / f"{name}-{v.name}.apk"
            with open(apk, "wb") as out:
                subprocess.run(["git", "show", apks[v.code]], check=True, stdout=out)
            run("gh", "release", "upload", tag, str(apk), "-R", os.environ["GITHUB_REPOSITORY"])
        print(tag + " released")


if __name__ == "__main__":
    if sys.argv[1:] == ["needed"]:
        print(str(versions.load()[0].code > published()).lower())
    elif len(sys.argv) == 4 and sys.argv[1] == "publish":
        publish(*sys.argv[2:])
    elif len(sys.argv) == 3 and sys.argv[1] == "old-release":
        old_release(sys.argv[2])
    elif len(sys.argv) == 3 and sys.argv[1] == "releases":
        releases(sys.argv[2])
    else:
        sys.exit(__doc__)
