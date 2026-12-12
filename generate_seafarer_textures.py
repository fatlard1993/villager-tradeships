#!/usr/bin/env python3
"""Generate the crew's sea clothes: overlay sheets drawn over a villager's or wandering trader's own.

Pandorical draws an overlay as a cutout layer on the entity's own model, so each sheet is laid out
exactly like vanilla's villager.png (64x64, the villager model) and every transparent pixel leaves
the villager showing through. On a villager Pandorical draws it over the biome, profession and
level layers too, so a sheet covers the profession's robe; the level badge on the belly (11-12,
54-56) is left clear on every villager sheet so the level still shows. Painted pixel by pixel onto
the boxes as VillagerModel.createBodyModel (26.4) declares them:

    head      8x10x8  at 0,0     (the face is the front, rows 8-17, columns 8-15)
    hat       8x10x8  at 32,0    (a shell just outside the head: caps go here)
    hat rim   16x16x1 at 30,47   (a flat plate laid round the head at the brow: brims go here;
                                  the face's top rows lie behind the head, its bottom rows in front)
    body      8x12x6  at 16,20
    jacket    8x20x6  at 0,38    (the robe, over the body down to the shins)
    arms      upper arms 4x8x4 at 44,22 (both, the left mirrored); forearms 8x4x4 at 40,38, one bar
              across the chest. A villager's hands are inside its sleeves; a wandering trader's show
              on the front of the bar, columns 46-49.
    legs      4x12x4  at 0,22    (only the shins show below the robe)

Sixteen sheets: one for each profession that signs on, dressed as the place it fills aboard (the
armourer is the master-at-arms, the butcher the cook), the captain's, a plain sailor's for a trade
with none of its own, and the sea trader's for the wandering traders. Vanilla's textures are only read to render the previews; the sheets are drawn from nothing.

Pure stdlib. Deterministic: re-running produces identical bytes.

Usage: python3 generate_seafarer_textures.py [path/to/minecraft.jar] [--preview DIR]
    --preview DIR   also write each sheet over a vanilla villager of its own profession (a plains
                    one, at the journeyman's iron badge) or the wandering trader, as a front and back view and as
                    the whole sheet, scaled up, plus all of them side by side.
"""

import glob
import os
import struct
import sys
import zipfile
import zlib

PREVIEW = None
if "--preview" in sys.argv:
    i = sys.argv.index("--preview")
    PREVIEW = sys.argv[i + 1]
    del sys.argv[i:i + 2]

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/villager-tradeships-justfatlard/textures/entity/crew")
SIZE = 64
CLEAR = (0, 0, 0, 0)

WHITE, WHITE_SHADE = (236, 234, 226, 255), (204, 200, 190, 255)
NAVY, NAVY_DARK = (34, 46, 94, 255), (22, 30, 64, 255)
RED, RED_DARK = (178, 36, 36, 255), (122, 22, 24, 255)
GOLD, GOLD_DARK = (220, 176, 56, 255), (156, 118, 32, 255)
OILSKIN, OILSKIN_DARK = (236, 196, 44, 255), (190, 150, 26, 255)
WOOL, WOOL_DARK = (214, 204, 182, 255), (176, 164, 140, 255)
CAP_RED, CAP_RED_DARK = (160, 40, 40, 255), (112, 26, 28, 255)
SLATE, SLATE_DARK = (70, 78, 88, 255), (50, 56, 64, 255)
LEATHER, LEATHER_DARK = (112, 72, 40, 255), (76, 48, 26, 255)
BOOT, BOOT_DARK = (46, 34, 28, 255), (30, 22, 18, 255)
TEAL, TEAL_DARK = (30, 104, 110, 255), (18, 70, 76, 255)
FELT, FELT_DARK = (96, 64, 40, 255), (66, 44, 28, 255)
BLACK = (24, 22, 26, 255)
STEEL, STEEL_DARK = (168, 172, 178, 255), (112, 116, 124, 255)
COAT_RED, COAT_RED_DARK = (140, 30, 32, 255), (96, 20, 22, 255)
CREAM, CREAM_DARK = (226, 214, 184, 255), (188, 174, 142, 255)
CANVAS, CANVAS_DARK = (200, 186, 150, 255), (160, 146, 112, 255)
STRAW, STRAW_DARK = (214, 182, 102, 255), (166, 134, 64, 255)
GREEN, GREEN_DARK = (58, 96, 52, 255), (38, 66, 34, 255)
PURPLE, PURPLE_DARK = (104, 52, 128, 255), (70, 32, 88, 255)
SOOT, SOOT_DARK = (52, 50, 54, 255), (34, 32, 36, 255)
TAR = (30, 26, 24, 255)
BROWN, BROWN_DARK = (128, 92, 58, 255), (92, 64, 38, 255)
BLOOD = (120, 24, 24, 255)


# ---------------------------------------------------------------- the model's boxes

