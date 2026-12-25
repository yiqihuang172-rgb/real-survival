"""Builds the 3D models of the frost discs, the Warden pickaxe and the blood chain mask. Run from the project folder: python tools/weapon_models.py

The output is ordinary Minecraft model JSON, which Blockbench can open."""
import json, math, random, struct, zlib

ASSETS = "src/main/resources/assets/realsurvival/"
R = math.sqrt(0.5)


# ---------------------------------------------------------------- pictures
def read_png(path):
    data, pos, idat = open(path, "rb").read(), 8, b""
    while pos < len(data):
        n, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if kind == b"IHDR":
            w, h, depth, colour = struct.unpack(">IIBB", body[:10])
            assert (depth, colour) == (8, 6), "expected 8 bit RGBA"
        elif kind == b"IDAT":
            idat += body
        pos += 12 + n
    raw, stride, rows, last = zlib.decompress(idat), w * 4, [], bytearray(w * 4)
    for y in range(h):
        f, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a, b, c = line[i - 4] if i > 3 else 0, last[i], last[i - 4] if i > 3 else 0
            p = a + b - c
            paeth = min((abs(p - a), 0, a), (abs(p - b), 1, b), (abs(p - c), 2, c))[2]
            line[i] = (line[i] + (0, a, b, (a + b) // 2, paeth)[f]) & 255
        rows.append([tuple(line[x * 4:x * 4 + 4]) for x in range(w)])
        last = line
    return rows


def write_png(path, rows):
    raw = b"".join(b"\0" + b"".join(bytes(p) for p in row) for row in rows)
    chunk = lambda k, d: struct.pack(">I", len(d)) + k + d + struct.pack(">I", zlib.crc32(k + d))
    open(path, "wb").write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", len(rows[0]), len(rows), 8, 6, 0, 0, 0))
                           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def rgb(value):
    return (value >> 16 & 255, value >> 8 & 255, value & 255, 255)


def tile(sheet, left, top, colours, rng):
    """A 16x16 patch of material: mostly the first colours, a few of the last ones."""
    for y in range(16):
        for x in range(16):
            sheet[top + y][left + x] = rgb(colours[min(len(colours) - 1, int(rng.random() ** 1.7 * len(colours)))])


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(rgb(a), rgb(b)))


# ---------------------------------------------------------------- boxes
class Model:
    def __init__(self, sheet_size, seed):
        self.elements, self.size, self.rng = [], sheet_size, random.Random(seed)

    def patch(self, material, w, h):
        """UV of a random piece of a material tile, two pixels to a model unit."""
        k = 16 / self.size
        pw, ph = min(16, max(1, w * 2)), min(16, max(1, h * 2))
        x, y = material[0] + self.rng.randint(0, int(16 - pw)), material[1] + self.rng.randint(0, int(16 - ph))
        return [x * k, y * k, (x + pw) * k, (y + ph) * k]

    def box(self, cx, cy, w, h, z0, z1, angle, material, light=0, front=None, texture="#skin", sides=None):
        """A box centred on cx, cy, turned by angle around the axis that points out of the item."""
        faces = {}
        sizes = {"north": (w, h), "south": (w, h), "east": (z1 - z0, h), "west": (z1 - z0, h), "up": (w, z1 - z0), "down": (w, z1 - z0)}
        for face, (fw, fh) in sizes.items():
            if isinstance(material, list):
                uv = material
            elif front and face in ("north", "south"):
                uv = front if face == "south" else [front[2], front[1], front[0], front[3]]
            else:
                uv = self.patch(material if face in ("north", "south") or not sides else sides, fw, fh)
            faces[face] = {"uv": [round(v, 4) for v in uv], "texture": texture}
        element = {"from": [round(cx - w / 2, 4), round(cy - h / 2, 4), round(z0, 4)], "to": [round(cx + w / 2, 4), round(cy + h / 2, 4), round(z1, 4)], "faces": faces}
        if abs(angle) > 1e-6:
            element["rotation"] = {"angle": round(angle, 3), "axis": "z", "origin": [round(cx, 4), round(cy, 4), 8]}
        if light:
            element["light_emission"] = light
        self.elements.append(element)

    def save(self, name, textures, display):
        head = {"gui_light": "front", "textures": textures, "display": display}
        text = json.dumps(head, indent="\t")[:-2] + ',\n\t"elements": [\n' + ",\n".join("\t\t" + json.dumps(e) for e in self.elements) + "\n\t]\n}\n"
        open(ASSETS + "models/item/" + name + ".json", "w", newline="\n").write(text)
        print(name, len(self.elements), "boxes")


def display(first, first_left, third, gui, ground, fixed):
    """The game mirrors left-hand angles by itself, so first_left is given as written in the file."""
    keys = ("rotation", "translation", "scale")
    make = lambda v: dict(zip(keys, (v[0], v[1], [v[2]] * 3)))
    flip = lambda v: ([v[0][0], -v[0][1], -v[0][2]], v[1], v[2])
    return {"firstperson_righthand": make(first), "firstperson_lefthand": make(first_left), "thirdperson_righthand": make(third),
            "thirdperson_lefthand": make(flip(third)), "gui": make(gui), "ground": make(ground), "fixed": make(fixed), "head": make(([0, 180, 0], [0, 13, 7], 1))}


# ---------------------------------------------------------------- frost disc
def frost_disc():
    art = read_png(ASSETS + "textures/entity/frost_disc.png")  # the 50x50 drawing
    rng = random.Random(3)
    sheet = [[(0, 0, 0, 0)] * 128 for _ in range(128)]
    for y in range(50):
        sheet[y][:50] = [(*p[:3], 255 if p[3] else 0) for p in art[y]]
    DARK, STEEL, DEEP, MID, LIGHT, WHITE = (64, 0), (80, 0), (96, 0), (64, 16), (80, 16), (96, 16)
    for at, colours in ((DARK, (0x0D1428, 0x111A33, 0x1C2A48)), (STEEL, (0x1C2A48, 0x2B3A63, 0x3D4F88)), (DEEP, (0x1C3C9C, 0x1F50D8, 0x1E7FD6)),
                        (MID, (0x38BDF8, 0x2FA4F0, 0x1E7FD6, 0x6BECF8)), (LIGHT, (0x88F8FF, 0x6BECF8, 0x20F6FF, 0xC8FFFF)), (WHITE, (0xFFFFFF, 0xE4FDFF, 0xC8FFFF))):
        tile(sheet, *at, colours, rng)
    write_png(ASSETS + "textures/item/frost_disc_skin.png", sheet)

    unit = 0.4  # one pixel of the drawing in model units
    for name, mirror in (("right", 1), ("left", -1)):
        m = Model(128, 11)

        def tier(radius, half, sides, light=0):
            """A round plate of the drawing, built from rows of equal width."""
            rows = {}
            for y in range(50):
                inside = [x for x in range(50) if math.hypot(x - 24.5, y - 24.5) <= radius]
                if inside:
                    rows.setdefault((inside[0], inside[-1] + 1), []).append(y)
            for (x0, x1), ys in rows.items():
                for part in ([y for y in ys if y < 25], [y for y in ys if y >= 25]):
                    if not part:
                        continue
                    y0, y1 = part[0], part[-1] + 1
                    uv = [x0 / 8, y0 / 8, x1 / 8, y1 / 8]
                    if mirror < 0:
                        uv = [uv[2], uv[1], uv[0], uv[3]]
                    m.box(8 + mirror * ((x0 + x1) / 2 - 25) * unit, 8 - ((y0 + y1) / 2 - 25) * unit, (x1 - x0) * unit, (y1 - y0) * unit, 8 - half, 8 + half, 0,
                          DARK, light, front=uv, sides=sides)

        tier(13.2, 0.75, DARK)
        tier(11.7, 1.15, STEEL)
        tier(7.1, 1.55, LIGHT, 12)
        tier(4.6, 1.95, LIGHT, 14)
        tier(2.3, 2.4, WHITE, 15)
        # Runes stand out of the ring and glow.
        for y in range(50):
            for x in range(50):
                p = art[y][x]
                if 8 < math.hypot(x - 24.5, y - 24.5) < 13 and p[3] and p[1] > 200 and p[0] < 90:
                    m.box(8 + mirror * (x + 0.5 - 25) * unit, 8 - (y + 0.5 - 25) * unit, unit, unit, 8 - 1.35, 8 + 1.35, 0, LIGHT, 15)
        # Six sickle blades: thick at the root, thin at the tip, each with a bright cutting edge.
        steps = 9
        for blade in range(6):
            base = 90 - blade * 60

            def spine(t):
                a, r = math.radians(base + 24 - 50 * t), 5.9 + 3.9 * t ** 1.15
                return r * math.cos(a), r * math.sin(a)

            sx, sy = math.cos(math.radians(base + 4)), math.sin(math.radians(base + 4))
            m.box(8 + mirror * sx * 5.7, 8 + sy * 5.7, 2.6, 1.9, 8 - 0.95, 8 + 0.95, mirror * (base + 4) if mirror > 0 else 180 - (base + 4), DEEP)
            for i in range(steps):
                t = (i + 0.5) / steps
                (x0, y0), (x1, y1) = spine(i / steps), spine((i + 1) / steps)
                length, heading = math.hypot(x1 - x0, y1 - y0), math.atan2(y1 - y0, x1 - x0)
                width = 0.45 + 2.5 * math.sin(math.pi * min(1, 0.12 + 0.86 * t)) ** 0.8 * (1 - 0.35 * t)
                half = 0.7 - 0.5 * t
                cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
                nx, ny = -math.sin(heading), math.cos(heading)  # points outwards
                if nx * cx + ny * cy < 0:
                    nx, ny = -nx, -ny
                turn = lambda deg: deg if mirror > 0 else 180 - deg
                deg = math.degrees(heading)
                place = lambda off, w, h, mat, light: m.box(8 + mirror * (cx + nx * off), 8 + cy + ny * off, length * 1.25, w, 8 - h, 8 + h, turn(deg), mat, light)
                place(-width * 0.30, width * 0.45, half * 1.15, DEEP, 0)
                place(width * 0.08, width * 0.55, half, MID, 4)
                place(width * 0.42, width * 0.30, half * 0.72, LIGHT, 9)
                place(width * 0.62, 0.32, half * 0.40, WHITE, 15)
        m.save("frost_disc_" + name, {"skin": "realsurvival:item/frost_disc_skin", "particle": "realsurvival:item/frost_disc_skin"},
               display(([0, -70, 12], [0.6, 3.4, 0.4], 0.52), ([0, -70, 12], [0.6, 3.4, 0.4], 0.52), ([0, -90, 0], [0, 3.6, 0.5], 0.72), ([22, -28, 0], [0, 0, 0], 0.8), ([90, 0, 0], [0, 2, 0], 0.5), ([0, 180, 0], [0, 0, 0], 0.8)))


# ---------------------------------------------------------------- Warden pickaxe
def warden_pickaxe():
    rng = random.Random(5)
    sheet = [[(0, 0, 0, 0)] * 64 for _ in range(64)]
    BLACK, SCULK, TEAL, BONE, OLD_BONE = (0, 0), (16, 0), (32, 0), (0, 16), (16, 16)
    for at, colours in ((BLACK, (0x050D12, 0x0A1A22, 0x0D2730)), (SCULK, (0x0D2730, 0x0A1A22, 0x123A44, 0x1B5058)), (TEAL, (0x1B5058, 0x123A44, 0x237078)),
                        (BONE, (0xC2BC9F, 0xD6D0B4, 0xE2DDC4, 0xA49E84)), (OLD_BONE, (0x8D8871, 0x77725E, 0xA49E84, 0x5E5A4C))):
        tile(sheet, *at, colours, rng)
    write_png(ASSETS + "textures/item/warden_pickaxe_skin.png", sheet)
    # Each column of the glow beats a little later than the one before, so the light runs from the heart to the tips.
    frames, strip = 24, []
    for f in range(frames):
        row = []
        for x in range(16):
            t = (f / frames - x / 34) % 1
            beat = min(1, 0.25 + 0.75 * (math.exp(-((t - 0.12) / 0.07) ** 2) + 0.75 * math.exp(-((t - 0.36) / 0.08) ** 2)))
            row.append(mix(0x0C7480, 0x29DFEB, beat / 0.6) if beat < 0.6 else mix(0x29DFEB, 0xD8FFFF, (beat - 0.6) / 0.4))
        strip += [row] * 16
    write_png(ASSETS + "textures/item/warden_pickaxe_glow.png", strip)
    open(ASSETS + "textures/item/warden_pickaxe_glow.png.mcmeta", "w", newline="\n").write('{"animation": {"frametime": 2}}\n')

    m = Model(64, 21)

    def part(u, v, along, across, half, material, turn=0.0, light=0, z=None):
        """u runs up the handle, v across it; the whole pickaxe lies diagonally like every handheld tool."""
        z0, z1 = z or (8 - half, 8 + half)
        m.box(8 + (u + v) * R, 8 + (u - v) * R, across, along, z0, z1, -45 + turn, material, light)

    def glow(u, v, along, across, half, distance, turn=0.0, z=None):
        c = min(15, max(0, int(distance)))
        z0, z1 = z or (8 - half, 8 + half)
        m.box(8 + (u + v) * R, 8 + (u - v) * R, across, along, z0, z1, -45 + turn, [c + 0.25, 4, c + 0.75, 12], 15, texture="#glow")

    # Handle: a dark shaft, bone rings, lights between them and a bone pommel.
    part(-1.5, 0, 18, 1.2, 0.6, SCULK)
    for i in range(5):
        u = -8.6 + i * 3.2
        part(u, 0, 0.75, 1.75, 0.88, BONE if i % 2 else OLD_BONE, turn=9)
        if i < 4:
            glow(u + 1.6, 0, 1.1, 0.5, 0.68, 14 - i * 3)
            glow(u + 1.6, 0, 0.8, 1.28, 0.25, 14 - i * 3)
    part(-10.6, 0, 1.5, 2.0, 1.0, BONE)
    part(-11.6, 0, 1.1, 1.2, 0.62, OLD_BONE)

    # Head: two curved horns like the Warden's, thinning out to the tips.
    top, steps = 7.4, 9
    for side in (-1, 1):
        for i in range(steps):
            t = (i + 0.5) / steps
            v = 1.6 + 9.4 * t
            u = top + 0.5 - 0.047 * v * v
            turn = side * math.degrees(math.atan(-0.094 * v))
            along = 0.6 + 3.1 * (1 - t) ** 0.75
            half = 0.28 + 1.0 * (1 - t) ** 0.9
            slant = math.radians(turn)
            across = 9.4 / steps / math.cos(slant) * 1.22

            def at(off):  # moves away from the middle line of the horn
                return u + off * math.cos(slant), side * v - off * math.sin(slant)

            part(*at(0), along, across, half, SCULK, turn)
            part(*at(along * 0.46), along * 0.30, across, half * 0.72, TEAL, turn)
            part(*at(-along * 0.52), along * 0.34, across, half * 0.45, BLACK, turn)
            glow(*at(along * (0.10 if i % 2 else -0.08)), 0.36, across, half + 0.07, 2 + t * 13, turn)
            if i in (2, 4, 6):  # thorns on the back
                part(*at(along * 0.68), 1.5 - t * 0.7, 0.75 - t * 0.3, half * 0.6, TEAL, turn - side * 24)
                glow(*at(along * 0.68 + 0.75 - t * 0.35), 0.35, 0.4, half * 0.42, 4 + t * 12, turn - side * 24)

    # The chest: a dark block with the beating heart, and ribs that arch over it on both faces.
    part(top, 0, 5.2, 4.4, 1.3, BLACK)
    part(top, 0, 4.2, 5.2, 1.18, SCULK)
    part(top + 2.8, 0, 1.0, 2.2, 0.9, TEAL)
    glow(top, 0, 2.5, 2.1, 1.75, 0)
    glow(top, 0, 1.4, 1.2, 2.05, 0)
    for face in (-1, 1):
        span = lambda a, b: (8 + a, 8 + b) if face > 0 else (8 - b, 8 - a)
        for side in (-1, 1):
            for k in (-1, 0, 1):
                u = top + k * 1.55 + 0.15
                part(u + 0.25, side * 2.25, 0.8, 0.9, 0, OLD_BONE, side * -8, z=span(1.1, 2.15))
                part(u, side * 1.55, 0.72, 1.3, 0, BONE, side * -16, z=span(1.95, 2.55 + 0.04 * k))
        part(top + 2.35, 0, 0.6, 3.0, 0, OLD_BONE, z=span(1.2, 2.0))
        part(top - 2.35, 0, 0.6, 2.4, 0, OLD_BONE, z=span(1.2, 1.9))
    m.save("warden_pickaxe", {"skin": "realsurvival:item/warden_pickaxe_skin", "glow": "realsurvival:item/warden_pickaxe_glow", "particle": "realsurvival:item/warden_pickaxe_skin"},
           display(([0, -72, 25], [1.13, 3.2, 1.13], 0.62), ([0, 108, -25], [1.13, 3.2, 1.13], 0.62), ([0, -90, 55], [0, 4, 0.5], 0.85), ([12, -24, 0], [0, 0, 0], 0.72), ([0, 0, 0], [0, 2, 0], 0.5), ([0, 180, 0], [0, 0, 0], 0.8)))


# ---------------------------------------------------------------- blood chain mask
def blood_mask():
    rng = random.Random(9)
    sheet = [[(0, 0, 0, 0)] * 64 for _ in range(64)]
    IRON, PLATE, EDGE, BONE, BLOOD = (0, 0), (16, 0), (32, 0), (0, 16), (16, 16)
    for at, colours in ((IRON, (0x141419, 0x1B1B22, 0x0E0E12)), (PLATE, (0x26262F, 0x2F2F3A, 0x1D1D25, 0x3A3A47)), (EDGE, (0x5A5C6B, 0x6E7182, 0x4A4C59, 0x8A8DA0)),
                        (BONE, (0xD8CDB0, 0xC6B998, 0xE8DFC8, 0xA89A78)), (BLOOD, (0x5A0810, 0x43060C, 0x7A0C16))):
        tile(sheet, *at, colours, rng)
    write_png(ASSETS + "textures/item/blood_mask_skin.png", sheet)
    frames, strip = 20, []
    for f in range(frames):
        row = []
        for x in range(16):
            breath = 0.5 + 0.5 * math.sin(2 * math.pi * (f / frames - x / 32))
            row.append(mix(0xB00818, 0xFF2636, breath / 0.7) if breath < 0.7 else mix(0xFF2636, 0xFF9A7A, (breath - 0.7) / 0.3))
        strip += [row] * 16
    write_png(ASSETS + "textures/item/blood_mask_glow.png", strip)
    open(ASSETS + "textures/item/blood_mask_glow.png.mcmeta", "w", newline="\n").write('{"animation": {"frametime": 3}}\n')

    m = Model(64, 31)
    # Worn on a head that fills 1.6 to 14.4; the face looks towards low z.
    add = lambda x, y, w, h, z0, z1, mat, turn=0.0: m.box(x, y, w, h, z0, z1, turn, mat)

    def glow(x, y, w, h, z0, z1, phase, turn=0.0):
        m.box(x, y, w, h, z0, z1, turn, [phase + 0.25, 4, phase + 0.75, 12], 15, texture="#glow")

    # Skull cap and face plates; the brow hangs over the eyes, the jaw narrows.
    add(8, 13.3, 13.6, 2.8, 0.9, 6.0, IRON)
    add(8, 14.9, 12.0, 0.9, 1.4, 7.5, PLATE)
    add(8, 9.6, 12.8, 4.9, 1.15, 2.2, IRON)
    add(8, 4.6, 10.4, 5.6, 1.05, 2.4, IRON)
    for s in (-1, 1):
        add(8 + s * 3.5, 11.5, 6.6, 1.35, -0.15, 1.6, PLATE, s * 17)      # angry brow
        add(8 + s * 3.5, 12.25, 6.4, 0.45, -0.35, 1.4, EDGE, s * 17)
        add(8 + s * 4.7, 7.0, 3.6, 3.4, 0.35, 1.7, PLATE, s * -13)        # cheek
        add(8 + s * 5.6, 5.6, 0.6, 5.6, 0.1, 1.9, EDGE, s * -16)
        add(8 + s * 6.75, 8.6, 0.9, 9.6, 1.2, 6.2, IRON)                  # temple guard
        glow(8 + s * 3.35, 9.75, 3.9, 1.15, 0.75, 1.3, 1, s * 19)         # eye slit
        glow(8 + s * 2.6, 9.45, 1.3, 0.9, 0.55, 1.2, 0, s * 19)
        glow(8 + s * 4.1, 7.6, 0.4, 2.7, 0.2, 1.0, 5, s * 5)              # cracks that bleed light
        glow(8 + s * 4.5, 5.7, 0.35, 1.5, 0.2, 1.0, 9, s * -14)
        add(8 + s * 2.6, 7.9, 0.5, 2.0, 0.7, 1.4, BLOOD)
        # Broken horns, bending outwards in four steps.
        for i, (x, y, size, turn) in enumerate(((6.7, 14.2, 2.5, 38), (8.0, 15.6, 2.1, 26), (8.7, 17.2, 1.6, 12), (8.8, 18.6, 1.0, -4))):
            add(8 + s * x, y, size, 2.1, 3.4 - size / 2, 3.4 + size / 2, (IRON, PLATE, PLATE, EDGE)[i], -s * turn)
        glow(8 + s * 7.6, 15.0, 2.45, 0.35, 2.15, 4.65, 12, -s * 32)
    # Nose ridge.
    add(8, 9.0, 1.5, 5.4, -0.25, 1.6, PLATE)
    add(8, 9.3, 0.6, 5.0, -0.6, 1.2, EDGE)
    # Bared fangs between two dark lips.
    add(8, 5.75, 8.2, 0.8, 0.3, 1.5, PLATE)
    add(8, 2.35, 6.6, 0.9, 0.2, 1.6, PLATE)
    glow(8, 4.1, 7.0, 2.6, 0.9, 1.15, 7)
    for i in range(6):
        x = 8 + (i - 2.5) * 1.18
        long = i in (1, 4)
        add(x, 4.75 - (0.35 if long else 0), 0.82, 2.0 if long else 1.3, 0.35, 1.2, BONE)
        add(x + 0.1, 3.05, 0.72, 0.9, 0.45, 1.2, BONE)
    # A crown of spikes.
    for i in range(5):
        x, tall = 8 + (i - 2) * 2.35, (1.9, 2.7, 3.7, 2.7, 1.9)[i]
        add(x, 15.0 + tall / 2, 1.0, tall, 1.5, 2.5, PLATE, (2 - i) * 7)
        add(x - (2 - i) * 0.25, 15.2 + tall, 0.55, 1.1, 1.72, 2.28, EDGE, (2 - i) * 7 + 45 * 0)

    def chain(x0, y0, x1, y1, z, size=1.0):
        """Links that lie flat and on edge by turns, some with a barb."""
        length = math.hypot(x1 - x0, y1 - y0)
        count, turn = max(1, round(length / (1.25 * size))), math.degrees(math.atan2(y1 - y0, x1 - x0))
        for i in range(count):
            t = (i + 0.5) / count
            x, y, long = x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, length / count * 1.35
            nx, ny = -math.sin(math.radians(turn)), math.cos(math.radians(turn))
            if i % 2:
                add(x, y, long, 0.38 * size, z - 0.62 * size, z + 0.45 * size, EDGE, turn)
            else:
                for side in (-1, 1):
                    add(x + nx * side * 0.45 * size, y + ny * side * 0.45 * size, long, 0.36 * size, z - 0.24 * size, z + 0.2 * size, EDGE, turn)
                for end in (-1, 1):
                    c, d = math.cos(math.radians(turn)), math.sin(math.radians(turn))
                    add(x + c * end * long * 0.4, y + d * end * long * 0.4, 0.36 * size, 1.2 * size, z - 0.25 * size, z + 0.21 * size, EDGE, turn)
                if i % 4 == 0:
                    add(x, y, 0.75 * size, 0.75 * size, z - 0.7 * size, z + 0.1, BLOOD, turn + 45)

    # Two chains cross the face, one runs around the head, two hang from the jaw.
    chain(1.7, 13.4, 14.2, 2.6, -0.75)
    chain(14.3, 13.4, 10.0, 9.7, -0.85)
    chain(5.6, 5.9, 1.9, 2.7, -0.85)
    for s in (-1, 1):
        chain(8 + s * 4.9, 1.8, 8 + s * 5.4, -4.2, 0.7, 0.9)
        glow(8 + s * 5.45, -4.9, 0.9, 0.9, 0.25, 1.15, 14, 45)
        for i in range(7):
            add(8 + s * 6.95, 11.4, 0.45 if i % 2 else 0.85, 0.95 if i % 2 else 0.45, 6.0 + i * 1.3, 7.6 + i * 1.3, EDGE)
    for i in range(10):
        add(8 + (i - 4.5) * 1.42, 11.4, 1.75, 0.45 if i % 2 else 0.95, 14.5, 14.95 if i % 2 else 14.8, EDGE)
    face = lambda y, x=0, tilt=0: [x, 180 + y, tilt]
    m.save("blood_mask", {"skin": "realsurvival:item/blood_mask_skin", "glow": "realsurvival:item/blood_mask_glow", "particle": "realsurvival:item/blood_mask_skin"}, {
        "gui": {"rotation": face(24, 10), "translation": [0, -0.4, 0], "scale": [0.72] * 3},
        "firstperson_righthand": {"rotation": face(-20), "translation": [0, 2.5, 0], "scale": [0.5] * 3},
        "firstperson_lefthand": {"rotation": face(-20), "translation": [0, 2.5, 0], "scale": [0.5] * 3},
        "thirdperson_righthand": {"rotation": [60, 180, 0], "translation": [0, 3, 0], "scale": [0.45] * 3},
        "thirdperson_lefthand": {"rotation": [60, 180, 0], "translation": [0, 3, 0], "scale": [0.45] * 3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5] * 3},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, -4], "scale": [0.85] * 3}})


