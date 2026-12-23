"""Compare the automated playtests' screenshots with the approved ones (SPEC decision 99).

    python scripts/compare_screenshots.py                # compare, write the review pictures, exit 1 on any difference
    python scripts/compare_screenshots.py --accept       # make this run's screenshots the approved ones

Approved pictures live in fabric/src/gametest/expected. They come from GitHub Actions' software graphics; a real graphics
card draws slightly differently, so don't accept pictures from your own PC. On a pull request, the
"screenshots-approved" label accepts them (see .github/workflows/screenshots.yml). Needs Pillow.
"""
import argparse
import os
import re
import shutil
import sys

from PIL import Image, ImageChops, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# A pixel counts as different when a colour channel is off by more than this: invisible, but real rendering noise.
TOLERANCE = 8
# Software rendering now and then gets a pixel or two on an edge differently; anything you could see is far more.
STRAY_PIXELS = 10


def screenshots(folder):
    """Name to path, without the run's counter (0003_chest_items_tab.png); the last one of a name wins."""
    found = {}
    if os.path.isdir(folder):
        for file in sorted(os.listdir(folder)):
            if file.endswith(".png") and "FAILED_" not in file:
                found[re.sub(r"^\d{4}_", "", file)[:-4]] = os.path.join(folder, file)
    return found


def difference(expected, actual):
    """A mask of the pixels that differ (white), or None when the pictures match."""
    if expected.size != actual.size:
        return Image.new("L", actual.size, 255)
    channels = ImageChops.difference(expected, actual).split()
    worst = ImageChops.lighter(ImageChops.lighter(channels[0], channels[1]), channels[2])
    mask = worst.point(lambda value: 255 if value > TOLERANCE else 0)
    return mask if mask.histogram()[255] > STRAY_PIXELS else None


def review_picture(expected, actual, mask):
    """Expected, actual and the difference (red on a faded copy) side by side."""
    faded = Image.blend(actual.convert("L").convert("RGB"), Image.new("RGB", actual.size, "white"), 0.6)
    faded.paste((255, 0, 0), mask=mask)
    panels = [("Expected", expected), ("Actual", actual), ("Difference", faded)]
    width, height = actual.size
    sheet = Image.new("RGB", (width * 3 + 20, height + 24), "white")
    draw = ImageDraw.Draw(sheet)
    for i, (title, picture) in enumerate(panels):
        draw.text((i * (width + 10) + 4, 6), title, fill="black")
        sheet.paste(picture, (i * (width + 10), 24))
    return sheet


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--expected", default=os.path.join(ROOT, "fabric/src/gametest/expected"))
    parser.add_argument("--actual", default=os.path.join(ROOT, "fabric/build/run/clientGameTest/screenshots"))
    parser.add_argument("--review", default=os.path.join(ROOT, "fabric/build/screenshot-review"))
    parser.add_argument("--accept", action="store_true", help="replace the approved pictures that differ")
    parser.add_argument('--hashes', action='store_true')
    args = parser.parse_args()

    expected, actual = screenshots(args.expected), screenshots(args.actual)
    if args.hashes:
        import hashlib
        for n in actual:
            print(n, hashlib.md5(Image.open(actual[n]).convert('RGB').tobytes()).hexdigest())
        return
    if not actual:
        sys.exit("No screenshots in " + args.actual)
    shutil.rmtree(args.review, ignore_errors=True)
    os.makedirs(args.review)

    lines = []
    for name in sorted(expected.keys() | actual.keys()):
        if name not in actual:
            lines.append(f"- `{name}`: no longer taken")
            if args.accept:
                os.remove(expected[name])
            continue
        after = Image.open(actual[name]).convert("RGB")
        if name in expected:
            before = Image.open(expected[name]).convert("RGB")
            mask = difference(before, after)
            if mask is None:
                continue
            pixels = mask.histogram()[255]
            lines.append(f"- `{name}`: {pixels} pixels changed, inside {mask.getbbox()}")
            review_picture(before, after, mask).save(os.path.join(args.review, name + ".png"))
        else:
            lines.append(f"- `{name}`: new")
            after.save(os.path.join(args.review, name + ".png"))
        if args.accept:
            os.makedirs(args.expected, exist_ok=True)
            after.save(os.path.join(args.expected, name + ".png"), optimize=True)

    with open(os.path.join(args.review, "changes.md"), "w", encoding="utf-8") as file:
        file.write("\n".join(lines) + ("\n" if lines else ""))
    print("\n".join(lines) if lines else f"All {len(actual)} screenshots match the approved ones.")
    if lines and not args.accept:
        sys.exit(1)


if __name__ == "__main__":
    main()