class Box:
    """One cube of the model, by its texture offset and size, as Minecraft unwraps it: the top and
    bottom side by side above a strip of right, front, left, back. Right is the entity's own right."""

    def __init__(self, u, v, w, h, d):
        self.u, self.v, self.w, self.h, self.d = u, v, w, h, d

    def top(self):
        return self.u + self.d, self.v, self.w, self.d

    def bottom(self):
        return self.u + self.d + self.w, self.v, self.w, self.d

    def front(self):
        return self.u + self.d, self.v + self.d, self.w, self.h

    def back(self):
        return self.u + 2 * self.d + self.w, self.v + self.d, self.w, self.h

    def strip(self):
        """The four sides as one band, all the way round."""
        return self.u, self.v + self.d, 2 * (self.w + self.d), self.h


HEAD = Box(0, 0, 8, 10, 8)
HAT = Box(32, 0, 8, 10, 8)
RIM = Box(30, 47, 16, 16, 1)
BODY = Box(16, 20, 8, 12, 6)
JACKET = Box(0, 38, 8, 20, 6)
UPPER_ARM = Box(44, 22, 4, 8, 4)
FOREARMS = Box(40, 38, 8, 4, 4)
LEG = Box(0, 22, 4, 12, 4)

# The level badge, drawn by vanilla on the robe's front: left clear so the level shows through.
BADGE = {(11, 54), (12, 54), (11, 55), (12, 55), (11, 56), (12, 56)}


def blank():
    return [[CLEAR] * SIZE for _ in range(SIZE)]


def put(sheet, x, y, colour):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        sheet[y][x] = colour


def rect(sheet, x0, y0, x1, y1, colour):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(sheet, x, y, colour)


def face(sheet, region, colour):
    x, y, w, h = region
    rect(sheet, x, y, x + w - 1, y + h - 1, colour)


def band(sheet, box, row, colour, rows=1):
    """Rows of a box's sides, all the way round. row counts from the top of the box."""
    x, y, w, _ = box.strip()
    rect(sheet, x, y + row, x + w - 1, y + row + rows - 1, colour)


def clear_badge(sheet):
    for x, y in BADGE:
        put(sheet, x, y, CLEAR)


# ---------------------------------------------------------------- hats

def brim(sheet, colour, edge, radius, back=0, only_front=False):
    """A brim on the rim plate, round, on both its faces. The plate's rows run back to front and its
    columns side to side, centred on 7.5; back lengthens it behind, as a sou'wester's flap; only_front
    keeps just the part ahead of the face, a cap's peak."""
    for fx in (31, 48):
        for row in range(16):
            for col in range(16):
                dx, dz = col - 7.5, row - 7.5
                if only_front and dz < 4:
                    continue
                reach = radius + (back if dz < 0 else 0)
                limit = (dx * dx) / (radius * radius) + (dz * dz) / (reach * reach)
                if limit > 1.0:
                    continue
                outer = (dx * dx) / ((radius - 1) ** 2) + (dz * dz) / ((reach - 1) ** 2) > 1.0
                put(sheet, fx + col, 48 + row, edge if outer else colour)


def crown(sheet, colour, rows, shade=None, top=None):
    """A cap's crown on the hat shell: its top and the upper rows all round."""
    face(sheet, HAT.top(), top or colour)
    band(sheet, HAT, 0, colour, rows=rows)
    if shade:
        band(sheet, HAT, rows - 1, shade)


# Every villager's cap reaches five rows down the hat shell, to the brows: a profession's own hat
# lies within those rows, and the overlay can only draw over it, never take it away. A cartographer's
# monocle and a librarian's spectacles sit lower, on the face, and stay.
CAP_ROWS = 5


def dixie_cup(sheet):
    """The sailor's white cap: a round crown and a short brim turned up all round."""
    crown(sheet, WHITE, CAP_ROWS, WHITE_SHADE)
    band(sheet, HAT, 0, WHITE_SHADE)
    brim(sheet, WHITE, WHITE_SHADE, 5.5)


def sou_wester(sheet):
    """Yellow oilskin, a broad brim with a long flap behind to keep the rain off the neck."""
    crown(sheet, OILSKIN, CAP_ROWS, OILSKIN_DARK)
    bx, by, _, _ = HAT.back()
    rect(sheet, bx, by + CAP_ROWS, bx + 7, by + 7, OILSKIN_DARK)  # the flap down the nape
    brim(sheet, OILSKIN, OILSKIN_DARK, 6.0, back=1.5)


def watch_cap(sheet):
    """A red knitted watch cap, ribbed, its cuff turned up over the ears. No brim."""
    crown(sheet, CAP_RED, CAP_ROWS)
    x, y, w, _ = HAT.strip()
    for px in range(x, x + w, 2):
        put(sheet, px, y + 1, CAP_RED_DARK)
    band(sheet, HAT, CAP_ROWS - 2, CAP_RED_DARK, rows=2)  # the cuff


def peaked_cap(sheet):
    """The captain's cap: a white top over a navy band with a gold badge, and a black peak."""
    crown(sheet, NAVY, CAP_ROWS, top=WHITE)
    band(sheet, HAT, 0, WHITE)
    band(sheet, HAT, CAP_ROWS - 1, NAVY_DARK)
    fx, fy, _, _ = HAT.front()
    rect(sheet, fx + 3, fy + 2, fx + 4, fy + 3, GOLD)
    brim(sheet, BLACK, BLACK, 4.5, only_front=True)


