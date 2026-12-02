"""Bake the approved Blender action for the Hexagens entity renderer.

blender -b hexagens/art/void_angler.blend -P hexagens/art/export_void_angler.py
"""
import gzip
import struct
import zlib
from pathlib import Path

import bpy

assets = Path(__file__).resolve().parents[1] / "resources/assets/hexagens"
scene = bpy.context.scene
rig = next(obj for obj in bpy.data.collections["Void Angler"].objects if obj.type == "ARMATURE")
meshes = sorted((obj for obj in rig.children if obj.type == "MESH"), key=lambda obj: obj.name)


def png(name, width, pixels):
    # Minecraft reads PNG rows from the top. Blender supplies rows from the bottom.
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    rows = b"".join(b"\0" + pixels[y*width*3:(y+1)*width*3] for y in reversed(range(width)))
    target = assets / "textures/entity" / (name + ".png")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, width, 8, 2, 0, 0, 0)) +
                       chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


def tile(image, repeat, name):
    size = image.size[0]
    pixels = list(image.pixels)
    side = size * repeat
    png(name, side, bytes(round(255 * pixels[4*((y%size)*size+x%size)+c])
                          for y in range(side) for x in range(side) for c in range(3)))


tile(bpy.data.images["Angler hide • 32 px"], 4, "void_angler")
tile(bpy.data.images["Lure face • 4 px"], 1, "void_angler_lure")
png("void_angler_solid", 1, b"\xff\xff\xff")
faces = bytearray()
offset = 0
for obj in meshes:
    mesh = obj.data
    mesh.calc_loop_triangles()
    uv = mesh.uv_layers.active.data
    for tri in mesh.loop_triangles:
        mat = mesh.materials[tri.material_index]
        kind = 0 if mat.name.startswith("Hide") else 2 if mat.name.startswith("Lure •") else 1
        rgb = [255]*3 if kind != 1 else [round(255 * (1.055 * c**(1/2.4) - .055 if c > .0031308 else 12.92*c))
                                         for c in mat.diffuse_color[:3]]
        faces.extend(struct.pack(">4B", kind, *rgb))
        for loop, vertex in zip(tri.loops, tri.vertices):
            u, v = uv[loop].uv
            if kind == 0:
                u, v = .5 + u/4, .5 + v/4
            faces.extend(struct.pack(">Hff", offset+vertex, u, 1-v))
    offset += len(mesh.vertices)

# Each frame stores local vertex positions in 1/2048 blocks. Movement of the travel
# bone belongs to the server, so the geometry cannot move ahead of its hitbox.
frames = bytearray()
for frame in range(1, 97):
    scene.frame_set(frame)
    graph = bpy.context.evaluated_depsgraph_get()
    travel = rig.pose.bones["travel"].location.x
    for obj in meshes:
        posed = obj.evaluated_get(graph)
        for vert in posed.data.vertices:
            x, y, z = posed.matrix_world @ vert.co
            frames.extend(struct.pack(">hhh", *(round(n*2048) for n in (-y, z+1.7, -(x-travel)-1.55))))
target = assets / "models/entity/void_angler.bin.gz"
target.parent.mkdir(parents=True, exist_ok=True)
header = struct.pack(">4sHHH", b"ANG1", offset, len(faces)//34, 96)
target.write_bytes(gzip.compress(header + faces + frames, compresslevel=9, mtime=0))
