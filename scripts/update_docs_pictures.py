"""Put the pictures taken by DocsPictures in the wiki (SPEC decision 101).

    ./gradlew :fabric:runClientGameTest -PdocsPictures      # take them (add =terminal,recipes for some scenes)
    python scripts/update_docs_pictures.py                  # copy the ones that look different to docs/wiki/images

Prints what changed, as a Markdown list. Pictures that only differ by rendering noise are left alone, so a run without
visible changes changes no files. Fails when a page shows a picture that doesn't exist. Needs Pillow.

The "Docs pictures" workflow does this on GitHub. Prefer that: a real graphics card draws slightly differently from its
software graphics, so pictures from your own PC would all count as changed.
"""
import argparse
import os
import re
import sys

from PIL import Image

from compare_screenshots import ROOT, difference

WIKI = os.path.join(ROOT, "docs", "wiki")
IMAGES = os.path.join(WIKI, "images")


def pictures(folder):
    """Every picture under a folder, as names like recipes/lazy-chest."""
    return {os.path.relpath(os.path.join(path, file), folder).replace(os.sep, "/")[:-4]
            for path, _, files in os.walk(folder) for file in files if file.endswith(".png")}


def pages_by_picture():
    """Picture name to the pages showing it."""
    pages = {}
    for page in sorted(os.listdir(WIKI)):
        if page.endswith(".md"):
            with open(os.path.join(WIKI, page), encoding="utf-8") as file:
                for name in re.findall(r"images/([\w/-]+)\.png", file.read()):
                    pages.setdefault(name, [])
                    if page not in pages[name]:
                        pages[name].append(page)
    return pages


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--actual", default=os.path.join(ROOT, "fabric/build/run/clientGameTest/docs-pictures"))
    args = parser.parse_args()

    taken = pictures(args.actual)
    if not taken:
        sys.exit("No pictures in " + args.actual)
    pages = pages_by_picture()
    for name in sorted(taken):
        after = Image.open(os.path.join(args.actual, name + ".png")).convert("RGB")
        target = os.path.join(IMAGES, name + ".png")
        new = not os.path.exists(target)
        if not new and difference(Image.open(target).convert("RGB"), after) is None:
            continue
        os.makedirs(os.path.dirname(target), exist_ok=True)
        after.save(target, optimize=True)
        shown = ", ".join(pages.get(name, [])) or "**not on any page**"
        print(f"- `{name}`{' (new)' if new else ''}: {shown}")

    missing = sorted(set(pages) - pictures(IMAGES))
    if missing:
        sys.exit("Shown on a page, but there's no such picture: " + ", ".join(f"{name} ({', '.join(pages[name])})" for name in missing))


if __name__ == "__main__":
    main()