def wide_hat(sheet):
    """The sea trader's broad felt hat, a teal band round the crown."""
    crown(sheet, FELT, 4, FELT_DARK)
    band(sheet, HAT, 3, TEAL)
    brim(sheet, FELT, FELT_DARK, 7.5)


# ---------------------------------------------------------------- clothes

def robe(sheet, rows, colour):
    """Rows of the robe, sides and its top, filled."""
    face(sheet, JACKET.top(), colour)
    for row in rows:
        band(sheet, JACKET, row, colour)


def trousers(sheet, colour, dark):
    """From the belt to the hem of the robe, and on down the shins to boots."""
    for row in range(13, 20):
        band(sheet, JACKET, row, colour)
    x, y, _, _ = JACKET.front()
    rect(sheet, x + 3, y + 13, x + 4, y + 19, dark)  # the seam between the legs
    for row in range(0, 8):
        band(sheet, LEG, row, colour)
    band(sheet, LEG, 8, BOOT, rows=4)
    band(sheet, LEG, 8, BOOT_DARK)
    face(sheet, LEG.bottom(), BOOT_DARK)


def belt(sheet, buckle=GOLD):
    band(sheet, JACKET, 11, LEATHER)
    band(sheet, JACKET, 12, LEATHER_DARK)
    x, y, _, _ = JACKET.front()
    put(sheet, x + 3, y + 11, buckle)
    put(sheet, x + 3, y + 12, buckle)


def sleeves(sheet, colour, cuff, stripe=None, hands=False):
    """Both upper arms and the bar of forearms. A villager's hands are in its sleeves, so the bar is
    sleeve all through; a trader's show in the front middle, and are left clear."""
    for row in range(8):
        band(sheet, UPPER_ARM, row, stripe if stripe and row % 2 else colour)
    face(sheet, UPPER_ARM.top(), colour)
    x, y, w, h = UPPER_ARM.top()
    rect(sheet, x + w, y, x + 2 * w - 1, y + h - 1, colour)  # the elbows
    for row in range(4):
        band(sheet, FOREARMS, row, stripe if stripe and row % 2 else colour)
    face(sheet, FOREARMS.top(), colour)
    face(sheet, FOREARMS.bottom(), colour)
    fx, fy, _, _ = FOREARMS.front()
    for row in range(4):
        put(sheet, fx + 1, fy + row, cuff)
        put(sheet, fx + 6, fy + row, cuff)
    if hands:
        rect(sheet, fx + 2, fy, fx + 5, fy + 3, CLEAR)
        tx, ty, _, _ = FOREARMS.top()
        rect(sheet, tx + 2, ty + 2, tx + 5, ty + 3, CLEAR)
        bx, by, _, _ = FOREARMS.bottom()
        rect(sheet, bx + 2, by, bx + 5, by + 1, CLEAR)


def breton(sheet):
    """Navy and white hoops to the belt, the body under it alike, a red neckerchief knotted at the
    throat."""
    robe(sheet, range(11), WHITE)
    for row in range(1, 11, 2):
        band(sheet, JACKET, row, NAVY)
    for row in range(12):
        band(sheet, BODY, row, WHITE if row % 2 == 0 else NAVY)
    x, y, _, _ = JACKET.front()
    rect(sheet, x + 2, y, x + 5, y, RED)
    rect(sheet, x + 3, y + 1, x + 4, y + 2, RED)
    put(sheet, x + 4, y + 2, RED_DARK)
    put(sheet, x + 3, y + 3, RED_DARK)
    sleeves(sheet, WHITE, WHITE_SHADE, stripe=NAVY)


def oilskins(sheet):
    """A yellow oilskin coat buttoned to the throat, to the knee, over boots."""
    robe(sheet, range(16), OILSKIN)
    band(sheet, JACKET, 15, OILSKIN_DARK)
    for row in range(12):
        band(sheet, BODY, row, OILSKIN)
    x, y, _, _ = JACKET.front()
    for row in range(1, 15, 3):
        put(sheet, x + 4, y + row, OILSKIN_DARK)
    rect(sheet, x + 3, y, x + 3, y + 15, OILSKIN_DARK)
    sleeves(sheet, OILSKIN, OILSKIN_DARK)


def gansey(sheet):
    """A cream fisherman's jumper, cable-knit down the front, to the belt."""
    robe(sheet, range(11), WOOL)
    for row in range(12):
        band(sheet, BODY, row, WOOL)
    x, y, _, _ = JACKET.front()
    for row in range(11):
        put(sheet, x + 2, y + row, WOOL_DARK if row % 2 else WOOL)
        put(sheet, x + 5, y + row, WOOL_DARK if row % 2 else WOOL)
        put(sheet, x + (3 if row % 4 < 2 else 4), y + row, WOOL_DARK)
    band(sheet, JACKET, 0, WOOL_DARK)
    sleeves(sheet, WOOL, WOOL_DARK)


