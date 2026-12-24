"""Make the Modrinth page match the repo (SPEC decision 102): docs/publishing/description.md and gallery.json.

    python scripts/update_modrinth.py            # show what would change, change nothing
    python scripts/update_modrinth.py --apply    # change the page

Needs MODRINTH_TOKEN (scopes: Read projects, Write projects) and MODRINTH_ID. The "Store pages" workflow runs it.

Nothing written on the site by hand gets lost:
- The description is only replaced when the live one is empty or matches a version of description.md from git history.
  Otherwise this stops before changing anything (--overwrite replaces it anyway).
- Gallery pictures belong to us when their title is in gallery.json. Any other picture is left alone.
"""
import argparse
import difflib
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DESCRIPTION = "docs/publishing/description.md"
GALLERY = "docs/publishing/gallery.json"
API = os.environ.get("MODRINTH_API", "https://api.modrinth.com/v2")
USER_AGENT = "store-page-sync/1.0"


def page_text(markdown):
    """description.md without its leading comment, as it goes on the page."""
    return re.sub(r"\A\s*<!--.*?-->", "", markdown.replace("\r\n", "\n"), flags=re.DOTALL).strip()


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True, encoding="utf-8").stdout


def past_texts():
    """Every version of the page text git knows (needs the full history)."""
    commits = git("log", "--format=%H", "--diff-filter=AM", "--", DESCRIPTION).split()
    return {page_text(git("show", f"{commit}:{DESCRIPTION}")) for commit in commits}


def call(method, path, query=None, body=None, content_type="application/json"):
    url = f"{API}/{path}" + ("?" + urllib.parse.urlencode(query) if query else "")
    request = urllib.request.Request(url, data=body, method=method, headers={
        "Authorization": os.environ["MODRINTH_TOKEN"], "User-Agent": USER_AGENT, "Content-Type": content_type})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            data = response.read()
            return json.loads(data) if data else None
    except urllib.error.HTTPError as error:
        reason = error.read().decode("utf-8", "replace")[:500]
        hint = ""
        if error.code in (401, 404):
            hint = "\nCheck that MODRINTH_TOKEN has the 'Read projects' and 'Write projects' scopes."
        sys.exit(f"Modrinth refused to {method} {path.split('/', 2)[-1]}: {error.code} {reason}{hint}")


def live_bytes(image):
    """The picture as uploaded: 'url' can be a smaller copy, 'raw_url' is the original."""
    request = urllib.request.Request(image.get("raw_url") or image["url"], headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def same_picture(image, data):
    return hashlib.sha256(live_bytes(image)).digest() == hashlib.sha256(data).digest()


def update_description(path, live, apply, overwrite):
    with open(os.path.join(ROOT, DESCRIPTION), encoding="utf-8") as file:
        wanted = page_text(file.read())
    current = (live or "").replace("\r\n", "\n").strip()
    if current == wanted:
        print("- Description: up to date.")
        return
    if current and current not in past_texts():
        print("- Description: **the live text was edited on Modrinth**, and that edit isn't in the repo:\n\n```diff")
        closest = max(past_texts() | {wanted}, key=lambda t: difflib.SequenceMatcher(None, t, current).quick_ratio())
        print("\n".join(difflib.unified_diff(closest.split("\n"), current.split("\n"), "repo", "modrinth", lineterm="")))
        print("```\n")
        if not overwrite:
            message = f"Copy what should stay into {DESCRIPTION}, or run this by hand with 'overwrite' ticked."
            if apply:
                sys.exit(message)
            print(message)
            return
    print("- Description: " + ("updated." if apply else "would be updated."))
    if apply:
        call("PATCH", path, body=json.dumps({"body": wanted}).encode())


def update_gallery(path, live, apply):
    with open(os.path.join(ROOT, GALLERY), encoding="utf-8") as file:
        entries = json.load(file)
    titles = {entry["title"] for entry in entries}
    for image in live:
        if image.get("title") not in titles:
            print(f"- Gallery: left alone, not in {GALLERY}: \"{image.get('title') or 'untitled'}\" {image['url']}")
    for order, entry in enumerate(entries):
        with open(os.path.join(ROOT, "docs/wiki/images", entry["picture"] + ".png"), "rb") as file:
            data = file.read()
        # The first picture is the featured one: Modrinth shows it in search results.
        details = {"title": entry["title"], "description": entry["caption"], "ordering": order,
                   "featured": order == 0}
        ours = [image for image in live if image.get("title") == entry["title"]]
        for image in ours:
            if image.get("description") != entry["caption"]:
                print(f"- Gallery: the live caption of \"{entry['title']}\" is \"{image.get('description') or ''}\"")
        kept = next((image for image in ours if same_picture(image, data)), None)
        query = {**details, "featured": str(details["featured"]).lower()}
        if kept is None:
            print(f"- Gallery: {'new picture' if not ours else 'newer picture'} for \"{entry['title']}\"")
            if apply:
                call("POST", f"{path}/gallery", {**query, "ext": "png"}, data, "image/png")
        elif any(kept.get(key) != value for key, value in details.items()):
            print(f"- Gallery: new caption or place for \"{entry['title']}\"")
            if apply:
                call("PATCH", f"{path}/gallery", {**query, "url": kept["url"]})
        # Only once the new one is up, so a failure never leaves a gap.
        for image in ours:
            if image is not kept:
                print(f"- Gallery: old picture of \"{entry['title']}\" removed: {image['url']}")
                if apply:
                    call("DELETE", f"{path}/gallery", {"url": image["url"]})


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--apply", action="store_true", help="change the page (default: only show what would change)")
    parser.add_argument("--overwrite", action="store_true", help="replace a description that was edited on Modrinth")
    args = parser.parse_args()

    path = "project/" + urllib.parse.quote(os.environ["MODRINTH_ID"], safe="")
    project = call("GET", path)
    print(f"Modrinth page \"{project['title']}\" (status: {project['status']}). "
          + ("Changes:" if args.apply else "Nothing was changed, this is what an update would do:") + "\n")
    update_description(path, project.get("body"), args.apply, args.overwrite)
    update_gallery(path, project.get("gallery") or [], args.apply)


if __name__ == "__main__":
    main()
