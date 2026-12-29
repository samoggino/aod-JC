#!/usr/bin/env python3
"""Publish an APK as the update that the installed app offers.

    GH_TOKEN=... GITHUB_REPOSITORY=me/repo \\
        python3 tools/publish_update.py name dir-with-the-apk

Reads the version from output-metadata.json, which Gradle writes next to
every APK. On the release "app-latest" it uploads <name>-<versionCode>.apk
first, then versione.json (version, file, size, SHA-256, notes), then removes
the older APKs, so the app never sees a half-published version. Refuses to
replace a version with an older one. The notes are the commit subjects since
the previous publication.

Nothing here is specific to this app: another app needs this script, the job
"latest" of release_apk.yml and the classes Update*.java and Updater.kt.
Needs only the gh command, no other library.
"""
import hashlib
import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile

TAG = "app-latest"
INFO = "versione.json"
REPO = os.environ.get("GITHUB_REPOSITORY", "")


def run(*cmd):
    return subprocess.run(cmd, check=True, stdout=subprocess.PIPE, text=True).stdout


def release_assets():
    """File names on the release, which is created when missing."""
    r = subprocess.run(["gh", "api", f"repos/{REPO}/releases/tags/{TAG}"], capture_output=True, text=True)
    if r.returncode == 0:
        return [a["name"] for a in json.loads(r.stdout)["assets"]]
    if "404" not in r.stderr:
        sys.exit("cannot read the release: " + r.stderr)
    # No --target: a tag on a commit that changes workflow files is refused.
    run("gh", "release", "create", TAG, "-R", REPO, "--prerelease", "--title", "Latest build",
        "--notes", "The newest build, where the installed app finds its updates.")
    return []


def upload(path):
    run("gh", "release", "upload", TAG, str(path), "-R", REPO, "--clobber")


def notes(old_sha):
    """Subjects of the commits since the last publication, newest first."""
    span = ["-5"]
    if old_sha and subprocess.run(["git", "merge-base", "--is-ancestor", old_sha, "HEAD"],
                                  capture_output=True).returncode == 0:
        span = ["-10", old_sha + "..HEAD"]
    return run("git", "log", "--no-merges", "--format=%s", *span).splitlines()


def main(name, folder):
    tmp = pathlib.Path(tempfile.mkdtemp())
    assets = release_assets()
    old = {}
    if INFO in assets:
        run("gh", "release", "download", TAG, "-R", REPO, "-p", INFO, "-D", str(tmp))
        old = json.loads((tmp / INFO).read_text())

    meta_file = next(pathlib.Path(folder).rglob("output-metadata.json"))
    element = json.loads(meta_file.read_text())["elements"][0]
    code = element["versionCode"]
    if old.get("versionCode", 0) >= code:
        print(f"{code} is not newer than {old['versionCode']}: nothing published")
        return
    apk = tmp / f"{name}-{code}.apk"
    shutil.copy(meta_file.parent / element["outputFile"], apk)
    info = {
        "versionCode": code,
        "versionName": element["versionName"],
        "file": apk.name,
        "size": apk.stat().st_size,
        "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
        "commit": run("git", "rev-parse", "HEAD").strip(),
        "notes": notes(old.get("commit")),
    }
    upload(apk)
    (tmp / INFO).write_text(json.dumps(info, indent=1))
    upload(tmp / INFO)
    for asset in assets:
        if re.fullmatch(r".+-\d+\.apk", asset) and asset != apk.name:
            run("gh", "release", "delete-asset", TAG, asset, "-R", REPO, "--yes")
    print(f"{code} published")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
