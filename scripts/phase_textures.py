"""Pixel artwork for the Phase hardware's sight glasses and inset markings."""
import struct
import zlib


def png(size, pixels):
    def chunk(name, data):
        return struct.pack(">I", len(data)) + name + data + struct.pack(">I", zlib.crc32(name + data))
    scan = b"".join(b"\0" + b"".join(bytes.fromhex(c) for c in row) for row in pixels)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">2I5B", size, len(pixels), 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(scan, 9)) + chunk(b"IEND", b""))


def data_bus():
    """Two packets follow a violet glass fibre. The half-length arms sample one packet."""
    colors = ("49146a", "7427b4", "9839ee", "bf66ff", "de9cff", "fbd6ff")
    for offset in range(8):
        for y in range(16):
            # Use the same square strip for all four long sides of the fibre.
            ridge = min(y, 15-y) // 2
            yield [colors[min(5, ridge + (2 if (x+offset)%8 < 2 else 0))] + "ff" for x in range(16)]


def textures(entries):
    def save(name, pixels):
        entries["assets/hexagens/textures/block/phase_" + name + ".png"] = png(len(pixels), pixels)

    markings = {
        "item_mark": ("ffb83e", ["##...##...", ".##...##..", "..##...##.", "...##...##", "..##...##.", ".##...##..", "##...##..."]),
        "energy_mark": ("ffd43c", [".....##..", "....##...", "...##....", "..#####..", ".#####...", "....##...", "...##....", "..##....."]),
        "interface_mark": ("1be6ed", ["##..##"] * 8),
        "card_mark": ("e48aff", [".......##.......", "......####......", ".....##..##.....",
                                   "##..##....##..##", ".####......####.", "##..##....##..##",
                                   ".....##..##.....", "......####......", ".......##......."]),
    }
    for name,(ink,lines) in markings.items():
        card = name == "card_mark"
        pixels = [["401950ff" if card else "17161aff" for _ in range(16)] for _ in range(16)]
        x0,y0=(16-len(lines[0]))//2,(16-len(lines))//2
        for y,row in enumerate(lines):
            for x,c in enumerate(row):
                if c=="#":
                    pixels[y0+y][x0+x]=ink+"ff"
        save(name,pixels)

    for name,base,shine in (("sight","23233760","b4c2e388"),("tube","5d96bd32","b6d7ec9e")):
        pixels=[[base for _ in range(16)] for _ in range(16)]
        for x,y in ((1,5),(2,4),(3,3),(4,2),(12,13),(13,12),(14,11)):
            pixels[y][x]=shine
        save(name,pixels)
    fibre = "assets/hexagens/textures/block/phase_ore_line.png"
    entries[fibre] = png(16, list(data_bus()))
    entries[fibre + ".mcmeta"] = b'{"animation":{"frametime":3}}\n'
    palettes={"rail":("231b2b","34273d","4a3756"),
              "tube_rim":("849ab3","a2b8c9","c0d5df")}
    for name,colors in palettes.items():
        pixels=[]
        for y in range(16):
            row=[]
            for x in range(16):
                v=(x//3*7+y//2*13+(x//4)*(y//3)*5)%17
                row.append(colors[0 if v<5 else 2 if v>13 else 1]+"ff")
            pixels.append(row)
        save(name,pixels)
