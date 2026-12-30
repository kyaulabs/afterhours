"""Lossless animation storage shared by the hunt and Angler Blender exporters."""
import gzip
import struct

import numpy as np


def write_creature(path, vertex_count, triangles, poses):
    """Keep logical pose indices stable, even for mirrored or unused clip slots."""
    if not vertex_count or not triangles or len(triangles) % 34 or not poses or len(poses) % (vertex_count * 6):
        raise ValueError(f"Incomplete geometry or animation for {path.name}")
    frames = np.frombuffer(poses, dtype=">i2").reshape(-1, 3 * vertex_count)
    # Identical frames share one immutable pose in the client. Preserve first occurrence
    # order so that adjacent samples of a moving joint stay together in the stream.
    unique = {}
    indices = [unique.setdefault(row.tobytes(), len(unique)) for row in frames]
    samples = np.frombuffer(b"".join(unique), dtype=">i2").reshape(-1, 3 * vertex_count)
    # The first value in each track is absolute. Signed 16-bit wrap on both sides
    # preserves the original fixed-point samples even across large pose changes.
    tracks = samples.T.copy()
    tracks[:, 1:] = np.diff(tracks, axis=1)
    header = struct.pack(">4sHHHH", b"ANG2", vertex_count, len(triangles) // 34, len(frames), len(unique))
    with path.open("wb") as target, gzip.GzipFile(filename="", fileobj=target, mode="wb", mtime=0) as stream:
        stream.write(header)
        stream.write(triangles)
        stream.write(np.asarray(indices, dtype=">u2").tobytes())
        stream.write(tracks.tobytes())
    print(f"{path.stem}: {vertex_count} vertices, {len(triangles) // 34} triangles, "
          f"{len(unique)} unique poses across {len(frames)} frames")
