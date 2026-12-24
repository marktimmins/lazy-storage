#!/usr/bin/env bash
# Run by the "Docs pictures" workflow after update_docs_pictures.py: commits the changed pictures to the branch it runs
# on, or, on main, puts them in a pull request. $1 is the list of changes. Needs GH_TOKEN, BRANCH and GITHUB_REPOSITORY.
set -euo pipefail

changes=$1
pictures=docs-pictures # the pull request's branch: always main plus one commit
title="Retake the wiki's pictures"
open_pr() { gh pr list --head "$pictures" --base main --state open --json number --jq '.[0].number // empty'; }

git add --all docs/wiki/images
if git diff --cached --quiet; then
  echo "Every picture still looks the same." | tee -a "$GITHUB_STEP_SUMMARY"
  if [ "$BRANCH" = main ] && [ -n "$(open_pr)" ]; then
    gh pr close "$pictures" --comment "The pictures on main are right again."
  fi
  exit 0
fi
cat "$changes" >> "$GITHUB_STEP_SUMMARY"
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git commit -qm "$title"

if [ "$BRANCH" != main ]; then
  git push origin "HEAD:refs/heads/$BRANCH" # refused if the branch has moved on: run it again
  exit 0
fi

git push --force origin "HEAD:refs/heads/$pictures"
body=$(mktemp)
{
  echo "The mod changed on \`main\` (${GITHUB_SHA}), and these pictures no longer match it:"
  echo
  cat "$changes"
  echo
  echo "Look them over under **Files changed**. Merging puts them on the wiki."
  echo "If GitHub holds back the checks, click **Approve workflows to run**: a workflow opened this pull request."
} > "$body"
number=$(open_pr)
if [ -n "$number" ]; then
  gh pr edit "$number" --body-file "$body"
elif ! gh pr create --base main --head "$pictures" --title "$title" --body-file "$body"; then
  link="https://github.com/$GITHUB_REPOSITORY/compare/main...$pictures?expand=1"
  echo "::warning::GitHub Actions may not open pull requests here (Settings > Actions > General > Workflow permissions). Open it yourself: $link"
  echo "[Open the pull request]($link)" >> "$GITHUB_STEP_SUMMARY"
fi
