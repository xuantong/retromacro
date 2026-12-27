"""Observe the grdians P1 HUD on 2400x1080 KB2000 captures. No input report required."""
from pathlib import Path
import argparse


def power(image):
    from PIL import Image
    if image.size == (800, 360):
        image = image.resize((2400, 1080), getattr(Image, "Resampling", Image).NEAREST)
    if image.size != (2400, 1080):
        raise ValueError("uncalibrated viewport")
    r, g, b = image.convert("RGB").getpixel((815, 131))
    if b < 160 or r > 80:
        raise ValueError("P1 HUD not detected")
    # Sample the exposed 10 cells only, avoiding the translucent overlay.
    rgb = image.crop((600, 120, 805, 145)).convert("RGB")
    cells = []
    for x in range(625, 805, 19):
        samples = [rgb.getpixel((x - 600, y - 120)) for y in range(121, 145)]
        cells.append(sum(r > 205 and g > 85 and b < 85 for r, g, b in samples) / len(samples))
    return round(sum(cells), 1)


def read_power(file):
    from PIL import Image
    with Image.open(file) as image:
        return power(image)


def spending(values):
    # Ignore flashing partial cells. A drop is supporting evidence only.
    return [i for i, (a, b) in enumerate(zip([10] + values, values)) if a - b >= 1.5]


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("folder", type=Path)
    p.add_argument("prefix", nargs="?", default="")
    args = p.parse_args()
    for journal in sorted(args.folder.glob(args.prefix + "*.json")):
        values = [read_power(f) for f in sorted(args.folder.glob(journal.stem + "-*.png"), key=lambda p: int(p.stem.rsplit("-", 1)[1]))]
        print(journal.stem, values, spending(values))