def blood_wave():
    """The energy of the wave: a white-hot front edge that turns crimson and frays out into dark red."""
    rng = random.Random(4)
    streak = [rng.random() for _ in range(64)]
    streak = [(streak[i - 1] + streak[i] * 2 + streak[(i + 1) % 64]) / 4 for i in range(64)]
    rows = []
    for y in range(32):
        v, row = y / 31, []
        for x in range(64):
            fray = v * (0.75 + 0.9 * (1 - streak[x])) + 0.05 * math.sin(x * 0.6 + y * 0.8)
            alpha = max(0.0, 1 - fray) ** 0.8
            colour = mix(0xFFC8B0, 0xFF2030, v / 0.12) if v < 0.12 else mix(0xFF2030, 0xA00418, (v - 0.12) / 0.3) if v < 0.42 else mix(0xA00418, 0x3C0010, (v - 0.42) / 0.58)
            row.append((*colour[:3], int(255 * min(1, alpha * 1.1))) if len(colour) == 3 else (*[int(c) for c in colour[:3]], int(255 * min(1, alpha * 1.1))))
        rows.append(row)
    write_png(ASSETS + "textures/entity/blood_wave.png", rows)


def bleeding_icon():
    drop = ["........#.........", "........#.........", ".......###........", ".......###........", "......#####.......", ".....#######......", ".....#######......", "....#########.....",
            "...##o########....", "...#oo########....", "...#o#########....", "...#o#########....", "...##o########....", "....#########.....", ".....#######......", ".......###........", "..................", ".................."]
    rows = [[(0, 0, 0, 0) if c == "." else rgb(0xFF8A80) if c == "o" else rgb(0xB40C1C if x < 9 else 0x7E0612) for x, c in enumerate(line)] for line in drop]
    write_png(ASSETS + "textures/mob_effect/bleeding.png", rows)


frost_disc()
warden_pickaxe()
blood_mask()
blood_wave()
bleeding_icon()