def reefer(sheet):
    """The captain's navy reefer jacket to the thigh, double-breasted with gold buttons, gold rings
    at the cuffs and white at the collar."""
    robe(sheet, range(14), NAVY)
    for row in range(12):
        band(sheet, BODY, row, NAVY)
    x, y, _, _ = JACKET.front()
    rect(sheet, x + 3, y, x + 4, y, WHITE)
    put(sheet, x + 2, y, NAVY_DARK)
    put(sheet, x + 5, y, NAVY_DARK)
    for row in (2, 5, 8):
        put(sheet, x + 2, y + row, GOLD)
        put(sheet, x + 5, y + row, GOLD)
    rect(sheet, x + 3, y + 1, x + 3, y + 13, NAVY_DARK)
    band(sheet, JACKET, 13, NAVY_DARK)
    sleeves(sheet, NAVY, GOLD)
    # Epaulettes on the shoulders.
    tx, ty, tw, th = UPPER_ARM.top()
    face(sheet, UPPER_ARM.top(), GOLD)
    rect(sheet, tx + 1, ty + 1, tx + tw - 2, ty + th - 2, GOLD_DARK)


def sea_coat(sheet):
    """The sea trader's long teal coat, edged in gold and open over the trader's own robe, a leather
    satchel strap across the chest. The hands stay the trader's own."""
    x, y, _, _ = JACKET.front()
    face(sheet, JACKET.top(), TEAL)
    for row in range(19):
        band(sheet, JACKET, row, TEAL)
        rect(sheet, x + 2, y + row, x + 5, y + row, CLEAR)
        put(sheet, x + 1, y + row, GOLD)
        put(sheet, x + 6, y + row, GOLD)
    band(sheet, JACKET, 18, GOLD)
    rect(sheet, x + 2, y + 18, x + 5, y + 18, CLEAR)
    for i in range(8):  # the satchel strap, right shoulder to left hip
        put(sheet, x + i, y + i, LEATHER_DARK if i in (0, 7) else LEATHER)
    bx, by, _, _ = JACKET.back()
    for i in range(8):
        put(sheet, bx + 7 - i, by + i, LEATHER)
    sleeves(sheet, TEAL, GOLD, hands=True)


# ---------------------------------------------------------------- the sheets

def sailor_stripes():
    sheet = blank()
    dixie_cup(sheet)
    breton(sheet)
    belt(sheet)
    trousers(sheet, NAVY, NAVY_DARK)
    clear_badge(sheet)
    return sheet


def sailor_oilskin():
    sheet = blank()
    sou_wester(sheet)
    oilskins(sheet)
    trousers(sheet, SLATE, SLATE_DARK)
    robe(sheet, range(13, 16), OILSKIN)  # the coat runs on over the trousers to the knee
    band(sheet, JACKET, 15, OILSKIN_DARK)
    x, y, _, _ = JACKET.front()
    rect(sheet, x + 3, y + 13, x + 3, y + 15, OILSKIN_DARK)
    clear_badge(sheet)
    return sheet


def sailor_knit():
    sheet = blank()
    watch_cap(sheet)
    gansey(sheet)
    belt(sheet, buckle=WHITE_SHADE)
    trousers(sheet, SLATE, SLATE_DARK)
    clear_badge(sheet)
    return sheet


def captain():
    sheet = blank()
    peaked_cap(sheet)
    reefer(sheet)
    trousers(sheet, NAVY, NAVY_DARK)
    robe(sheet, range(13, 14), NAVY_DARK)
    clear_badge(sheet)
    return sheet


def sea_trader():
    sheet = blank()
    wide_hat(sheet)
    sea_coat(sheet)
    return sheet


# ---------------------------------------------------------------- the ship's company, by trade
#
# A crew villager wears the clothes of the place it fills aboard, which is its profession put to sea:
# the armourer is the master-at-arms, the butcher the cook, and so on. Three of them are the sailors'
# clothes with the tools of the job added.

def front(box=None):
    """Where the robe's front starts: its x and y."""
    x, y, _, _ = (box or JACKET).front()
    return x, y


def shirt(sheet, colour, dark, rows=11):
    """A shirt to the belt, the body under it alike, and sleeves to the wrist."""
    robe(sheet, range(rows), colour)
    for row in range(12):
        band(sheet, BODY, row, colour)
    sleeves(sheet, colour, dark)


def coat(sheet, colour, dark, length, buttons=None, open_front=False, cuff=None):
    """A coat over everything to `length` rows down the robe, closed or open over what is under it."""
    x, y = front()
    face(sheet, JACKET.top(), colour)
    for row in range(length):
        band(sheet, JACKET, row, colour)
        if open_front:
            rect(sheet, x + 3, y + row, x + 4, y + row, dark if row < 1 else CLEAR)
    band(sheet, JACKET, length - 1, dark)
    for row in range(12):
        band(sheet, BODY, row, colour)
    if not open_front:
        rect(sheet, x + 3, y + 1, x + 3, y + length - 1, dark)
    if buttons:
        for row in range(2, min(length, 11), 3):
            put(sheet, x + (2 if open_front else 4), y + row, buttons)
            if open_front:
                put(sheet, x + 5, y + row, buttons)
    sleeves(sheet, colour, cuff or dark)


def apron(sheet, colour, dark, top, bottom, stains=()):
    """An apron down the front from `top` to `bottom`, its strings round the back at the belt."""
    x, y = front()
    rect(sheet, x + 1, y + top, x + 6, y + bottom, colour)
    rect(sheet, x + 1, y + bottom, x + 6, y + bottom, dark)
    band(sheet, JACKET, 11, dark)
    for dx, dy in stains:
        put(sheet, x + dx, y + dy, BLOOD)


