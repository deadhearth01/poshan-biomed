#!/usr/bin/env python3
"""Prepares photographs of real people looking at known points, to measure the gaze engine on.

    pip install mediapipe h5py numpy opencv-python-headless requests
    python3 tools/gaze-validation/extract.py /some/folder/outside/the/repository
    POSHAN_GAZE_DATA=/some/folder/outside/the/repository/gaze.bin \
        ./gradlew :shared:jvmTest --tests '*RealGazeCheck*' -i --rerun-tasks | grep GAZE     (in android/)

The photographs are a sample of MPIIFaceGaze (Zhang et al., IEEE TPAMI 2019): 15 adults using
their own laptops at home. Its licence is CC BY-NC-SA 4.0, so they are for measuring only.
Nothing in the app is learned from them, and neither they nor the output may be committed.
"""
import collections
import concurrent.futures as cf
import io
import os
import struct
import sys

import numpy as np

URL = "https://huggingface.co/datasets/doanhlt/degraded-gaze-mpiifacegaze/resolve/main/MPIIFaceGaze.h5"
MODEL = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../android/app/src/main/assets/face_landmarker.task")
PEOPLE = [f"p{i:02d}" for i in range(15)]
DAYS, PER_DAY, SIZE = 4, 45, 224


class Remote(io.RawIOBase):
    """Reads a few parts of a very large file without fetching all of it."""

    BLOCK = 1 << 18

    def __init__(self):
        import requests

        self.web = requests.Session()
        head = self.web.head(URL, allow_redirects=False)
        self.url, self.size, self.at = head.headers["location"], int(head.headers["x-linked-size"]), 0
        self.kept = collections.OrderedDict()

    def seekable(self):
        return True

    def readable(self):
        return True

    def seek(self, offset, whence=0):
        self.at = offset + (0, self.at, self.size)[whence]
        return self.at

    def tell(self):
        return self.at

    def block(self, i):
        if i not in self.kept:
            end = min(self.size, (i + 1) * self.BLOCK) - 1
            answer = self.web.get(self.url, headers={"Range": f"bytes={i * self.BLOCK}-{end}"}, timeout=60)
            answer.raise_for_status()
            self.kept[i] = answer.content
            if len(self.kept) > 64:
                self.kept.popitem(False)
        return self.kept[i]

    def readinto(self, out):
        want, done = min(len(out), self.size - self.at), 0
        while done < want:
            i, skip = divmod(self.at, self.BLOCK)
            part = self.block(i)[skip:skip + want - done]
            out[done:done + len(part)] = part
            done += len(part)
            self.at += len(part)
        return done


def fetch(job):
    """The four days with most photographs of one person, evenly spread."""
    import h5py

    person, folder = job
    path = f"{folder}/{person}.npz"
    if os.path.exists(path):
        return
    group = h5py.File(Remote(), "r")[person]
    days = collections.defaultdict(list)
    for i, name in enumerate(group["file"][:]):
        days[name.decode().split("/")[0]].append(i)
    chosen, label = [], []
    for day, photos in sorted(days.items(), key=lambda d: -len(d[1]))[:DAYS]:
        some = photos[::max(1, len(photos) // PER_DAY)][:PER_DAY]
        chosen += some
        label += [day] * len(some)
    np.savez(path, img=np.stack([group["image"][i] for i in chosen]), gaze=group["gaze"][:][chosen], day=np.array(label))


def measure(job):
    """What the app's own face model finds in each photograph, packed for the Kotlin test."""
    import mediapipe as mp
    from mediapipe.tasks import python as tasks
    from mediapipe.tasks.python import vision

    person, folder = job
    data, out, count, half = np.load(f"{folder}/{person}.npz"), io.BytesIO(), 0, SIZE // 2
    find = vision.FaceLandmarker.create_from_options(vision.FaceLandmarkerOptions(
        base_options=tasks.BaseOptions(model_asset_path=MODEL), running_mode=vision.RunningMode.IMAGE, num_faces=1,
        min_face_detection_confidence=0.3, min_face_presence_confidence=0.3, output_facial_transformation_matrixes=True))
    for image, gaze, day in zip(data["img"], data["gaze"], data["day"]):
        # Set in a black border, so that the face does not touch the edge, as in a camera picture.
        wide = np.zeros((2 * SIZE, 2 * SIZE, 3), np.uint8)
        wide[half:half + SIZE, half:half + SIZE] = image[:, :, ::-1]
        seen = find.detect(mp.Image(image_format=mp.ImageFormat.SRGB, data=wide))
        if not seen.face_landmarks:
            continue
        who = f"{person}-{day}".encode()
        points = np.array([[p.x * 2 * SIZE - half, p.y * 2 * SIZE - half, p.z * 2 * SIZE] for p in seen.face_landmarks[0]])
        degrees = gaze * 180 / np.pi
        light = np.clip(image[:, :, 2] * 0.6 + image[:, :, 1] * 0.4, 0, 255).astype(np.uint8)
        out.write(struct.pack(">H", len(who)) + who + struct.pack(">ff", -degrees[1], -degrees[0]))
        # Column by column, as Android delivers it.
        out.write(np.asarray(seen.facial_transformation_matrixes[0]).T.astype(">f4").tobytes())
        out.write(points.astype(">f4").tobytes() + struct.pack(">ii", SIZE, SIZE) + light.tobytes())
        count += 1
    return count, out.getvalue()


def main():
    folder = os.path.abspath(sys.argv[1])
    if os.path.abspath(os.path.join(os.path.dirname(__file__), "../..")) in folder:
        sys.exit("Choose a folder outside the repository: these photographs may not be committed.")
    os.makedirs(folder, exist_ok=True)
    jobs = [(person, folder) for person in PEOPLE]
    with cf.ProcessPoolExecutor(4) as pool:
        list(pool.map(fetch, jobs))
        parts = list(pool.map(measure, jobs))
    with open(f"{folder}/gaze.bin", "wb") as f:
        f.write(struct.pack(">i", sum(n for n, _ in parts)))
        for _, part in parts:
            f.write(part)
    print(f"{sum(n for n, _ in parts)} photographs of {len(PEOPLE)} people -> {folder}/gaze.bin")


if __name__ == "__main__":
    main()
