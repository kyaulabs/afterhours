"""Render the auger's mono motor bed. The game mixes the existing grindstone scrape over it."""
import math
import random
import struct
import subprocess
from pathlib import Path

RATE = 44100
ROOT = Path(__file__).resolve().parents[1] / "resources/assets/hexagens/sounds/block"


def motor():
    rng = random.Random(375)
    phase = rub = body = 0.0
    samples = bytearray()
    # Thirty-two ticks between cutting strokes. Leave a short overlap at each join.
    duration = 1.68
    for i in range(round(duration * RATE)):
        t = i / RATE
        turn = math.tau * t / 1.6
        load = (1 + math.cos(turn * 3 + .32 * math.sin(turn))) / 2
        phase += math.tau * (63 - 4 * load + 1.1 * math.sin(turn * 2)) / RATE
        body += .021 * (rng.uniform(-1, 1) - body)
        rub += .105 * (rng.uniform(-1, 1) - rub)
        hum = .36 * math.sin(phase) + .17 * math.sin(phase * 2 + .4) + .09 * math.sin(phase * 3)
        grit = .85 * body + .40 * rub * (.35 + .65 * load)
        envelope = min(1, t / .055, (duration - t) / .08)
        samples += struct.pack("<h", round(32767 * envelope * (.8 + .2 * load) * (hum + grit)))
    return samples


if __name__ == "__main__":
    ROOT.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(RATE),
                    "-ac", "1", "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "5", str(ROOT / "auger_motor.ogg")],
                   input=motor(), check=True)
