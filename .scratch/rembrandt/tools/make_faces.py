"""Detect the largest face in each photo with MediaPipe's BlazeFace and write `<name>.face.txt`: one line,
`centerX centerY width height rollRadians`, all normalised to the image (roll from the eye line, positive =
clockwise on screen), plus a `<name>-face.jpg` overlay to check it by eye.
Usage: make_faces.py <model.tflite> <in_dir> <out_dir>."""
import math
import sys
from pathlib import Path

import mediapipe as mp
import numpy as np
from mediapipe.tasks import python as mpt
from mediapipe.tasks.python import vision
from PIL import Image, ImageDraw

model, in_dir, out_dir = (Path(a) for a in sys.argv[1:4])
out_dir.mkdir(parents=True, exist_ok=True)

options = vision.FaceDetectorOptions(
    base_options=mpt.BaseOptions(model_asset_path=str(model)), min_detection_confidence=0.4
)
with vision.FaceDetector.create_from_options(options) as detector:
    for photo in sorted(in_dir.glob("*.jpg")):
        pil = Image.open(photo).convert("RGB")
        width, height = pil.size
        result = detector.detect(mp.Image(image_format=mp.ImageFormat.SRGB, data=np.asarray(pil)))
        if not result.detections:
            print(photo.name, "NO FACE")
            continue
        best = max(result.detections, key=lambda d: d.bounding_box.width * d.bounding_box.height)
        box = best.bounding_box
        keypoints = best.keypoints  # right eye, left eye, nose tip, mouth, right ear, left ear
        eyes = sorted(keypoints[:2], key=lambda k: k.x)
        roll = math.atan2((eyes[1].y - eyes[0].y) * height, (eyes[1].x - eyes[0].x) * width)
        cx = (box.origin_x + box.width / 2) / width
        cy = (box.origin_y + box.height / 2) / height
        (out_dir / f"{photo.stem}.face.txt").write_text(
            f"{cx:.5f} {cy:.5f} {box.width / width:.5f} {box.height / height:.5f} {roll:.5f}\n"
        )
        print(photo.name, f"faces={len(result.detections)} centre=({cx:.2f},{cy:.2f}) "
              f"size=({box.width / width:.2f},{box.height / height:.2f}) roll={math.degrees(roll):.1f}deg "
              f"score={best.categories[0].score:.2f}")
        draw = ImageDraw.Draw(pil)
        draw.rectangle([box.origin_x, box.origin_y, box.origin_x + box.width, box.origin_y + box.height],
                       outline=(255, 0, 0), width=max(3, width // 300))
        for k in keypoints:
            r = max(4, width // 250)
            draw.ellipse([k.x * width - r, k.y * height - r, k.x * width + r, k.y * height + r], fill=(0, 255, 0))
        pil.thumbnail((900, 900))
        pil.save(out_dir / f"{photo.stem}-face.jpg")