def strap(sheet, colour, dark=None, back=True):
    """A strap from the right shoulder to the left hip, round the back the other way."""
    x, y = front()
    for i in range(8):
        put(sheet, x + i, y + i, dark if dark and i in (0, 7) else colour)
    if back:
        bx, by, _, _ = JACKET.back()
        for i in range(8):
            put(sheet, bx + 7 - i, by + i, colour)


def at_hip(sheet, pixels):
    """Something hung at the belt on the right side of the robe: (dx, dy, colour) from the belt's
    first row, on the side face."""
    x, y, _, _ = JACKET.strip()
    for dx, dy, colour in pixels:
        put(sheet, x + 1 + dx, y + 11 + dy, colour)


def flat_cap(sheet, colour, dark, peak=None):
    """A flat cloth cap with a short peak."""
    crown(sheet, colour, CAP_ROWS, dark)
    brim(sheet, peak or dark, peak or dark, 4.0, only_front=True)


def kerchief(sheet, colour, dark):
    """A cloth tied over the head, knotted at the back with the ends hanging."""
    crown(sheet, colour, CAP_ROWS, dark)
    bx, by, _, _ = HAT.back()
    rect(sheet, bx + 3, by + CAP_ROWS - 1, bx + 4, by + CAP_ROWS + 2, dark)


def morion(sheet):
    """The master-at-arms' steel helmet: a round crown with a comb, and a brim."""
    crown(sheet, STEEL, CAP_ROWS, STEEL_DARK)
    tx, ty, tw, th = HAT.top()
    rect(sheet, tx + 3, ty, tx + 4, ty + th - 1, STEEL_DARK)  # the comb, front to back
    brim(sheet, STEEL, STEEL_DARK, 5.0)


def toque(sheet):
    """The cook's white cap, puffed at the top."""
    crown(sheet, WHITE, CAP_ROWS, WHITE_SHADE)
    band(sheet, HAT, 1, WHITE_SHADE)


def tricorn(sheet):
    """The navigator's black cocked hat, gold-edged."""
    crown(sheet, BLACK, CAP_ROWS)
    brim(sheet, BLACK, GOLD_DARK, 6.0)


def skullcap(sheet, colour, dark):
    """A close cap to the brows, no brim."""
    crown(sheet, colour, CAP_ROWS, dark)


def broad_hat(sheet, colour, dark):
    """A broad hat whose brim fills the whole rim plate, wide enough to hide a farmer's straw hat
    under it."""
    crown(sheet, colour, CAP_ROWS, dark)
    band(sheet, HAT, CAP_ROWS - 2, dark)
    brim(sheet, colour, dark, 8.0)


def master_at_arms():
    """Armourer: a red coat with a steel breastplate over it, a steel helmet, a cutlass at the hip."""
    sheet = blank()
    morion(sheet)
    coat(sheet, COAT_RED, COAT_RED_DARK, 14, cuff=GOLD)
    x, y = front()
    rect(sheet, x + 1, y + 1, x + 6, y + 10, STEEL)
    rect(sheet, x + 1, y + 10, x + 6, y + 10, STEEL_DARK)
    rect(sheet, x + 3, y + 1, x + 4, y + 9, (196, 200, 206, 255))  # the ridge down the middle
    belt(sheet, buckle=STEEL)
    trousers(sheet, NAVY, NAVY_DARK)
    robe(sheet, range(13, 14), COAT_RED_DARK)
    at_hip(sheet, [(0, 1, STEEL_DARK), (0, 2, STEEL), (0, 3, STEEL), (0, 4, STEEL), (0, 5, STEEL_DARK), (1, 0, GOLD)])
    clear_badge(sheet)
    return sheet


def cook():
    """Butcher: the galley cook, in a white cap and a stained apron over a grey shirt, a cleaver at
    the belt."""
    sheet = blank()
    toque(sheet)
    shirt(sheet, SLATE, SLATE_DARK)
    belt(sheet, buckle=STEEL)
    trousers(sheet, CREAM_DARK, CANVAS_DARK)
    apron(sheet, WHITE, WHITE_SHADE, 2, 17, stains=((2, 6), (5, 9), (4, 13), (2, 15)))
    at_hip(sheet, [(0, 1, STEEL), (1, 1, STEEL), (0, 2, STEEL), (1, 2, STEEL_DARK), (0, 3, BROWN)])
    clear_badge(sheet)
    return sheet


def navigator():
    """Cartographer: a long blue coat with gold buttons and a black cocked hat; a brass spyglass on
    a strap. The monocle stays."""
    sheet = blank()
    tricorn(sheet)
    trousers(sheet, CREAM, CREAM_DARK)
    coat(sheet, NAVY, NAVY_DARK, 18, buttons=GOLD, open_front=True, cuff=GOLD)
    x, y = front()
    rect(sheet, x + 3, y + 1, x + 4, y + 10, WHITE)  # the waistcoat between the lapels
    put(sheet, x + 3, y + 4, GOLD)
    put(sheet, x + 3, y + 7, GOLD)
    strap(sheet, LEATHER, LEATHER_DARK)
    at_hip(sheet, [(0, -2, GOLD), (0, -1, GOLD_DARK), (0, 0, GOLD), (0, 1, GOLD), (0, 2, GOLD_DARK)])
    clear_badge(sheet)
    return sheet


