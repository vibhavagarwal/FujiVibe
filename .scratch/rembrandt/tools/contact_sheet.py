"""Build one comparison strip per photo: original | oval | subject mask | face light | face pool.
Usage: contact_sheet.py <originals_dir> <rendered_dir> <out_dir>."""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

originals, rendered, out_dir = (Path(a) for a in sys.argv[1:4])
out_dir.mkdir(parents=True, exist_ok=True)

COLUMNS = [
    ("Original", lambda n: originals / f"{n}.jpg"),
    ("1. Oval (first version)", lambda n: rendered / f"{n}-rembrandt.jpg"),
    ("2. Subject mask", lambda n: rendered / "with-subject-mask" / f"{n}-rembrandt.jpg"),
    ("3. Mask + face light", lambda n: rendered / "face-light" / f"{n}-rembrandt.jpg"),
    ("4. Face pool only", lambda n: rendered / "face-pool" / f"{n}-rembrandt.jpg"),
    ("5. Face pool v2 (glow, forehead, eyes)", lambda n: rendered / "face-pool-v2" / f"{n}-rembrandt.jpg"),
    ("6. v3: cap starts outside the face", lambda n: rendered / "face-pool-v3" / f"{n}-rembrandt.jpg"),
]
# Optional 4th argument: which columns to include, e.g. "0,4,5".
if len(sys.argv) > 4:
    COLUMNS = [COLUMNS[int(i)] for i in sys.argv[4].split(",")]
HEIGHT, LABEL = 1100, 56
try:
    font = ImageFont.load_default(size=30)
except TypeError:
    font = ImageFont.load_default()

for photo in sorted(originals.glob("*.jpg")):
    name = photo.stem
    tiles = []
    for label, path_for in COLUMNS:
        path = path_for(name)
        if not path.exists():
            continue
        image = Image.open(path).convert("RGB")
        image = image.resize((round(image.width * HEIGHT / image.height), HEIGHT), Image.LANCZOS)
        tile = Image.new("RGB", (image.width, HEIGHT + LABEL), (20, 20, 20))
        tile.paste(image, (0, LABEL))
        ImageDraw.Draw(tile).text((12, 10), label, fill=(235, 235, 235), font=font)
        tiles.append(tile)
    sheet = Image.new("RGB", (sum(t.width for t in tiles) + 8 * (len(tiles) - 1), HEIGHT + LABEL), (20, 20, 20))
    x = 0
    for tile in tiles:
        sheet.paste(tile, (x, 0))
        x += tile.width + 8
    sheet.save(out_dir / f"{name}.jpg", quality=88)
    print(name, sheet.size)
