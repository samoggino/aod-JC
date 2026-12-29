#!/usr/bin/env bash
#
# Prints "true" when this very commit does not need another "Android Test"
# run, "false" when it does. Used by the "scope" job of info_test.yml.
#
#   push:          true if a push run of the SAME commit already passed
#                  (a work branch that was then fast-forwarded into a PR).
#   pull_request:  true if merging into the base changes no file compared with
#                  the PR's own commit, and a push run of that commit exists:
#                  its result shows on the PR anyway, red or green.
#
# Same commit id = same sources, same tests, same workflow file. Whatever is
# unclear (API error, no such run, fork, master) answers "false": test it.

set -u

no()  { echo "run the tests: $*" >&2; echo false; exit 0; }
yes() { echo "already covered: $*" >&2; echo true; exit 0; }

# Successful, or any, push runs of a commit: prints how many.
runs() {
    gh api "repos/$GITHUB_REPOSITORY/actions/workflows/info_test.yml/runs?event=push&head_sha=$1&per_page=50" \
        --jq "[.workflow_runs[] | select(.id != $GITHUB_RUN_ID) | select($2)] | length"
}

case "$GITHUB_EVENT_NAME" in
push)
    [ "$GITHUB_REF" = refs/heads/master ] && no "master"
    n="$(runs "$GITHUB_SHA" '.conclusion == "success"')" || no "API error"
    [ "$n" -gt 0 ] 2>/dev/null && yes "$GITHUB_SHA passed in another run"
    no "no passed run of $GITHUB_SHA"
    ;;
pull_request)
    [ "${HEAD_REPO:-}" = "$GITHUB_REPOSITORY" ] || no "PR from a fork"
    # HEAD is GitHub's trial merge of the PR into its base.
    merged="$(git rev-parse 'HEAD^{tree}')" || no "no merge tree"
    head="$(git rev-parse "$HEAD_SHA^{tree}")" || no "no head tree"
    [ "$merged" = "$head" ] || no "the base branch has other changes"
    # The push run of the same commit starts at the same moment: look twice.
    for wait in 0 10
    do
        sleep "$wait"
        n="$(runs "$HEAD_SHA" '.conclusion == null or .conclusion == "success" or .conclusion == "failure"')" || no "API error"
        [ "$n" -gt 0 ] 2>/dev/null && yes "push run of $HEAD_SHA"
    done
    no "no push run of $HEAD_SHA"
    ;;
*)
    no "$GITHUB_EVENT_NAME"
    ;;
esac