def surgeon():
    """Cleric: the ship's surgeon, in black with a white apron and a purple sash, a black cap."""
    sheet = blank()
    skullcap(sheet, BLACK, SOOT)
    coat(sheet, BLACK, SOOT, 17, cuff=WHITE)
    apron(sheet, WHITE, WHITE_SHADE, 3, 16, stains=((5, 8), (2, 12)))
    strap(sheet, PURPLE, PURPLE_DARK)
    trousers(sheet, SOOT, SOOT_DARK)
    robe(sheet, range(13, 17), BLACK)
    apron(sheet, WHITE, WHITE_SHADE, 13, 16)
    clear_badge(sheet)
    return sheet


def steward():
    """Farmer: the steward, who keeps the ship's stores, in a green waistcoat over a cream shirt and a
    broad canvas hat; a sack of provisions on the back."""
    sheet = blank()
    broad_hat(sheet, STRAW, STRAW_DARK)
    shirt(sheet, CREAM, CREAM_DARK)
    x, y = front()
    for row in range(11):
        band(sheet, JACKET, row, GREEN)
        rect(sheet, x + 3, y + row, x + 4, y + row, CREAM if row < 3 else GREEN_DARK)
    for row in (4, 6, 8):
        put(sheet, x + 4, y + row, GOLD)
    belt(sheet)
    trousers(sheet, BROWN, BROWN_DARK)
    bx, by, _, _ = JACKET.back()
    rect(sheet, bx + 1, by + 1, bx + 6, by + 9, CANVAS)
    rect(sheet, bx + 1, by + 1, bx + 6, by + 1, CANVAS_DARK)
    put(sheet, bx + 3, by + 2, LEATHER)
    put(sheet, bx + 4, by + 2, LEATHER)
    clear_badge(sheet)
    return sheet


def lookout():
    """Fisherman: the lookout and the hand who fishes over the side, in oilskins and a sou'wester,
    a brass spyglass at the belt."""
    sheet = sailor_oilskin()
    at_hip(sheet, [(0, -2, GOLD), (0, -1, GOLD_DARK), (0, 0, GOLD), (0, 1, GOLD), (0, 2, GOLD_DARK)])
    return sheet


def topman():
    """Fletcher: the topman, who works the rigging aloft, in the striped shirt with a coil of rope
    over the shoulder and a red cloth tied over the head."""
    sheet = sailor_stripes()
    for x, y in [(x, y) for y in range(0, 18) for x in range(32, 64)]:
        put(sheet, x, y, CLEAR)  # off with the dixie cup
    for x, y in [(x, y) for y in range(47, 64) for x in range(30, 47)]:
        put(sheet, x, y, CLEAR)
    kerchief(sheet, RED, RED_DARK)
    strap(sheet, CANVAS, CANVAS_DARK)
    x, y = front()
    for i in range(1, 8, 2):
        put(sheet, x + i, y + i, CANVAS_DARK)  # the lay of the rope
    clear_badge(sheet)
    return sheet


def bosun():
    """Leatherworker: the boatswain, in a leather jerkin over a red shirt and a leather cap, the
    bosun's silver call on a chain at the chest."""
    sheet = blank()
    flat_cap(sheet, LEATHER, LEATHER_DARK)
    shirt(sheet, RED, RED_DARK)
    x, y = front()
    for row in range(12):
        band(sheet, JACKET, row, LEATHER)
        rect(sheet, x + 3, y + row, x + 4, y + row, RED if row < 2 else LEATHER_DARK)
    for i in range(4):
        put(sheet, x + 2 + (i % 2), y + 1 + i, STEEL)  # the chain
    rect(sheet, x + 3, y + 5, x + 4, y + 5, (220, 224, 230, 255))  # the call
    belt(sheet, buckle=STEEL)
    trousers(sheet, SLATE, SLATE_DARK)
    clear_badge(sheet)
    return sheet


def purser():
    """Librarian: the purser, who keeps the ship's books, in a dark waistcoat and white shirtsleeves,
    a gold watch chain, a black cap. The spectacles stay."""
    sheet = blank()
    flat_cap(sheet, BLACK, SOOT)
    shirt(sheet, WHITE, WHITE_SHADE)
    x, y = front()
    for row in range(11):
        band(sheet, JACKET, row, SOOT)
        rect(sheet, x + 3, y + row, x + 4, y + row, WHITE if row < 3 else SOOT_DARK)
    for i in range(4):
        put(sheet, x + 1 + i, y + 6 + (i % 2), GOLD)  # the watch chain
    trousers(sheet, BLACK, SOOT)
    robe(sheet, range(11, 13), SOOT_DARK)
    clear_badge(sheet)
    return sheet


