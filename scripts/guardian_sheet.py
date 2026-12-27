"""Build review strips from motion journals. Requires Pillow."""
import argparse
import hashlib
import json
from pathlib import Path
from PIL import Image, ImageDraw


def render(folder, pattern, target):
    files = sorted(folder.glob(pattern + ".json"))
    if not files:
        raise ValueError("no trials")
    rows = [json.loads(file.read_text()) for file in files]
    w, h = 152, 104
    sheet = Image.new("RGB", (w * max(len(row["hashes"]) for row in rows), h * len(files)))
    for y, (file, row) in enumerate(zip(files, rows)):
        for x, digest in enumerate(row["hashes"]):
            frame = folder / f"{file.stem}-{x}.png"
            if hashlib.sha256(frame.read_bytes()).hexdigest() != digest:
                raise ValueError("frame mismatch " + str(frame))
            with Image.open(frame) as image:
                tile = image.resize((254, 114)).crop((45, 10, 197, 114))
            if not x:
                ImageDraw.Draw(tile).text((1, 0), file.stem, fill="yellow", stroke_width=1, stroke_fill="black")
            sheet.paste(tile, (w*x, h*y))
    sheet.save(target, quality=95)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("pattern")
    parser.add_argument("target", type=Path)
    args = parser.parse_args()
    render(args.folder, args.pattern, args.target)
