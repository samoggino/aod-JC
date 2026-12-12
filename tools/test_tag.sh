#!/bin/sh
# Pre-release tag of a work branch's test APK:
#   claude/project-thread-abc123 -> test-abc123
#   claude/other/name            -> test-name
# Used by release_apk.yml (publish) and cleanup_test_apk.yml (delete).
b="${1##*/}"
b="${b#project-thread-}"
t="test-$(printf '%s' "$b" | tr -c 'A-Za-z0-9._-' '-')"
# Never collide with the shared tags.
case "$t" in test-|test-latest|test-screens) t="test-branch-${t#test-}";; esac
printf '%s\n' "$t"