def caulker():
    """Mason: the caulker, who drives oakum into the seams and pays them with pitch, in a tarred
    canvas smock and a grey knit cap, a mallet at the belt."""
    sheet = blank()
    skullcap(sheet, SLATE, SLATE_DARK)
    shirt(sheet, CANVAS, CANVAS_DARK, rows=15)
    band(sheet, JACKET, 14, CANVAS_DARK)
    x, y, w, _ = JACKET.strip()
    for i, (dx, dy) in enumerate([(3, 3), (10, 6), (17, 2), (22, 9), (5, 12), (13, 11), (26, 5), (19, 13)]):
        put(sheet, x + dx, y + dy, TAR)
        put(sheet, x + dx + 1, y + dy, TAR if i % 2 else CANVAS_DARK)
    trousers(sheet, SLATE, SLATE_DARK)
    robe(sheet, range(13, 15), CANVAS)
    band(sheet, JACKET, 14, CANVAS_DARK)
    at_hip(sheet, [(0, 3, BROWN), (0, 4, BROWN), (-1, 5, BROWN_DARK), (0, 5, BROWN_DARK), (1, 5, BROWN_DARK)])
    clear_badge(sheet)
    return sheet


def sailmaker():
    """Shepherd: the sailmaker, in the cream knit and watch cap, a canvas apron with a sailmaker's
    palm on the right hand and a needle stuck in the apron."""
    sheet = sailor_knit()
    apron(sheet, CANVAS, CANVAS_DARK, 6, 17)
    x, y = front()
    put(sheet, x + 5, y + 8, STEEL)
    put(sheet, x + 5, y + 9, STEEL)
    fx, fy = front(FOREARMS)
    rect(sheet, fx, fy, fx + 1, fy + 3, LEATHER)  # the palm
    clear_badge(sheet)
    return sheet


def carpenter():
    """Toolsmith: the ship's carpenter, in a leather apron over a cream shirt and a brown cap, a
    hammer at the belt."""
    sheet = blank()
    flat_cap(sheet, BROWN, BROWN_DARK)
    shirt(sheet, CREAM, CREAM_DARK)
    trousers(sheet, BROWN, BROWN_DARK)
    apron(sheet, LEATHER, LEATHER_DARK, 1, 17)
    x, y = front()
    rect(sheet, x + 2, y + 4, x + 5, y + 6, LEATHER_DARK)  # the pocket
    put(sheet, x + 3, y + 3, STEEL)
    put(sheet, x + 4, y + 3, BROWN)
    at_hip(sheet, [(0, 1, STEEL), (1, 1, STEEL_DARK), (0, 2, BROWN), (0, 3, BROWN), (0, 4, BROWN_DARK)])
    clear_badge(sheet)
    return sheet


def gunner():
    """Weaponsmith: the gunner, in a sooty black jacket and a red cloth over the head, a powder horn
    on a strap."""
    sheet = blank()
    kerchief(sheet, RED, RED_DARK)
    coat(sheet, SOOT, SOOT_DARK, 12, buttons=STEEL, cuff=RED)
    strap(sheet, LEATHER, LEATHER_DARK)
    belt(sheet, buckle=STEEL)
    trousers(sheet, SLATE, SLATE_DARK)
    at_hip(sheet, [(0, -3, CREAM), (0, -2, CREAM), (1, -2, CREAM_DARK), (1, -1, CREAM_DARK), (2, -1, BROWN)])
    clear_badge(sheet)
    return sheet


# By profession, as SeafarerClothes looks them up; the captain whatever their trade.
VILLAGER_SHEETS = {
    "captain": captain,
    "sailor": sailor_stripes,  # a hand whose trade has no clothes of its own: none, or another mod's
    "armorer": master_at_arms,
    "butcher": cook,
    "cartographer": navigator,
    "cleric": surgeon,
    "farmer": steward,
    "fisherman": lookout,
    "fletcher": topman,
    "leatherworker": bosun,
    "librarian": purser,
    "mason": caulker,
    "shepherd": sailmaker,
    "toolsmith": carpenter,
    "weaponsmith": gunner,
}
TRADER_SHEETS = {"sea_trader": sea_trader}


# ---------------------------------------------------------------- PNG

