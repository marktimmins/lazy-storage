#!/usr/bin/env bash
# Run by the Build workflow's `screenshots` job: puts the review pictures from compare_screenshots.py in one comment on
# the pull request. A comment can only show pictures that have an address, so they go on a separate branch,
# `screenshot-reviews`, which only ever has one commit. Needs GH_TOKEN, PR, SHA and GITHUB_REPOSITORY.
set -euo pipefail

review="$PWD/fabric/build/screenshot-review"
branch=screenshot-reviews
marker='<!-- screenshot-review -->'
[ -f "$review/changes.md" ] || { echo "Nothing was compared, so there is nothing to show."; exit 0; }

pages=$(mktemp -d)
remote="https://x-access-token:${GH_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"
git clone -q --depth 1 --branch "$branch" "$remote" "$pages" 2>/dev/null || git clone -q --depth 1 "$remote" "$pages"
cd "$pages"
if [ "$(git branch --show-current)" != "$branch" ]; then
  git checkout -q --orphan "$branch"
  git rm -rfq .
fi
rm -rf "pr-$PR"
mkdir -p "pr-$PR/$SHA"
find "$review" -name '*.png' -exec cp {} "pr-$PR/$SHA/" \;
git add --all
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
tree=$(git write-tree)
commit=$(git commit-tree "$tree" -m "Screenshot changes waiting for review")
git push -q --force "$remote" "$commit:refs/heads/$branch"

body=$(mktemp)
{
  echo "$marker"
  echo "### 📸 Some screenshots changed. Is this expected?"
  echo
  echo "- **Yes:** add the \`screenshots-approved\` label. These become the expected pictures, in this pull request."
  echo "- **No:** fix it and push again."
  echo
  cat "$review/changes.md"
  echo
  for picture in "pr-$PR/$SHA"/*.png; do
    [ -f "$picture" ] || continue
    name=$(basename "$picture" .png)
    url="https://raw.githubusercontent.com/${GITHUB_REPOSITORY}/${branch}/${picture}"
    printf '<details><summary>%s</summary>\n\n[![%s](%s)](%s)\n\n</details>\n' "$name" "$name" "$url" "$url"
  done
} > "$body"

gh label create screenshots-approved --repo "$GITHUB_REPOSITORY" --color 0e8a16 \
  --description "The changed playtest screenshots are expected" 2>/dev/null || true
old=$(gh api "repos/$GITHUB_REPOSITORY/issues/$PR/comments?per_page=100" \
  --jq "[.[] | select(.user.login == \"github-actions[bot]\" and (.body | startswith(\"$marker\")))][0].id // empty")
if [ -n "$old" ]; then
  gh api -X PATCH "repos/$GITHUB_REPOSITORY/issues/comments/$old" -F "body=@$body" --silent
else
  gh api "repos/$GITHUB_REPOSITORY/issues/$PR/comments" -F "body=@$body" --silent
fi
