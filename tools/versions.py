#!/usr/bin/env python3
"""Reads VERSIONI.md, the only place where version numbers are written.

    python3 tools/versions.py check   numbers well formed, never reused or lowered
    python3 tools/versions.py tags    create and push the missing vX.Y.Z tags

Needs only git. Nothing here is specific to this app.
"""
import pathlib
import re
import subprocess
import sys
from collections import namedtuple

FILE = "VERSIONI.md"
Version = namedtuple("Version", "name code date notes commit")
ROW = re.compile(r"\|\s*(\d+\.\d+\.\d+)\s*\|\s*(\d+)\s*\|\s*(\d{4}-\d\d-\d\d)\s*\|([^|]+)\|\s*([0-9a-f]*)\s*\|")


def parse(text):
    """All versions, newest first. Exits when something is wrong."""
    found = []
    for line in text.splitlines():
        if not re.match(r"\|\s*\d", line):
            continue
        m = ROW.fullmatch(line.strip())
        if not m:
            sys.exit(f"{FILE}: cannot read this row: {line}")
        notes = [n.strip() for n in m[4].split(";") if n.strip()]
        found.append(Version(m[1], int(m[2]), m[3], notes, m[5]))
    if not found:
        sys.exit(f"{FILE}: no version")
    for new, old in zip(found, found[1:]):
        if new.code <= old.code:
            sys.exit(f"{FILE}: {new.name} must have a higher versionCode than {old.name}")
        if [int(n) for n in new.name.split(".")] <= [int(n) for n in old.name.split(".")]:
            sys.exit(f"{FILE}: {new.name} must be a higher version than {old.name}")
    return found


def load():
    return parse(pathlib.Path(FILE).read_text(encoding="utf-8"))


def git(*args):
    return subprocess.run(("git",) + args, check=True, stdout=subprocess.PIPE, text=True).stdout.strip()


def commit_of(version):
    """The commit named in the row, or the one of this branch that added the row."""
    if version.commit:
        return git("rev-parse", version.commit + "^{commit}")
    log = git("log", "--first-parent", "--format=%H", "-S", f"| {version.name} | {version.code} |", "--", FILE)
    if not log:
        sys.exit(f"{version.name}: no commit adds its row")
    return log.splitlines()[-1]


def tags():
    there = set(git("ls-remote", "--tags", "origin").split())
    failed = []
    for v in reversed(load()):
        tag = "v" + v.name
        if "refs/tags/" + tag in there:
            continue
        commit = commit_of(v)
        # one by one: a refused tag must not hold up the others
        if subprocess.run(["git", "push", "origin", f"{commit}:refs/tags/{tag}"]).returncode == 0:
            print(f"{tag} -> {commit}")
        elif v.commit:
            # GitHub refuses the workflow's token some old commits (v1.1.0),
            # because of the workflow files in them: no reason to fail forever
            print(f"{tag} refused, to be added by hand")
        else:
            failed.append(tag)
    if failed:
        sys.exit("refused: " + " ".join(failed))


if __name__ == "__main__":
    if sys.argv[1:] == ["check"]:
        newest = load()[0]
        print(f"{newest.name} ({newest.code})")
    elif sys.argv[1:] == ["tags"]:
        tags()
    else:
        sys.exit(__doc__)