def write_png(path, pixels):
    height, width = len(pixels), len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def read_png(data):
    """Enough of a PNG reader for vanilla's entity textures: 8-bit RGBA or palette, not interlaced."""
    pos, idat, palette, trns = 8, b"", None, None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype = struct.unpack(">IIBB", body[:10])
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
    channels = {2: 3, 3: 1, 6: 4}[ctype]
    assert depth == 8 or ctype == 3, "only 8-bit textures, or palettes of fewer bits"
    stride = (width * channels * depth + 7) // 8
    raw, prev, rows, p = zlib.decompress(idat), bytearray(stride), [], 0
    for _ in range(height):
        filt, line = raw[p], bytearray(raw[p + 1:p + 1 + stride])
        p += 1 + stride
        for i in range(stride):
            a = line[i - channels] if i >= channels else 0
            b, c = prev[i], (prev[i - channels] if i >= channels else 0)
            if filt == 1:
                line[i] = (line[i] + a) & 0xFF
            elif filt == 2:
                line[i] = (line[i] + b) & 0xFF
            elif filt == 3:
                line[i] = (line[i] + ((a + b) >> 1)) & 0xFF
            elif filt == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 0xFF
        prev = line
        row = []
        for x in range(width):
            if ctype == 6:
                row.append(tuple(line[x * 4:x * 4 + 4]))
            elif ctype == 2:
                row.append(tuple(line[x * 3:x * 3 + 3]) + (255,))
            else:
                per = 8 // depth  # palette entries to a byte, the first in the high bits
                v = (line[x // per] >> (8 - depth * (x % per + 1))) & ((1 << depth) - 1)
                row.append(tuple(palette[v * 3:v * 3 + 3]) + ((trns[v] if trns and v < len(trns) else 255),))
        rows.append(row)
    return rows


# ---------------------------------------------------------------- previews: never shipped

def vanilla(name):
    jar = sys.argv[1] if len(sys.argv) > 1 else None
    if not jar:
        found = glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/*/minecraft-merged.jar"))
        if not found:
            sys.exit("no cached Minecraft jar found: build the mod once, or pass a jar path")
        jar = max(found, key=os.path.getmtime)
    with zipfile.ZipFile(jar) as z:
        return read_png(z.read("assets/minecraft/textures/entity/" + name))


def over(base, top):
    return [[t if t[3] else b for b, t in zip(brow, trow)] for brow, trow in zip(base, top)]


def crop(sheet, x, y, w, h):
    return [row[x:x + w] for row in sheet[y:y + h]]


def flip(pixels):
    return [list(reversed(row)) for row in pixels]


def paste(out, art, x0, y0):
    for y, row in enumerate(art):
        for x, px in enumerate(row):
            if px[3] and 0 <= y0 + y < len(out) and 0 <= x0 + x < len(out[0]):
                out[y0 + y][x0 + x] = px


def doll(sheet, side):
    """A flat paper doll of one side: shins, robe, crossed arms, head, hat and the brim's edge."""
    pick = (lambda b: b.front()) if side == "front" else (lambda b: b.back())
    out = [[CLEAR] * 20 for _ in range(36)]
    paste(out, crop(sheet, *pick(LEG)), 6, 24)
    paste(out, flip(crop(sheet, *pick(LEG))), 10, 24)
    paste(out, crop(sheet, *pick(BODY)), 6, 12)
    paste(out, crop(sheet, *pick(JACKET)), 6, 12)
    if side == "front":
        paste(out, crop(sheet, *pick(UPPER_ARM)), 2, 12)
        paste(out, flip(crop(sheet, *pick(UPPER_ARM))), 14, 12)
        paste(out, crop(sheet, *pick(FOREARMS)), 6, 17)
    paste(out, crop(sheet, *pick(HEAD)), 6, 2)
    paste(out, crop(sheet, *pick(HAT)), 6, 2)
    # The brim seen edge on: whichever columns of the plate carry any colour, as a line at the brow.
    rim = [sheet[48 + r][31 + c] for c in range(16) for r in range(16) if sheet[48 + r][31 + c][3]]
    if rim:
        cols = [c for c in range(16) if any(sheet[48 + r][31 + c][3] for r in range(16))]
        for c in cols:
            out[6][2 + c] = rim[0]
    return out


def scale(pixels, k):
    return [[px for px in row for _ in range(k)] for row in pixels for _ in range(k)]


def backdrop(pixels, colour=(64, 96, 128, 255)):
    return [[px if px[3] else colour for px in row] for row in pixels]


def preview(name, sheet, base):
    dressed = over(base, sheet)
    pair = [[CLEAR] * 44 for _ in range(36)]
    paste(pair, doll(dressed, "front"), 0, 0)
    paste(pair, doll(dressed, "back"), 24, 0)
    write_png(os.path.join(PREVIEW, name + "_front_back.png"), scale(backdrop(pair), 10))
    write_png(os.path.join(PREVIEW, name + "_sheet.png"), scale(backdrop(dressed), 8))
    return pair


def main():
    sheets = {name: draw() for name, draw in {**VILLAGER_SHEETS, **TRADER_SHEETS}.items()}
    for name, sheet in sheets.items():
        write_png(os.path.join(OUT, name + ".png"), sheet)
    if not PREVIEW:
        return
    def villager(profession):
        """A plains villager of a profession at the journeyman's iron badge, as vanilla draws it."""
        base = vanilla("villager/villager.png")
        for layer in ("villager/type/plains.png", "villager/profession/%s.png" % profession,
                      "villager/profession_level/iron.png"):
            base = over(base, vanilla(layer))
        return base
    trader = vanilla("wandering_trader/wandering_trader.png")
    pairs = [preview("vanilla_trader", blank(), trader)]
    # Each in the clothes of its own trade, so a profession's hat or robe showing past them shows
    # here; the captain over a cartographer, the trade a captain most often has.
    pairs += [preview(n, sheets[n], villager({"captain": "cartographer", "sailor": "nitwit"}.get(n, n)))
              for n in VILLAGER_SHEETS]
    pairs += [preview(n, sheets[n], trader) for n in TRADER_SHEETS]
    row = [[CLEAR] * (48 * len(pairs)) for _ in range(36)]
    for i, pair in enumerate(pairs):
        paste(row, pair, 48 * i + 2, 0)
    write_png(os.path.join(PREVIEW, "all_crew.png"), scale(backdrop(row), 6))


if __name__ == "__main__":
    main()
