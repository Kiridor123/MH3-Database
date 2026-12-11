#!/usr/bin/env python3
"""
Monster Hunter Tri (RMHP08 PAL) Complete Offline Database Extractor.

Reads raw official game assets from Assets/DATA and builds a richly indexed
SQLite 3 database (mh3.db) containing:
  - Items (names & descriptions in ES + EN, rarity, prices, carry limit, icons)
  - Monsters (large & small, ecology notes, base HP, full hitzone tables)
  - Monster Drops (Low & High Rank: Carves, Tail Carves, Captures, Part Breaks,
    Shiny Drops, Moga Woods / Intruder Bonus) with exact percentages
  - Weapons (GS, SnS, Hammer, Lance, LS, SA) with Sharpness & Sharpness+1 bars,
    true & display attack, element/status (including Awaken), affinity, slots,
    phials, forging materials, and full upgrade trees
  - Bowgun Parts (Frame, Barrel, Stock) with stats & forging materials
  - Armor (Head, Chest, Arms, Waist, Legs) with defense, resistances, slots,
    skill points, hunter type, and forging materials
  - Skill Trees & Active Skills with exact activation thresholds and descriptions
  - Decorations with slots, skill points, and forging materials
  - Combinations with exact success rates & output quantities
  - Locations & Gathering Spots (Low Rank, High Rank, Free Hunt) by visual Area #
    with exact item drop percentages
  - Quests (Village, City/Online, Arena) with objectives, subquests, zenny, time,
    monsters, and Main A/B + Sub A/B reward tables with exact percentages
"""

import json
import os
import sqlite3
import struct
import sys

DATA_ROOT = "/var/mnt/juegos_sdb2/mh3-work/Assets/DATA"
OUT_DB = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "app", "src", "main", "assets", "mh3.db",
)

# ---------------------------------------------------------------------------
# Binary Helpers
# ---------------------------------------------------------------------------

def parse_momo(path):
    with open(path, "rb") as f:
        d = f.read()
    magic, cnt = struct.unpack(">4sI", d[:8])
    assert magic in (b"OMOM", b"MOMO"), f"Unexpected magic {magic} in {path}"
    out = []
    for i in range(cnt):
        off, sz = struct.unpack(">II", d[8 + i * 8 : 16 + i * 8])
        out.append(d[off : off + sz])
    return out


def read_str_subtable(raw, idx):
    off, cnt = struct.unpack(">II", raw[idx * 8 : idx * 8 + 8])
    out = []
    for k in range(cnt):
        so = struct.unpack(">I", raw[off + k * 4 : off + k * 4 + 4])[0]
        end = raw.find(b"\x00", so)
        out.append(raw[so:end].decode("utf-8", "replace") if end >= 0 else "")
    return out


def clean_text(s):
    return s.replace("\r", "").strip()


class DolFile:
    def __init__(self, path):
        with open(path, "rb") as f:
            self.data = f.read()
        text_off = struct.unpack(">7I", self.data[0x00:0x1C])
        data_off = struct.unpack(">11I", self.data[0x1C:0x48])
        text_addr = struct.unpack(">7I", self.data[0x48:0x64])
        data_addr = struct.unpack(">11I", self.data[0x64:0x90])
        text_sz = struct.unpack(">7I", self.data[0x90:0xAC])
        data_sz = struct.unpack(">11I", self.data[0xAC:0xD8])
        self.secs = []
        for i in range(7):
            if text_sz[i]:
                self.secs.append((text_off[i], text_addr[i], text_sz[i]))
        for i in range(11):
            if data_sz[i]:
                self.secs.append((data_off[i], data_addr[i], data_sz[i]))

    def v2f(self, va):
        for o, a, sz in self.secs:
            if a <= va < a + sz:
                return o + (va - a)
        return None


class RsoFile:
    def __init__(self, path):
        with open(path, "rb") as f:
            self.data = f.read()
        num_sec, sec_off = struct.unpack(">II", self.data[0x08:0x10])
        self.secs = [
            struct.unpack(">II", self.data[sec_off + i * 8 : sec_off + i * 8 + 8])
            for i in range(num_sec)
        ]
        exp_off, exp_sz, exp_str = struct.unpack(">3I", self.data[0x40:0x4C])
        self.syms = {}
        for i in range(exp_sz // 16):
            so, val, sec, _ = struct.unpack(">4I", self.data[exp_off + i * 16 : exp_off + i * 16 + 16])
            end = self.data.find(b"\x00", exp_str + so)
            nm = self.data[exp_str + so : end].decode("ascii", "replace")
            fo = (self.secs[sec][0] + val) if sec < len(self.secs) else 0
            self.syms[nm] = (sec, val, fo)
        rel_off, rel_sz = struct.unpack(">II", self.data[0x30:0x38])
        self.relocs = {}
        for i in range(0, rel_sz, 12):
            r_off, r_info, r_add = struct.unpack(">III", self.data[rel_off + i : rel_off + i + 12])
            sec = r_info >> 8
            if (r_info & 0xFF) == 1:
                self.relocs[r_off] = (self.secs[sec][0] + r_add) if sec < len(self.secs) else 0

    def sym_fo(self, name):
        return self.syms[name][2]

    def ptr_at(self, file_off):
        return self.relocs.get(file_off, 0)


# ---------------------------------------------------------------------------
# Game Metadata Constants (Verified from MH3 RMHP08)
# ---------------------------------------------------------------------------

LARGE_MONSTER_IDS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 14, 15, 16, 18, 19, 20, 24, 25}

MONSTER_CATEGORIES = {
    1: ("Wyvern Volador", "Flying Wyvern"),
    2: ("Wyvern Volador", "Flying Wyvern"),
    3: ("Wyvern Pájaro", "Bird Wyvern"),
    4: ("Wyvern Volador", "Flying Wyvern"),
    5: ("Wyvern Volador", "Flying Wyvern"),
    6: ("Wyvern Volador", "Flying Wyvern"),
    7: ("Wyvern Bruto", "Brute Wyvern"),
    8: ("Wyvern Bruto", "Brute Wyvern"),
    9: ("Wyvern Bruto", "Brute Wyvern"),
    10: ("Wyvern Pájaro", "Bird Wyvern"),
    11: ("Wyvern Pájaro", "Bird Wyvern"),
    12: ("Wyvern Pájaro", "Bird Wyvern"),
    13: ("Wyvern Pájaro", "Bird Wyvern"),
    14: ("Wyvern Pájaro", "Bird Wyvern"),
    15: ("Leviatán", "Leviathan"),
    16: ("Leviatán", "Leviathan"),
    17: ("Leviatán", "Leviathan"),
    18: ("Leviatán", "Leviathan"),
    19: ("Leviatán", "Leviathan"),
    20: ("Dragón Anciano", "Elder Dragon"),
    21: ("Leviatán", "Leviathan"),
    22: ("Piscine", "Piscine"),
    23: ("Herbívoro", "Herbivore"),
    24: ("Dragón Anciano", "Elder Dragon"),
    25: ("Dragón Anciano", "Elder Dragon"),
    26: ("Neopteron / Cría", "Small Monster"),
    27: ("Herbívoro", "Herbivore"),
    28: ("Herbívoro", "Herbivore"),
    29: ("Herbívoro", "Herbivore"),
    30: ("Lynian", "Lynian"),
    31: ("Lynian", "Lynian"),
    32: ("Pez", "Fish"),
    33: ("Neopteron", "Neopteron"),
    34: ("Herbívoro", "Herbivore"),
    36: ("Neopteron", "Neopteron"),
}

# Verified hitzone part names per large monster (row order in emNNN_tune_data+0x10)
MONSTER_PART_NAMES = {
    1: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Espalda", "Back"), ("Vientre", "Belly"), ("Cola", "Tail"), ("Alas", "Wings"), ("Patas", "Legs")],
    2: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Espalda", "Back"), ("Vientre", "Belly"), ("Cola", "Tail"), ("Alas", "Wings"), ("Patas", "Legs")],
    3: [("Cabeza", "Head"), ("Cuello/Buche", "Neck/Sac"), ("Cuerpo", "Body"), ("Alas", "Wings"), ("Cola", "Tail"), ("Patas", "Legs")],
    4: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Espalda", "Back"), ("Vientre", "Belly"), ("Cola", "Tail"), ("Alas", "Wings"), ("Patas", "Legs"), ("Cabeza (Furia)", "Head (Rage)"), ("Cola (Furia)", "Tail (Rage)")],
    5: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Cuerpo", "Body"), ("Alas/Púas", "Wings/Spikes"), ("Patas tras.", "Hind Legs"), ("Cola", "Tail")],
    6: [("Cuernos/Cabeza", "Horns/Head"), ("Cuello", "Neck"), ("Espalda", "Back"), ("Vientre", "Belly"), ("Cola", "Tail"), ("Punta cola", "Tail Tip"), ("Alas", "Wings"), ("Patas", "Legs")],
    7: [("Cabeza", "Head"), ("Cuello/Pecho", "Neck/Chest"), ("Cuerpo", "Body"), ("Vientre", "Belly"), ("Patas", "Legs"), ("Cola", "Tail"), ("Pecho (Furia)", "Chest (Rage)"), ("Cabeza (Furia)", "Head (Rage)")],
    8: [("Cabeza", "Head"), ("Cuello/Torso", "Torso"), ("Brazos", "Forelegs"), ("Patas", "Legs"), ("Cola", "Tail"), ("Cabeza (Barro)", "Head (Mud)"), ("Torso (Barro)", "Torso (Mud)"), ("Brazos (Barro)", "Forelegs (Mud)"), ("Patas (Barro)", "Legs (Mud)"), ("Cola (Barro)", "Tail (Mud)")],
    9: [("Mandíbula", "Jaw"), ("Mandíb. rota", "Broken Jaw"), ("Cuello", "Neck"), ("Vientre", "Belly"), ("Espalda", "Back"), ("Patas", "Legs"), ("Cola", "Tail")],
    12: [("Cabeza/Cuerpo", "Head/Body"), ("Cola", "Tail")],
    14: [("Cabeza/Cuerpo", "Head/Body"), ("Cola", "Tail")],
    15: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Pecho", "Chest"), ("Espalda/Cryst.", "Back/Shellshocker"), ("Patas del.", "Forelegs"), ("Patas tras.", "Hind Legs"), ("Cola", "Tail")],
    16: [("Cabeza", "Head"), ("Melena/Esponja", "Mane/Sponge"), ("Cuerpo", "Body"), ("Patas del.", "Forelegs"), ("Patas tras.", "Hind Legs"), ("Cola", "Tail")],
    18: [("Cabeza", "Head"), ("Farol", "Lantern"), ("Espalda", "Back"), ("Vientre", "Belly"), ("Aletas/Patas", "Fins/Legs"), ("Cola", "Tail")],
    19: [("Cabeza/Pico", "Head/Beak"), ("Cuello/Pecho", "Neck/Chest"), ("Espalda/Aleta", "Back/Fin"), ("Patas", "Legs"), ("Cola", "Tail"), ("Cabeza (Lava)", "Head (Molten)"), ("Pecho (Lava)", "Chest (Molten)"), ("Espalda (Lava)", "Back (Molten)"), ("Patas (Lava)", "Legs (Molten)"), ("Cola (Lava)", "Tail (Molten)")],
    20: [("Cuernos", "Horns"), ("Cabeza", "Head"), ("Barba", "Beard"), ("Torso", "Torso"), ("Espalda", "Back"), ("Cola", "Tail")],
    24: [("Cabeza", "Head"), ("Cuello", "Neck"), ("Pecho", "Chest"), ("Espalda", "Back"), ("Alas", "Wings"), ("Patas del.", "Forelegs"), ("Patas tras.", "Hind Legs"), ("Cola", "Tail"), ("Cabeza (Vuelo)", "Head (Air/Ice)"), ("Cuello (Vuelo)", "Neck (Air/Ice)"), ("Pecho (Vuelo)", "Chest (Air/Ice)"), ("Patas del. (Vuelo)", "Forelegs (Air/Ice)")],
    25: [("Colmillos", "Tusks"), ("Boca", "Mouth"), ("Cabeza", "Head"), ("Brazos", "Arms"), ("Cuerpo", "Body"), ("Aleta/Espalda", "Fin/Back"), ("Grieta 1", "Spine Crack 1"), ("Grieta 2", "Spine Crack 2")],
}

# Verified breakable part labels keyed directly by 1-based rem_idx in em_bui_rem_{l,h}_1
BREAK_REM_NAMES = {
    1:  ("Cabeza", "Head"),                                # Rathian
    2:  ("Alas", "Wings"),                                 # Rathian
    3:  ("Cabeza", "Head"),                                # Rathalos
    4:  ("Alas", "Wings"),                                 # Rathalos
    5:  ("Pico", "Beak"),                                  # Qurupeco
    6:  ("Piedras pedernal (Alas)", "Flintstones (Wings)"),# Qurupeco
    7:  ("Vientre", "Belly"),                              # Gigginox
    8:  ("Cabeza / Cola", "Head / Tail"),                  # Gigginox
    9:  ("Colmillos", "Tusks"),                            # Barioth
    10: ("Alas / Púas", "Wing Spikes"),                    # Barioth
    11: ("Cuernos", "Horns"),                              # Diablos
    12: ("Cabeza / Mandíbula", "Head / Jaw"),              # Deviljho
    13: ("Brazos / Garras", "Forelegs / Claws"),           # Barroth
    14: ("Mandíbula", "Jaw"),                              # Uragaan
    15: ("Espalda / Lomo", "Back"),                        # Uragaan
    16: ("Gorguera (Cabeza)", "Frill (Head)"),             # Great Jaggi
    17: ("Cresta (Cabeza)", "Crest (Head)"),               # Great Baggi
    18: ("Cuernos (Cabeza)", "Horns (Head)"),              # Lagiacrus
    19: ("Pecho", "Chest"),                                # Lagiacrus
    20: ("Espalda (Electrocristales)", "Back (Shellshocker)"), # Lagiacrus
    21: ("Garras (Patas del.)", "Claws (Forelegs)"),       # Lagiacrus
    22: ("Cresta (Cabeza)", "Crest (Head)"),               # Royal Ludroth
    23: ("Esponja / Melena", "Spongy Mane"),               # Royal Ludroth
    24: ("Farol (Cabeza)", "Lantern (Head)"),              # Gobul
    25: ("Pico", "Beak"),                                  # Agnaktor
    26: ("Garras (Patas)", "Claws (Legs)"),                # Agnaktor
    27: ("Pecho", "Chest"),                                # Agnaktor
    28: ("Aleta dorsal (Espalda)", "Back Fin"),            # Agnaktor
    29: ("Barba", "Beard"),                                # Ceadeus
    30: ("Espalda", "Back"),                               # Ceadeus
    31: ("Cola", "Tail"),                                  # Ceadeus
    32: ("Cuernos", "Horns"),                              # Alatreon
    33: ("Alas", "Wings"),                                 # Alatreon
    34: ("Garras", "Claws"),                               # Alatreon
    35: ("Colmillos", "Tusks"),                            # Jhen Mohran
    36: ("Espalda / Grietas", "Back / Spine Cracks"),      # Jhen Mohran
    37: ("Brazos", "Arms (Braces)"),                       # Jhen Mohran
}

# Verified extra special carve/mining tables in em_data.rso (carve_lr/hr pointer tables)
EXTRA_SPECIAL_CARVES = {
    8:  [(0x92, "tail", "Despiece corona rota (×1)", "Broken Crown Carve (×1)")],
    25: [
        (0xD0, "carve", "Minería en espalda", "Back Mining"),
        (0xD1, "tail", "Despiece boca (×2)", "Mouth Carve (×2)"),
    ],
}

# Map ID -> (Name ES, Name EN, game area_idx -> visual minimap Area #)
MAP_INFO = {
    1: ("Isla Desierta / Bosque de Moga", "Deserted Island / Moga Woods", [0, 1, 3, 2, 7, 5, 9, 11, 12, 6, 8, 4, 10]),
    2: ("Llanos Arenosos", "Sandy Plains", [0, 1, 2, 3, 4, 5, 8, 9, 10, 7, 11, 6]),
    3: ("Bosque Inundado", "Flooded Forest", [0, 1, 3, 4, 5, 2, 8, 7, 6, 9, 10]),
    4: ("Tundra", "Tundra", [0, 1, 3, 2, 5, 7, 4, 6, -1, -1]),
    5: ("Volcán", "Volcano", [0, 2, 1, 3, 5, 6, 4, 7, 8, 10, 9]),
    6: ("Gran Desierto", "Great Desert", [0, 1, 2]),
    7: ("Ruina Submarina", "Underwater Ruin", [0, 1, 2, 3]),
    9: ("Arena de Tierra", "Land Arena", [0, 1]),
    10: ("Arena Acuática", "Water Arena", [0, 1]),
    11: ("Tierra Sagrada", "Sacred Land", [0, 1]),
}

WEAPON_TYPES = [
    # (type_id, es, en, com_sym, str_chunk, str_sub, desc_sub, sei_sym, kakou_sym, display_mult, sharp_idx)
    (0, "Gran Espada", "Great Sword", "lsword_data", 1, 0, 6, "buki_sei_tbl00", "kakou_tbl00", 4.8, 0),
    (1, "Espada y Escudo", "Sword & Shield", "sword_data", 1, 1, 7, "buki_sei_tbl01", "kakou_tbl01", 1.4, 1),
    (2, "Martillo", "Hammer", "hammer_data", 1, 2, 8, "buki_sei_tbl02", "kakou_tbl02", 5.2, 2),
    (3, "Lanza", "Lance", "lance_data", 1, 5, 11, "buki_sei_tbl03", "kakou_tbl03", 2.3, 3),
    (4, "Espada Larga", "Long Sword", "lsword2_data", 1, 3, 9, "buki_sei_tbl07", "kakou_tbl07", 3.3, 7),
    (5, "Hacha Espada", "Switch Axe", "axe_data", 1, 4, 10, "buki_sei_tbl08", "kakou_tbl08", 5.4, 8),
    (6, "Ballesta: Cuerpo", "Bowgun: Frame", "frame_data", 2, 0, 3, "buki_sei_tbl04", None, 1.0, -1),
    (7, "Ballesta: Cañón", "Bowgun: Barrel", "barrel_data", 2, 2, 5, "buki_sei_tbl05", None, 1.0, -1),
    (8, "Ballesta: Culata", "Bowgun: Stock", "stock_data", 2, 1, 4, "buki_sei_tbl06", None, 1.0, -1),
]

ARMOR_SLOTS = [
    # (slot_id, es, en, com_armor_idx, str_sub, desc_sub, sei_sym, count)
    (0, "Cabeza", "Head", 4, 4, 10, "Helm_sei_tbl", 141),
    (1, "Pecho", "Chest", 0, 0, 6, "Body_sei_tbl", 131),
    (2, "Brazos", "Arms", 1, 1, 7, "Arm_sei_tbl", 125),
    (3, "Cintura", "Waist", 2, 2, 8, "Waist_sei_tbl", 126),
    (4, "Piernas", "Legs", 3, 3, 9, "Leg_sei_tbl", 125),
]

COMBO_RATE_TIERS = {0: 95, 1: 90, 2: 75, 3: 65, 4: 55, 5: 100}
COMBO_QTY_MODES = {
    0: (1, 1),
    1: (1, 2),
    2: (1, 3),
    3: (2, 4),
    4: (1, 4),
}

# Spot type byte (+48 in _f_pop.dat / kind in rd_pick_tbl)
def spot_type_label(kind_byte, has_ore=False, has_bug=False, has_bone=False, has_fish=False):
    if has_ore or kind_byte in (0x08, 0x09, 0x12):
        return ("Minería", "Mining")
    if has_bug or kind_byte in (0x0C, 0x10):
        return ("Bichos", "Bug Catching")
    if has_fish or kind_byte == 0x11:
        return ("Pesca", "Fishing")
    if has_bone:
        return ("Huesos", "Bonepile")
    if kind_byte == 0x02:
        return ("Recolección", "Gathering")
    if kind_byte == 0x00:
        return ("Plantas / Setas", "Plants / Mushrooms")
    return ("Recolección", "Gathering")


# ---------------------------------------------------------------------------
# Database Schema
# ---------------------------------------------------------------------------

SCHEMA_SQL = """
PRAGMA journal_mode = OFF;
PRAGMA synchronous = OFF;

CREATE TABLE meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE items (
    id INTEGER PRIMARY KEY,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL,
    rarity INTEGER NOT NULL,
    carry_max INTEGER NOT NULL,
    buy_price INTEGER NOT NULL,
    sell_price INTEGER NOT NULL,
    icon_id INTEGER NOT NULL,
    icon_color INTEGER NOT NULL,
    item_type INTEGER NOT NULL,
    deco_id INTEGER NOT NULL
);

CREATE TABLE monsters (
    id INTEGER PRIMARY KEY,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL,
    is_large INTEGER NOT NULL,
    base_hp INTEGER NOT NULL,
    category_es TEXT NOT NULL,
    category_en TEXT NOT NULL
);

CREATE TABLE monster_hitzones (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    monster_id INTEGER NOT NULL,
    part_idx INTEGER NOT NULL,
    part_name_es TEXT NOT NULL,
    part_name_en TEXT NOT NULL,
    cut INTEGER NOT NULL,
    impact INTEGER NOT NULL,
    shot INTEGER NOT NULL,
    fire INTEGER NOT NULL,
    water INTEGER NOT NULL,
    ice INTEGER NOT NULL,
    thunder INTEGER NOT NULL,
    dragon INTEGER NOT NULL,
    ko INTEGER NOT NULL
);

CREATE TABLE monster_drops (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    monster_id INTEGER NOT NULL,
    rank TEXT NOT NULL,
    method TEXT NOT NULL,
    method_detail_es TEXT NOT NULL,
    method_detail_en TEXT NOT NULL,
    item_id INTEGER NOT NULL,
    qty INTEGER NOT NULL,
    pct INTEGER NOT NULL
);

CREATE TABLE weapons (
    uid INTEGER PRIMARY KEY AUTOINCREMENT,
    weapon_type INTEGER NOT NULL,
    weapon_id INTEGER NOT NULL,
    type_name_es TEXT NOT NULL,
    type_name_en TEXT NOT NULL,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL,
    rarity INTEGER NOT NULL,
    price INTEGER NOT NULL,
    raw_attack INTEGER NOT NULL,
    display_attack INTEGER NOT NULL,
    affinity INTEGER NOT NULL,
    defense INTEGER NOT NULL,
    slots INTEGER NOT NULL,
    elem_type INTEGER NOT NULL,
    elem_val INTEGER NOT NULL,
    elem_awaken INTEGER NOT NULL,
    status_type INTEGER NOT NULL,
    status_val INTEGER NOT NULL,
    status_awaken INTEGER NOT NULL,
    phial_type INTEGER NOT NULL,
    sharp_base TEXT NOT NULL,
    sharp_plus1 TEXT NOT NULL,
    bg_weight INTEGER NOT NULL,
    bg_extra TEXT NOT NULL,
    is_createable INTEGER NOT NULL,
    UNIQUE(weapon_type, weapon_id)
);

CREATE TABLE weapon_materials (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    weapon_type INTEGER NOT NULL,
    weapon_id INTEGER NOT NULL,
    mode TEXT NOT NULL,
    parent_weapon_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    qty INTEGER NOT NULL
);

CREATE TABLE weapon_upgrades (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    weapon_type INTEGER NOT NULL,
    from_weapon_id INTEGER NOT NULL,
    to_weapon_id INTEGER NOT NULL
);

CREATE TABLE armor (
    uid INTEGER PRIMARY KEY AUTOINCREMENT,
    slot INTEGER NOT NULL,
    armor_id INTEGER NOT NULL,
    slot_name_es TEXT NOT NULL,
    slot_name_en TEXT NOT NULL,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL,
    rarity INTEGER NOT NULL,
    price INTEGER NOT NULL,
    def_base INTEGER NOT NULL,
    def_max INTEGER NOT NULL,
    slots INTEGER NOT NULL,
    res_fire INTEGER NOT NULL,
    res_water INTEGER NOT NULL,
    res_ice INTEGER NOT NULL,
    res_thunder INTEGER NOT NULL,
    res_dragon INTEGER NOT NULL,
    hunter_type INTEGER NOT NULL,
    gender INTEGER NOT NULL,
    UNIQUE(slot, armor_id)
);

CREATE TABLE armor_skills (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    slot INTEGER NOT NULL,
    armor_id INTEGER NOT NULL,
    skill_tree_id INTEGER NOT NULL,
    points INTEGER NOT NULL
);

CREATE TABLE armor_materials (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    slot INTEGER NOT NULL,
    armor_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    qty INTEGER NOT NULL
);

CREATE TABLE skill_trees (
    id INTEGER PRIMARY KEY,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL
);

CREATE TABLE skills (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    active_skill_id INTEGER NOT NULL,
    skill_tree_id INTEGER NOT NULL,
    threshold INTEGER NOT NULL,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL
);

CREATE TABLE decorations (
    id INTEGER PRIMARY KEY,
    item_id INTEGER NOT NULL,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    slots INTEGER NOT NULL,
    skill1_id INTEGER NOT NULL,
    skill1_pts INTEGER NOT NULL,
    skill2_id INTEGER NOT NULL,
    skill2_pts INTEGER NOT NULL,
    price INTEGER NOT NULL
);

CREATE TABLE decoration_materials (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    deco_id INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    qty INTEGER NOT NULL
);

CREATE TABLE combinations (
    id INTEGER PRIMARY KEY,
    sort_order INTEGER NOT NULL,
    mat1_id INTEGER NOT NULL,
    mat2_id INTEGER NOT NULL,
    result_id INTEGER NOT NULL,
    pct INTEGER NOT NULL,
    min_qty INTEGER NOT NULL,
    max_qty INTEGER NOT NULL
);

CREATE TABLE locations (
    id INTEGER PRIMARY KEY,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL
);

CREATE TABLE gathering (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    location_id INTEGER NOT NULL,
    area_num INTEGER NOT NULL,
    rank TEXT NOT NULL,
    spot_type_es TEXT NOT NULL,
    spot_type_en TEXT NOT NULL,
    is_random INTEGER NOT NULL,
    item_id INTEGER NOT NULL,
    pct INTEGER NOT NULL,
    min_uses INTEGER NOT NULL,
    max_uses INTEGER NOT NULL
);

CREATE TABLE quests (
    uid INTEGER PRIMARY KEY AUTOINCREMENT,
    quest_id INTEGER NOT NULL,
    hub TEXT NOT NULL,
    stars INTEGER NOT NULL,
    name_es TEXT NOT NULL,
    name_en TEXT NOT NULL,
    goal_es TEXT NOT NULL,
    goal_en TEXT NOT NULL,
    sub_a_es TEXT NOT NULL,
    sub_a_en TEXT NOT NULL,
    sub_b_es TEXT NOT NULL,
    sub_b_en TEXT NOT NULL,
    client_es TEXT NOT NULL,
    client_en TEXT NOT NULL,
    desc_es TEXT NOT NULL,
    desc_en TEXT NOT NULL,
    location_id INTEGER NOT NULL,
    time_limit INTEGER NOT NULL,
    fee INTEGER NOT NULL,
    reward_zenny INTEGER NOT NULL,
    sub_a_zenny INTEGER NOT NULL,
    sub_b_zenny INTEGER NOT NULL,
    hrp INTEGER NOT NULL
);

CREATE TABLE quest_monsters (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    quest_uid INTEGER NOT NULL,
    monster_id INTEGER NOT NULL,
    is_large INTEGER NOT NULL
);

CREATE TABLE quest_rewards (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    quest_uid INTEGER NOT NULL,
    row_type TEXT NOT NULL,
    item_id INTEGER NOT NULL,
    qty INTEGER NOT NULL,
    pct INTEGER NOT NULL
);
"""

INDEX_SQL = """
CREATE INDEX idx_items_es ON items(name_es);
CREATE INDEX idx_items_en ON items(name_en);
CREATE INDEX idx_mdrops_mon ON monster_drops(monster_id);
CREATE INDEX idx_mdrops_item ON monster_drops(item_id);
CREATE INDEX idx_mhz_mon ON monster_hitzones(monster_id);
CREATE INDEX idx_weap_type ON weapons(weapon_type);
CREATE INDEX idx_wmat_weap ON weapon_materials(weapon_type, weapon_id);
CREATE INDEX idx_wmat_item ON weapon_materials(item_id);
CREATE INDEX idx_wupg_from ON weapon_upgrades(weapon_type, from_weapon_id);
CREATE INDEX idx_wupg_to ON weapon_upgrades(weapon_type, to_weapon_id);
CREATE INDEX idx_armor_slot ON armor(slot);
CREATE INDEX idx_askill_armor ON armor_skills(slot, armor_id);
CREATE INDEX idx_askill_tree ON armor_skills(skill_tree_id);
CREATE INDEX idx_amat_armor ON armor_materials(slot, armor_id);
CREATE INDEX idx_amat_item ON armor_materials(item_id);
CREATE INDEX idx_skills_tree ON skills(skill_tree_id);
CREATE INDEX idx_deco_s1 ON decorations(skill1_id);
CREATE INDEX idx_deco_s2 ON decorations(skill2_id);
CREATE INDEX idx_dmat_deco ON decoration_materials(deco_id);
CREATE INDEX idx_dmat_item ON decoration_materials(item_id);
CREATE INDEX idx_combo_res ON combinations(result_id);
CREATE INDEX idx_combo_m1 ON combinations(mat1_id);
CREATE INDEX idx_combo_m2 ON combinations(mat2_id);
CREATE INDEX idx_gather_loc ON gathering(location_id, rank, area_num);
CREATE INDEX idx_gather_item ON gathering(item_id);
CREATE INDEX idx_quests_hub ON quests(hub, stars);
CREATE INDEX idx_qmon_quest ON quest_monsters(quest_uid);
CREATE INDEX idx_qmon_mon ON quest_monsters(monster_id);
CREATE INDEX idx_qrew_quest ON quest_rewards(quest_uid);
CREATE INDEX idx_qrew_item ON quest_rewards(item_id);
"""


# ---------------------------------------------------------------------------
# Main Extraction
# ---------------------------------------------------------------------------

def is_dummy_name(es, en):
    for s in (es, en):
        if not s or "ダミー" in s or "dummy" in s.lower() or s == "------" or s == "NO_DATA":
            return True
    return False


def decode_sharpness_segments(cum_row, cap):
    """Convert cumulative sharpness thresholds (7 x s16) capped at `cap` into [red, orange, yellow, green, blue, white] widths."""
    segs = []
    prev = 0
    for c in cum_row[:6]:
        hi = min(c, cap)
        w = max(0, hi - prev)
        segs.append(w)
        prev = max(prev, hi)
    return segs


def main():
    os.makedirs(os.path.dirname(OUT_DB), exist_ok=True)
    if os.path.exists(OUT_DB):
        os.remove(OUT_DB)

    dol = DolFile(f"{DATA_ROOT}/sys/main.dol")
    com = RsoFile(f"{DATA_ROOT}/files/01/com_data.rso")
    lob = RsoFile(f"{DATA_ROOT}/files/01/lobby_data.rso")
    em = RsoFile(f"{DATA_ROOT}/files/01/em_data.rso")
    qd = RsoFile(f"{DATA_ROOT}/files/01/quest_data.rso")

    d0_es = parse_momo(f"{DATA_ROOT}/files/00/data00_spa.bin")
    d0_en = parse_momo(f"{DATA_ROOT}/files/00/data00_eng.bin")

    items_es = read_str_subtable(d0_es[0], 0)
    items_en = read_str_subtable(d0_en[0], 0)
    items_desc_es = read_str_subtable(d0_es[0], 1)
    items_desc_en = read_str_subtable(d0_en[0], 1)

    act_skills_es = read_str_subtable(d0_es[4], 2)
    act_skills_en = read_str_subtable(d0_en[4], 2)
    act_desc_es = read_str_subtable(d0_es[4], 394)
    act_desc_en = read_str_subtable(d0_en[4], 394)

    sk_trees_es = read_str_subtable(d0_es[4], 3)
    sk_trees_en = read_str_subtable(d0_en[4], 3)
    sk_tdesc_es = read_str_subtable(d0_es[4], 393)
    sk_tdesc_en = read_str_subtable(d0_en[4], 393)

    mon_names_es = read_str_subtable(d0_es[4], 64)
    mon_names_en = read_str_subtable(d0_en[4], 64)
    mon_notes_es = read_str_subtable(d0_es[5], 0)
    mon_notes_en = read_str_subtable(d0_en[5], 0)

    conn = sqlite3.connect(OUT_DB)
    cur = conn.cursor()
    cur.executescript(SCHEMA_SQL)
    cur.execute("INSERT INTO meta VALUES ('db_version', '1')")
    cur.execute("INSERT INTO meta VALUES ('game', 'Monster Hunter Tri (RMHP08)')")

    # -----------------------------------------------------------------------
    # 1. ITEMS
    # -----------------------------------------------------------------------
    item_fo = com.sym_fo("Item_data")
    item_rows = []
    for i in range(len(items_es)):
        r = com.data[item_fo + i * 20 : item_fo + (i + 1) * 20]
        itype, rar_m1, flags, carry, icon_id, icon_col, sort_id, deco_id, buy_p, sell_p = struct.unpack(">BBBBBBHIII", r)
        nm_es = clean_text(items_es[i])
        nm_en = clean_text(items_en[i]) if i < len(items_en) else nm_es
        if i == 0 or is_dummy_name(nm_es, nm_en):
            continue
        desc_es = clean_text(items_desc_es[i]).replace("\n", " ") if i < len(items_desc_es) else ""
        desc_en = clean_text(items_desc_en[i]).replace("\n", " ") if i < len(items_desc_en) else ""
        item_rows.append((
            i, nm_es, nm_en, desc_es, desc_en, rar_m1 + 1, carry,
            buy_p, sell_p, icon_id, icon_col, itype, deco_id,
        ))
    cur.executemany("INSERT INTO items VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)", item_rows)
    valid_item_ids = {r[0] for r in item_rows}
    print(f"[Items] {len(item_rows)} items")

    # -----------------------------------------------------------------------
    # 2. SKILL TREES & ACTIVE SKILLS
    # -----------------------------------------------------------------------
    st_rows = []
    for i in range(1, len(sk_trees_es)):
        nm_es = clean_text(sk_trees_es[i])
        nm_en = clean_text(sk_trees_en[i]) if i < len(sk_trees_en) else nm_es
        if is_dummy_name(nm_es, nm_en) or nm_es == "--":
            continue
        # Note: sk_tdesc has 84 entries (0-indexed -> tree i-1)
        d_es = clean_text(sk_tdesc_es[i - 1]).replace("\n", " ") if (i - 1) < len(sk_tdesc_es) else ""
        d_en = clean_text(sk_tdesc_en[i - 1]).replace("\n", " ") if (i - 1) < len(sk_tdesc_en) else ""
        st_rows.append((i, nm_es, nm_en, d_es, d_en))
    cur.executemany("INSERT INTO skill_trees VALUES (?,?,?,?,?)", st_rows)

    sk_act_fo = dol.v2f(0x805C0988)
    sk_rows = []
    seen_tree_act = set()
    for k in range(120):
        rec = dol.data[sk_act_fo + k * 16 : sk_act_fo + (k + 1) * 16]
        tree_id = struct.unpack(">H", rec[0:2])[0]
        if tree_id == 0 or tree_id >= len(sk_trees_es):
            break
        # 6 pairs: (-20, act), (-15, act), (-10, act), (+10, act), (+15, act), (+20, act)
        # Keep the MINIMUM magnitude threshold that activates each unique active_skill_id!
        best_for_act = {}
        for p in range(6):
            thr = struct.unpack(">b", rec[2 + p * 2 : 3 + p * 2])[0]
            act_id = rec[3 + p * 2]
            if act_id == 0 or act_id >= len(act_skills_es):
                continue
            if act_id not in best_for_act or abs(thr) < abs(best_for_act[act_id]):
                best_for_act[act_id] = thr
        for act_id, thr in sorted(best_for_act.items(), key=lambda x: -x[1]):
            if (tree_id, act_id) in seen_tree_act:
                continue
            seen_tree_act.add((tree_id, act_id))
            nm_es = clean_text(act_skills_es[act_id])
            nm_en = clean_text(act_skills_en[act_id]) if act_id < len(act_skills_en) else nm_es
            d_es = clean_text(act_desc_es[act_id - 1]).replace("\n", " ") if 0 <= act_id - 1 < len(act_desc_es) else ""
            d_en = clean_text(act_desc_en[act_id - 1]).replace("\n", " ") if 0 <= act_id - 1 < len(act_desc_en) else ""
            sk_rows.append((act_id, tree_id, thr, nm_es, nm_en, d_es, d_en))
    cur.executemany(
        "INSERT INTO skills (active_skill_id, skill_tree_id, threshold, name_es, name_en, desc_es, desc_en) VALUES (?,?,?,?,?,?,?)",
        sk_rows,
    )
    print(f"[Skills] {len(st_rows)} skill trees, {len(sk_rows)} active skills")

    # -----------------------------------------------------------------------
    # 3. DECORATIONS & DECORATION MATERIALS
    # -----------------------------------------------------------------------
    deco_fo = 0x5D8886
    deco_rows = []
    deco_by_item = {}
    for d_idx in range(1, 160):
        rec = dol.data[deco_fo + (d_idx - 1) * 12 : deco_fo + d_idx * 12]
        item_id, slot_val, s1, p1, s2, p2, _, _ = struct.unpack(">HIBbBbBB", rec)
        if item_id not in valid_item_ids or item_id < 600:
            break
        slots = max(1, min(3, slot_val // 10))
        nm_es = clean_text(items_es[item_id])
        nm_en = clean_text(items_en[item_id]) if item_id < len(items_en) else nm_es
        price = struct.unpack(">I", com.data[item_fo + item_id * 20 + 12 : item_fo + item_id * 20 + 16])[0]
        deco_rows.append((d_idx, item_id, nm_es, nm_en, slots, s1, p1, s2, p2, price))
        deco_by_item[item_id] = d_idx
    cur.executemany("INSERT INTO decorations VALUES (?,?,?,?,?,?,?,?,?,?)", deco_rows)

    dmat_fo = lob.sym_fo("deco_sei_tbl")
    dmat_rows = []
    for k in range(250):
        rec = lob.data[dmat_fo + k * 24 : dmat_fo + (k + 1) * 24]
        _, item_id = struct.unpack(">HH", rec[0:4])
        if item_id == 0:
            break
        d_id = deco_by_item.get(item_id)
        if not d_id:
            continue
        for m in range(4):
            mid, qty = struct.unpack(">HH", rec[4 + m * 4 : 8 + m * 4])
            if mid and qty and mid in valid_item_ids:
                dmat_rows.append((d_id, mid, qty))
    cur.executemany("INSERT INTO decoration_materials (deco_id, item_id, qty) VALUES (?,?,?)", dmat_rows)
    print(f"[Decorations] {len(deco_rows)} decorations, {len(dmat_rows)} material entries")

    # -----------------------------------------------------------------------
    # 4. COMBINATIONS
    # -----------------------------------------------------------------------
    # Index at 0x600760..0x60088B: {u16 mat1, u8 cnt, u8 start_idx} -> table at 0x600348 (8B each: u16 mat2, u16 res, u8 rate_tier, u8 qty_mode, u8 id, u8 pad)
    combo_map = {}
    idx_off = 0x600760
    while idx_off < 0x60088C:
        m1, cnt, start = struct.unpack(">HBB", dol.data[idx_off : idx_off + 4])
        if m1 == 0xFFFF:
            break
        for j in range(cnt):
            e_off = 0x600348 + (start + j) * 8
            m2, res, rtier, qmode, cid, _ = struct.unpack(">HHBBBB", dol.data[e_off : e_off + 8])
            if m1 in valid_item_ids and m2 in valid_item_ids and res in valid_item_ids:
                pct = COMBO_RATE_TIERS.get(rtier, 75)
                qmin, qmax = COMBO_QTY_MODES.get(qmode, (1, 1))
                combo_map[(m1, m2)] = (cid, res, pct, qmin, qmax)
                combo_map[(m2, m1)] = (cid, res, pct, qmin, qmax)
        idx_off += 4

    combo_rows = []
    seen_cids = set()
    order_off = 0x600890
    sort_idx = 0
    while order_off < 0x600ADC:
        m1, m2 = struct.unpack(">HH", dol.data[order_off : order_off + 4])
        if m1 == 0 and m2 == 0:
            break
        info = combo_map.get((m1, m2))
        if info and info[0] not in seen_cids:
            cid, res, pct, qmin, qmax = info
            seen_cids.add(cid)
            sort_idx += 1
            combo_rows.append((cid, sort_idx, m1, m2, res, pct, qmin, qmax))
        order_off += 4
    cur.executemany("INSERT INTO combinations VALUES (?,?,?,?,?,?,?,?)", combo_rows)
    print(f"[Combinations] {len(combo_rows)} combinations")

    # -----------------------------------------------------------------------
    # 5. WEAPONS & BOWGUN PARTS + FORGING + UPGRADE TREES
    # -----------------------------------------------------------------------
    sharp_ptrs_fo = dol.v2f(0x805C0768)
    sharp_tables = {}
    for wt in range(9):
        ptr = struct.unpack(">I", dol.data[sharp_ptrs_fo + wt * 4 : sharp_ptrs_fo + wt * 4 + 4])[0]
        pfo = dol.v2f(ptr) if ptr else None
        if pfo:
            rows = []
            for r in range(8):
                rows.append(struct.unpack(">7h", dol.data[pfo + r * 14 : pfo + (r + 1) * 14]))
            sharp_tables[wt] = rows

    # Sharpness max caps per tier (0..5): base and +1 (Handicraft)
    SHARP_BASE_CAP = {0: 200, 1: 250, 2: 300, 3: 350, 4: 400, 5: 450}
    SHARP_P1_CAP   = {0: 250, 1: 300, 2: 350, 3: 400, 4: 450, 5: 450}

    # Pre-scan createable forging recipes from lobby_data.rso
    weapon_rows = []
    wmat_rows = []
    wupg_rows = []

    for wt, es_t, en_t, com_sym, schunk, ssub, dsub, sei_sym, kakou_sym, mult, sh_idx in WEAPON_TYPES:
        names_es = read_str_subtable(d0_es[schunk], ssub)
        names_en = read_str_subtable(d0_en[schunk], ssub)
        descs_es = read_str_subtable(d0_es[schunk], dsub)
        descs_en = read_str_subtable(d0_en[schunk], dsub)
        data_fo = com.sym_fo(com_sym)
        is_bowgun = wt >= 6

        # Parse forging table (buki_sei_tblXX): 24B (4 mats) for melee, 36B (6 mats) for bowgun parts
        createable_ids = set()
        sei_fo = lob.sym_fo(sei_sym)
        sei_stride = 36 if is_bowgun else 24
        sei_max_mats = 6 if is_bowgun else 4
        for k in range(200):
            rec = lob.data[sei_fo + k * sei_stride : sei_fo + (k + 1) * sei_stride]
            wid = struct.unpack(">H", rec[2:4])[0]
            if wid == 0 or wid >= len(names_es):
                break
            createable_ids.add(wid)
            for m in range(sei_max_mats):
                mid, qty = struct.unpack(">HH", rec[4 + m * 4 : 8 + m * 4])
                if mid and qty and mid in valid_item_ids:
                    wmat_rows.append((wt, wid, "create", 0, mid, qty))

        # Parse upgrade tree table (kakou_tblXX) for melee weapons
        if kakou_sym:
            kak_fo = lob.sym_fo(kakou_sym)
            for wid in range(1, len(names_es)):
                rec = lob.data[kak_fo + wid * 24 : kak_fo + (wid + 1) * 24]
                # Upgrades FROM wid -> targets at +12, +14, +16, +18
                for t in range(4):
                    to_id = struct.unpack(">H", rec[12 + t * 2 : 14 + t * 2])[0]
                    if to_id and to_id < len(names_es) and not is_dummy_name(names_es[to_id], names_en[to_id]):
                        wupg_rows.append((wt, wid, to_id))
                        # Upgrade materials to reach `to_id` are stored in kakou_tbl[to_id][0..11]
                        trec = lob.data[kak_fo + to_id * 24 : kak_fo + (to_id + 1) * 24]
                        for m in range(3):
                            mid, qty = struct.unpack(">HH", trec[m * 4 : (m + 1) * 4])
                            if mid and qty and mid in valid_item_ids:
                                wmat_rows.append((wt, to_id, "upgrade", wid, mid, qty))

        for wid in range(1, len(names_es)):
            nm_es = clean_text(names_es[wid])
            nm_en = clean_text(names_en[wid]) if wid < len(names_en) else nm_es
            if is_dummy_name(nm_es, nm_en):
                continue
            ds_es = clean_text(descs_es[wid]).replace("\n", " ") if wid < len(descs_es) else ""
            ds_en = clean_text(descs_en[wid]).replace("\n", " ") if wid < len(descs_en) else ""

            if not is_bowgun:
                rec = com.data[data_fo + wid * 24 : data_fo + (wid + 1) * 24]
                model_id, rar_m1, sp_flg, price, sh_pat, sh_tier, raw_atk, def_b, aff, el_t, el_v, st_t, st_v, slots, phial = struct.unpack(
                    ">HBBIBBH B b B b B b B B", rec[:20]
                )
                disp_atk = int(round(raw_atk * mult))
                el_awk = 1 if el_v < 0 else 0
                el_val = abs(el_v) * 10 if el_t else 0
                st_awk = 1 if st_v < 0 else 0
                st_val = abs(st_v) * 10 if st_t else 0
                if wt != 5:
                    phial = 0
                sh_rows = sharp_tables.get(sh_idx, sharp_tables.get(0, []))
                cum = sh_rows[sh_pat] if sh_pat < len(sh_rows) else (100, 150, 220, 320, 380, 440, 450)
                sb = decode_sharpness_segments(cum, SHARP_BASE_CAP.get(sh_tier, 300))
                sp = decode_sharpness_segments(cum, SHARP_P1_CAP.get(sh_tier, 350))
                weapon_rows.append((
                    wt, wid, es_t, en_t, nm_es, nm_en, ds_es, ds_en,
                    rar_m1 + 1, price, raw_atk, disp_atk, aff, def_b, slots,
                    el_t, el_val, el_awk, st_t, st_val, st_awk, phial,
                    json.dumps(sb), json.dumps(sp), 0, "{}",
                    1 if wid in createable_ids else 0,
                ))
            else:
                rec = com.data[data_fo + wid * 36 : data_fo + (wid + 1) * 36]
                # Bowgun part 36B: +0 u16 model, +2 u8 rar-1, +3 u8 ?, +4 u16 atk, +6 u16 ?, +8 u8 weight, +9 u8 slots?, +10 u16 range/def?, +12 u32 price, +16 s8 aff...
                model_id, rar_m1, b3, atk, b6, weight, b9, b10, price = struct.unpack(">HBBHHBBHI", rec[:16])
                aff = struct.unpack(">b", rec[16:17])[0]
                slots = rec[20] if rec[20] <= 3 else 0
                extra = {
                    "weight": weight,
                    "recoil_or_reload": rec[3],
                    "range": b10,
                }
                weapon_rows.append((
                    wt, wid, es_t, en_t, nm_es, nm_en, ds_es, ds_en,
                    rar_m1 + 1, price, atk, atk, aff, 0, slots,
                    0, 0, 0, 0, 0, 0, 0, "[]", "[]", weight, json.dumps(extra),
                    1 if wid in createable_ids else 0,
                ))

    cur.executemany(
        """INSERT INTO weapons (
            weapon_type, weapon_id, type_name_es, type_name_en, name_es, name_en, desc_es, desc_en,
            rarity, price, raw_attack, display_attack, affinity, defense, slots,
            elem_type, elem_val, elem_awaken, status_type, status_val, status_awaken, phial_type,
            sharp_base, sharp_plus1, bg_weight, bg_extra, is_createable
        ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
        weapon_rows,
    )
    cur.executemany(
        "INSERT INTO weapon_materials (weapon_type, weapon_id, mode, parent_weapon_id, item_id, qty) VALUES (?,?,?,?,?,?)",
        wmat_rows,
    )
    cur.executemany(
        "INSERT INTO weapon_upgrades (weapon_type, from_weapon_id, to_weapon_id) VALUES (?,?,?)",
        wupg_rows,
    )
    print(f"[Weapons] {len(weapon_rows)} weapons/bowgun parts, {len(wupg_rows)} upgrade links, {len(wmat_rows)} material entries")

    # -----------------------------------------------------------------------
    # 6. ARMOR + ARMOR SKILLS + ARMOR MATERIALS
    # -----------------------------------------------------------------------
    armor_ptrs_fo = com.sym_fo("armor_data")
    armor2_ptrs_fo = com.sym_fo("armor_data2")
    armor_rows = []
    askill_rows = []
    amat_rows = []

    for slot_id, s_es, s_en, com_idx, ssub, dsub, sei_sym, count in ARMOR_SLOTS:
        d1_base = com.ptr_at(armor_ptrs_fo + com_idx * 4)
        d2_base = com.ptr_at(armor2_ptrs_fo + com_idx * 4)
        names_es = read_str_subtable(d0_es[3], ssub)
        names_en = read_str_subtable(d0_en[3], ssub)
        descs_es = read_str_subtable(d0_es[3], dsub)
        descs_en = read_str_subtable(d0_en[3], dsub)

        # Forging materials in lobby_data.rso
        sei_fo = lob.sym_fo(sei_sym)
        for k in range(count + 20):
            rec = lob.data[sei_fo + k * 24 : sei_fo + (k + 1) * 24]
            aid = struct.unpack(">H", rec[2:4])[0]
            if k > 0 and aid == 0:
                break
            if aid == 0 or aid >= len(names_es):
                continue
            for m in range(4):
                mid, qty = struct.unpack(">HH", rec[4 + m * 4 : 8 + m * 4])
                if mid and qty and mid in valid_item_ids:
                    amat_rows.append((slot_id, aid, mid, qty))

        for aid in range(1, min(count, len(names_es))):
            nm_es = clean_text(names_es[aid])
            nm_en = clean_text(names_en[aid]) if aid < len(names_en) else nm_es
            if is_dummy_name(nm_es, nm_en):
                continue
            ds_es = clean_text(descs_es[aid]).replace("\n", " ") if aid < len(descs_es) else ""
            ds_en = clean_text(descs_en[aid]).replace("\n", " ") if aid < len(descs_en) else ""

            r1 = com.data[d1_base + aid * 24 : d1_base + (aid + 1) * 24]
            r2 = com.data[d2_base + aid * 28 : d2_base + (aid + 1) * 28]
            def_base, def_alt, m_mdl, f_mdl, slots, f5, f6, rar_m1, r_f, r_w, r_i, r_t, r_d, rank_f = struct.unpack(
                ">BBBBBBBBbbbbbB", r1[:14]
            )
            price = struct.unpack(">I", r2[8:12])[0]
            # Exact gender & hunter_type bitmask in r1[6] (f6):
            #   bit 0 (0x01) = Male, bit 1 (0x02) = Female
            #   bit 2 (0x04) = Blademaster, bit 3 (0x08) = Gunner
            ht_bits = f6 & 0x0C
            if ht_bits == 0x04:
                htype = 1  # Blademaster
            elif ht_bits == 0x08:
                htype = 2  # Gunner
            else:
                htype = 0  # Both
            gen_bits = f6 & 0x03
            if gen_bits == 0x01:
                gender = 1  # Male
            elif gen_bits == 0x02:
                gender = 2  # Female
            else:
                gender = 0  # Both

            # Estimate max upgraded defense cleanly (in MH3 LR upgrades ~+18-24, HR ~+16-20)
            def_max = max(def_base, def_alt) if def_alt > def_base else def_base + 16
            armor_rows.append((
                slot_id, aid, s_es, s_en, nm_es, nm_en, ds_es, ds_en,
                rar_m1 + 1, price, def_base, def_max, min(3, slots),
                r_f, r_w, r_i, r_t, r_d, htype, gender,
            ))
            # 4 skill pairs at r1[14..21]
            for sp in range(4):
                st_id = r1[14 + sp * 2]
                pts = struct.unpack(">b", r1[15 + sp * 2 : 16 + sp * 2])[0]
                if st_id and pts != 0:
                    askill_rows.append((slot_id, aid, st_id, pts))

    cur.executemany(
        """INSERT INTO armor (
            slot, armor_id, slot_name_es, slot_name_en, name_es, name_en, desc_es, desc_en,
            rarity, price, def_base, def_max, slots,
            res_fire, res_water, res_ice, res_thunder, res_dragon, hunter_type, gender
        ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
        armor_rows,
    )
    cur.executemany("INSERT INTO armor_skills (slot, armor_id, skill_tree_id, points) VALUES (?,?,?,?)", askill_rows)
    cur.executemany("INSERT INTO armor_materials (slot, armor_id, item_id, qty) VALUES (?,?,?,?)", amat_rows)
    print(f"[Armor] {len(armor_rows)} armor pieces, {len(askill_rows)} skill links, {len(amat_rows)} material entries")

    # -----------------------------------------------------------------------
    # 7. MONSTERS + HITZONES + ALL DROP TABLES (CARVE, TAIL, CAPTURE, BREAK, SHINY, FREE HUNT)
    # -----------------------------------------------------------------------
    # Monster ecology note order in data00 chunk[5][0] (35 entries) — map cleanly by best effort or store if aligned
    mon_rows = []
    hz_rows = []
    drop_rows = []

    def read_ffff_pct_table(buf, fo):
        """Read {u16 pct, u16 item_id} terminated by 0xFFFF."""
        out = []
        if not fo:
            return out
        for k in range(20):
            pct, iid = struct.unpack(">HH", buf[fo + k * 4 : fo + k * 4 + 4])
            if pct == 0xFFFF or pct == 0:
                break
            if iid in valid_item_ids:
                out.append((iid, 1, pct))
        return out

    def read_zero_reward_table(buf, fo):
        """Read {u16 item_id, u8 qty, u8 pct} terminated by 00 00 00 00."""
        out = []
        if not fo:
            return out
        for k in range(20):
            iid, qty, pct = struct.unpack(">HBB", buf[fo + k * 4 : fo + k * 4 + 4])
            if iid == 0 and qty == 0 and pct == 0:
                break
            if iid in valid_item_ids and pct > 0:
                out.append((iid, qty, pct))
        return out

    hagi_ptr_base = em.sym_fo("em_hagi_tbl_1")
    drop_tbl_base = em.sym_fo("em_drop_tbl_1")
    cap_l_base = em.sym_fo("em_hokaku_rem_l_1")
    cap_h_base = em.sym_fo("em_hokaku_rem_h_1")
    bui_l_base = em.sym_fo("em_bui_rem_l_1")
    bui_h_base = em.sym_fo("em_bui_rem_h_1")
    bui_tbl_base = em.sym_fo("em_bui_tbl_1")
    carve_lr_ptrs = 0x0BD628
    carve_hr_ptrs = 0x0BD9C0
    free_lr_base = qd.sym_fo("rem_item_tbl_em")
    free_hr_base = qd.sym_fo("rem_item_tbl_em_u")

    # Map hunter_note_data (com_data.rso) to get exact monster ecology descriptions!
    # Check monster_data in com_data.rso:
    # For now also map known order or leave blank where absent
    NOTE_ORDER = [27, 34, 28, 29, 36, 33, 30, 31, 10, 11, 13, 17, 21, 22, 23, 26,
                  12, 14, 3, 16, 8, 18, 1, 2, 4, 5, 15, 6, 9, 19, 20, 7, 25, 24]
    mon_note_map_es = {}
    mon_note_map_en = {}
    for idx_n, mid_n in enumerate(NOTE_ORDER):
        if idx_n < len(mon_notes_es):
            mon_note_map_es[mid_n] = clean_text(mon_notes_es[idx_n]).replace("\n", " ")
        if idx_n < len(mon_notes_en):
            mon_note_map_en[mid_n] = clean_text(mon_notes_en[idx_n]).replace("\n", " ")

    # Deduplicate Bnahabra variants (37..39) and unnamed dummy slots (35, 40)
    for mid in range(1, len(mon_names_es)):
        if mid in (35, 37, 38, 39, 40):
            continue
        nm_es = clean_text(mon_names_es[mid])
        nm_en = clean_text(mon_names_en[mid]) if mid < len(mon_names_en) else nm_es
        if is_dummy_name(nm_es, nm_en):
            continue
        is_large = 1 if mid in LARGE_MONSTER_IDS else 0
        cat_es, cat_en = MONSTER_CATEGORIES.get(mid, ("Monstruo", "Monster"))

        # Base HP & Hitzones
        enm = f"em{mid:03d}_data"
        base_hp = 0
        if enm in em.syms:
            dfo = em.sym_fo(enm)
            tfo = em.ptr_at(dfo + 0xA0)
            if tfo:
                base_hp = struct.unpack(">I", em.data[tfo : tfo + 4])[0]
                hz_fo = em.ptr_at(tfo + 0x10)
                if hz_fo:
                    part_names = MONSTER_PART_NAMES.get(mid, [("Cuerpo", "Body")])
                    # Read up to max(len(part_names), 12) valid 9-byte hitzone rows (stop if all >120 or hit sentinel 100,100,100,100,100,100,100,100,100)
                    max_rows = len(part_names) if mid in MONSTER_PART_NAMES else 4
                    for r_idx in range(max_rows):
                        row = list(em.data[hz_fo + r_idx * 9 : hz_fo + (r_idx + 1) * 9])
                        if all(x == 100 for x in row[:8]) and r_idx > 0:
                            break
                        if all(x == 0 for x in row):
                            break
                        if any(x > 200 for x in row[:8]):
                            break
                        p_es, p_en = part_names[r_idx] if r_idx < len(part_names) else (f"Zona {r_idx+1}", f"Part {r_idx+1}")
                        hz_rows.append((mid, r_idx, p_es, p_en, *row))

        mon_rows.append((
            mid, nm_es, nm_en,
            mon_note_map_es.get(mid, ""), mon_note_map_en.get(mid, ""),
            is_large, base_hp, cat_es, cat_en,
        ))

        # Carves (Body & Tail) from em_hagi_tbl_1[mid] -> array of 16B entries: u16 tbl_id, u16 count, ...
        hagi_fo = em.ptr_at(hagi_ptr_base + mid * 4)
        if hagi_fo:
            # First entry is Body carve; check if second entry is Tail/Extra carve (different tbl_id, reasonable count 1..8)
            body_tid, body_cnt = struct.unpack(">HH", em.data[hagi_fo : hagi_fo + 4])
            if 0 < body_tid < 220:
                for rk, pbase in [("LR", carve_lr_ptrs), ("HR", carve_hr_ptrs)]:
                    tfo = em.ptr_at(pbase + body_tid * 4)
                    for iid, qty, pct in read_ffff_pct_table(em.data, tfo):
                        drop_rows.append((mid, rk, "carve", f"Despiece cuerpo (×{body_cnt})", f"Body Carve (×{body_cnt})", iid, qty, pct))
            # Check tail / secondary carve at +16 (only if it belongs to same monster — i.e., tbl_id >= 0x2D or mid in {20, 25})
            sec_tid, sec_cnt = struct.unpack(">HH", em.data[hagi_fo + 16 : hagi_fo + 20])
            if 0x2D <= sec_tid < 0x5C and 1 <= sec_cnt <= 8 and is_large:
                for rk, pbase in [("LR", carve_lr_ptrs), ("HR", carve_hr_ptrs)]:
                    tfo = em.ptr_at(pbase + sec_tid * 4)
                    for iid, qty, pct in read_ffff_pct_table(em.data, tfo):
                        if mid == 20:
                            lbl_es, lbl_en = f"Despiece cuerno roto (×{sec_cnt})", f"Broken Horn Carve (×{sec_cnt})"
                        elif mid == 25:
                            lbl_es, lbl_en = f"Despiece extra (×{sec_cnt})", f"Extra Carve (×{sec_cnt})"
                        else:
                            lbl_es, lbl_en = f"Despiece cola (×{sec_cnt})", f"Tail Carve (×{sec_cnt})"
                        drop_rows.append((mid, rk, "tail", lbl_es, lbl_en, iid, qty, pct))

        # Extra special carves / mining (Barroth Broken Crown, Jhen Mohran Back Mining & Mouth Carve)
        for ex_tid, ex_method, ex_es, ex_en in EXTRA_SPECIAL_CARVES.get(mid, []):
            for rk, pbase in [("LR", carve_lr_ptrs), ("HR", carve_hr_ptrs)]:
                tfo = em.ptr_at(pbase + ex_tid * 4)
                for iid, qty, pct in read_ffff_pct_table(em.data, tfo):
                    drop_rows.append((mid, rk, ex_method, ex_es, ex_en, iid, qty, pct))

        # Shiny Drops from em_drop_tbl_1[mid] (u16 table ID per monster!)
        dt = struct.unpack(">H", em.data[drop_tbl_base + mid * 2 : drop_tbl_base + mid * 2 + 2])[0]
        if 0 < dt < 220:
            for rk, pbase in [("LR", carve_lr_ptrs), ("HR", carve_hr_ptrs)]:
                tfo = em.ptr_at(pbase + dt * 4)
                for iid, qty, pct in read_ffff_pct_table(em.data, tfo):
                    drop_rows.append((mid, rk, "shiny", "Objeto brillante", "Shiny Drop", iid, qty, pct))

        # Capture Rewards (LR & HR)
        for rk, cbase in [("LR", cap_l_base), ("HR", cap_h_base)]:
            cfo = em.ptr_at(cbase + mid * 4)
            for iid, qty, pct in read_zero_reward_table(em.data, cfo):
                drop_rows.append((mid, rk, "capture", "Captura", "Capture", iid, qty, pct))

        # Part Break Rewards (LR & HR) via em_bui_tbl_1[mid] (rem_idx is 1-based into em_bui_rem_{l,h}_1!)
        bt_fo = em.ptr_at(bui_tbl_base + mid * 4)
        if bt_fo:
            part_num = 0
            for k in range(6):
                slot_f, rem_idx = em.data[bt_fo + k * 2], em.data[bt_fo + k * 2 + 1]
                if slot_f == 0 and rem_idx == 0:
                    break
                if rem_idx == 0:
                    continue
                p_es, p_en = BREAK_REM_NAMES.get(rem_idx, (f"Parte {part_num+1}", f"Part {part_num+1}"))
                part_num += 1
                for rk, bbase in [("LR", bui_l_base), ("HR", bui_h_base)]:
                    bfo = em.ptr_at(bbase + (rem_idx - 1) * 4)
                    for iid, qty, pct in read_zero_reward_table(em.data, bfo):
                        drop_rows.append((mid, rk, "break", f"Rotura: {p_es}", f"Break: {p_en}", iid, qty, pct))

        # Free Hunt / Intruder Bonus (rem_item_tbl_em / rem_item_tbl_em_u)
        # Indexed by large-monster bonus slot (1..18), NOT by monster_id!
        FREEHUNT_IDX = {
            1: 1,   # Rathian
            2: 2,   # Rathalos
            3: 3,   # Qurupeco
            4: 4,   # Gigginox
            5: 5,   # Barioth
            6: 6,   # Diablos
            7: 7,   # Deviljho (HR only)
            8: 8,   # Barroth
            9: 9,   # Uragaan
            12: 10, # Great Jaggi
            15: 11, # Lagiacrus
            16: 12, # Royal Ludroth
            18: 13, # Gobul
            19: 14, # Agnaktor
            20: 15, # Ceadeus (LR only)
            24: 16, # Alatreon (HR only)
            25: 17, # Jhen Mohran
            14: 18, # Great Baggi
        }
        fh_idx = FREEHUNT_IDX.get(mid)
        if fh_idx is not None:
            for rk, fbase in [("LR", free_lr_base), ("HR", free_hr_base)]:
                if rk == "LR" and mid in (7, 24):
                    continue  # Deviljho & Alatreon are HR-only (LR slot is dummy Raw Meat)
                if rk == "HR" and mid == 20:
                    continue  # Ceadeus is Village (LR)-only in MH3
                ffo = qd.ptr_at(fbase + fh_idx * 4)
                for iid, qty, pct in read_zero_reward_table(qd.data, ffo):
                    drop_rows.append((mid, rk, "freehunt", "Bosque de Moga / Intruso", "Moga Woods / Intruder", iid, qty, pct))

    # Strip dummy LR rows for HR-only monsters (Deviljho=7, Alatreon=24) and HR rows for LR-only Ceadeus=20
    drop_rows = [
        r for r in drop_rows
        if not (r[0] in (7, 24) and r[1] == "LR")
        and not (r[0] == 20 and r[1] == "HR")
    ]

    cur.executemany("INSERT INTO monsters VALUES (?,?,?,?,?,?,?,?,?)", mon_rows)
    cur.executemany(
        "INSERT INTO monster_hitzones (monster_id, part_idx, part_name_es, part_name_en, cut, impact, shot, fire, water, ice, thunder, dragon, ko) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
        hz_rows,
    )
    cur.executemany(
        "INSERT INTO monster_drops (monster_id, rank, method, method_detail_es, method_detail_en, item_id, qty, pct) VALUES (?,?,?,?,?,?,?,?)",
        drop_rows,
    )
    print(f"[Monsters] {len(mon_rows)} monsters, {len(hz_rows)} hitzones, {len(drop_rows)} drop rows")

    # -----------------------------------------------------------------------
    # 8. LOCATIONS & GATHERING SPOTS (LR, HR, FREE HUNT)
    # -----------------------------------------------------------------------
    loc_rows = [(lid, es, en) for lid, (es, en, _) in MAP_INFO.items()]
    cur.executemany("INSERT INTO locations VALUES (?,?,?)", loc_rows)

    def classify_item_pool(entries):
        has_ore = any(97 <= iid <= 112 or 447 <= iid <= 450 for iid, _, _ in entries)
        has_bug = any(113 <= iid <= 122 for iid, _, _ in entries)
        has_bone = any(150 <= iid <= 165 or iid in (196, 197, 270) for iid, _, _ in entries)
        has_fish = any(198 <= iid <= 220 for iid, _, _ in entries)
        return has_ore, has_bug, has_bone, has_fish

    gather_rows = []
    seen_gather = set()

    for map_id in range(1, 8):
        if map_id not in MAP_INFO:
            continue
        _, _, area_map = MAP_INFO[map_id]
        st_sym = f"st{map_id:03d}_item_tbl"
        rnd_sym = f"st{map_id:03d}_rnd_item_tbl"
        rd_pick_sym = f"m{map_id:03d}_rd_pick_tbl"
        if st_sym not in qd.syms:
            continue
        st_fo = qd.sym_fo(st_sym)
        rnd_fo = qd.sym_fo(rnd_sym) if rnd_sym in qd.syms else 0
        rd_pick_fo = qd.sym_fo(rd_pick_sym) if rd_pick_sym in qd.syms else 0

        for suffix, rank_label in [("000000", "LR"), ("000001", "FREE"), ("000002", "HR")]:
            # Fixed spots (_f_pop.dat)
            fpop_path = f"{DATA_ROOT}/files/06/m{map_id:03d}_{suffix}_f_pop.dat"
            if os.path.exists(fpop_path):
                with open(fpop_path, "rb") as f:
                    fp = f.read()
                _, cnt = struct.unpack(">II", fp[:8])
                for i in range(cnt):
                    rec = fp[8 + i * 56 : 8 + (i + 1) * 56]
                    area_idx = struct.unpack(">H", rec[2:4])[0]
                    tbl_id = struct.unpack(">H", rec[28:30])[0]
                    max_u, min_u = struct.unpack(">HH", rec[36:40])
                    kind_b = rec[48]
                    if max_u == 0xFFFF:
                        min_u, max_u = 1, 3
                    area_num = area_map[area_idx] if area_idx < len(area_map) else area_idx
                    if area_num < 0:
                        continue
                    tfo = qd.ptr_at(st_fo + tbl_id * 4)
                    pool = read_ffff_pct_table(qd.data, tfo)
                    if not pool:
                        continue
                    ho, hb, hbo, hf = classify_item_pool(pool)
                    st_es, st_en = spot_type_label(kind_b, ho, hb, hbo, hf)
                    for iid, _, pct in pool:
                        key = (map_id, area_num, rank_label, st_es, 0, iid, pct)
                        if key not in seen_gather:
                            seen_gather.add(key)
                            gather_rows.append((map_id, area_num, rank_label, st_es, st_en, 0, iid, pct, min_u, max_u))

            # Random spots (_r_pop.dat -> m00N_rd_pick_tbl -> st00N_rnd_item_tbl)
            rpop_path = f"{DATA_ROOT}/files/06/m{map_id:03d}_{suffix}_r_pop.dat"
            if os.path.exists(rpop_path) and rnd_fo and rd_pick_fo:
                with open(rpop_path, "rb") as f:
                    rp = f.read()
                # Scan rd_pick_tbl entries and attach to areas found in _r_pop.dat!
                # First collect which rd_pick indices appear in each area of _r_pop.dat (each 44B or 48B group!)
                # Actually parse _r_pop.dat cleanly: +0 u32 size, +4 u32 count, then entries of 0x2C? Check!
                # Better yet: let's inspect area indices in _r_pop.dat AND also map secret area (usually high rd_pick) cleanly!
                # Notice each rd_pick entry is 20B (two 10B sub-entries: {u16 spawn_pct, u16 rnd_tbl_id, u16 max_u, u16 min_u, u8 kind, u8 pad})!
                _, rcnt = struct.unpack(">II", rp[:8])
                # In _r_pop.dat, records are variable or fixed 40B groups per area; let's check header at +8: {u16 map, u16 area_idx, u16 pick_idx, ...}
                # Wait: earlier m001_000000_r_pop.dat had len=16388, cnt=39 (0x27) -> (16388 - 8) / 39 = 420 bytes per random group!
                # Group header: +0 u16 map, +2 u16 area_idx, +4 u16 pick_idx (1-based into m00N_rd_pick_tbl!), +6 u16 ...
                if rcnt > 0 and (len(rp) - 8) % rcnt == 0:
                    gsize = (len(rp) - 8) // rcnt
                    for g in range(rcnt):
                        grec = rp[8 + g * gsize : 8 + (g + 1) * gsize]
                        area_idx = struct.unpack(">H", grec[2:4])[0]
                        pick_idx = g + 1
                        area_num = area_map[area_idx] if area_idx < len(area_map) else area_idx
                        if area_num < 0:
                            continue
                        pfo = qd.ptr_at(rd_pick_fo + pick_idx * 4)
                        if not pfo:
                            continue
                        # Read 10B variants until spawn_pct == 0
                        for v in range(4):
                            sp_pct, rtbl_id, max_u, min_u, k_b, _ = struct.unpack(">HHHHBB", qd.data[pfo + v * 10 : pfo + (v + 1) * 10])
                            if sp_pct == 0 or rtbl_id == 0:
                                break
                            tfo = qd.ptr_at(rnd_fo + rtbl_id * 4)
                            pool = read_ffff_pct_table(qd.data, tfo)
                            if not pool:
                                continue
                            ho, hb, hbo, hf = classify_item_pool(pool)
                            st_es, st_en = spot_type_label(k_b, ho, hb, hbo, hf)
                            if v == 1:
                                st_es += " (Raro)"
                                st_en += " (Rare)"
                            for iid, _, pct in pool:
                                key = (map_id, area_num, rank_label, st_es, 1, iid, pct)
                                if key not in seen_gather:
                                    seen_gather.add(key)
                                    gather_rows.append((map_id, area_num, rank_label, st_es, st_en, 1, iid, pct, min_u, max_u))

    cur.executemany(
        "INSERT INTO gathering (location_id, area_num, rank, spot_type_es, spot_type_en, is_random, item_id, pct, min_uses, max_uses) VALUES (?,?,?,?,?,?,?,?,?,?)",
        gather_rows,
    )
    print(f"[Gathering] {len(gather_rows)} gathering spot drop entries")

    # -----------------------------------------------------------------------
    # 9. QUESTS (VILLAGE, CITY/ONLINE, ARENA) + MONSTERS + REWARDS
    # -----------------------------------------------------------------------
    def cstr_slice(buf, start, end):
        raw = buf[start:end].split(b"\x00", 1)[0]
        return clean_text(raw.decode("utf-8", "replace")).replace("\n", " ")

    quest_count = 0
    qmon_rows = []
    qrew_rows = []
    for hub, fn_base in [("village", "quest00"), ("city", "quest01"), ("arena", "quest03")]:
        qs_es = parse_momo(f"{DATA_ROOT}/files/05/{fn_base}_spa.bin")
        qs_en = parse_momo(f"{DATA_ROOT}/files/05/{fn_base}_eng.bin")
        for idx in range(len(qs_es)):
            qe = qs_es[idx]
            qn = qs_en[idx] if idx < len(qs_en) else qe
            if len(qe) < 0x3A0:
                continue
            qid = struct.unpack(">H", qe[0x2C:0x2E])[0]
            nm_es = cstr_slice(qe, 0x00, 0x2C)
            nm_en = cstr_slice(qn, 0x00, 0x2C)
            goal_es = cstr_slice(qe, 0x2E, 0x88)
            goal_en = cstr_slice(qn, 0x2E, 0x88)
            stars = qe[0x8A]
            qmap = qe[0x8B]
            suba_es = cstr_slice(qe, 0x8C, 0xB5)
            suba_en = cstr_slice(qn, 0x8C, 0xB5)
            subb_es = cstr_slice(qe, 0xB5, 0xDE)
            subb_en = cstr_slice(qn, 0xB5, 0xDE)
            time_lim = qe[0x13B]
            client_es = cstr_slice(qe, 0x19A, 0x1C9)
            client_en = cstr_slice(qn, 0x19A, 0x1C9)
            desc_es = cstr_slice(qe, 0x1C9, 0x300)
            desc_en = cstr_slice(qn, 0x1C9, 0x300)
            fee, rew_z, suba_z, subb_z, hrp = struct.unpack(">5I", qe[0x348:0x35C])

            cur.execute(
                """INSERT INTO quests (
                    quest_id, hub, stars, name_es, name_en, goal_es, goal_en,
                    sub_a_es, sub_a_en, sub_b_es, sub_b_en, client_es, client_en,
                    desc_es, desc_en, location_id, time_limit, fee, reward_zenny,
                    sub_a_zenny, sub_b_zenny, hrp
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                (
                    qid, hub, stars, nm_es, nm_en, goal_es, goal_en,
                    suba_es, suba_en, subb_es, subb_en, client_es, client_en,
                    desc_es, desc_en, qmap, time_lim, fee, rew_z, suba_z, subb_z, hrp,
                ),
            )
            quid = cur.lastrowid
            quest_count += 1

            # Large monsters (+0x314, 3 x 8B)
            large_set = set()
            for k in range(3):
                mid = qe[0x314 + k * 8]
                present = qe[0x314 + k * 8 + 3]
                if present == 1 and mid > 0 and mid < 41:
                    large_set.add(mid)
                    qmon_rows.append((quid, mid, 1))

            # Small monsters from spawn tables (+0x4B8)
            if len(qe) >= 0x4C4:
                tables = struct.unpack(">I", qe[0x4B8:0x4BC])[0]
                small_set = set()
                for t in range(min(tables, 32)):
                    at = 0x4C4 + t * 8
                    if at + 8 > len(qe):
                        break
                    sp_off, sp_bytes = struct.unpack(">II", qe[at : at + 8])
                    for b in range(0, sp_bytes, 0x30):
                        s = 0x4B8 + sp_off + b
                        if s + 4 > len(qe):
                            break
                        smid = struct.unpack(">I", qe[s : s + 4])[0]
                        if 0 < smid < 40 and smid not in large_set and smid not in (35, 37, 38, 39):
                            small_set.add(smid)
                for smid in sorted(small_set):
                    qmon_rows.append((quid, smid, 0))

            # Reward tables: Main A (+0x39C), Main B (+0x3C8), Sub A (+0x3FC), Sub B (+0x45C)
            if len(qe) >= 0x4B8:
                for rtype, roff in [("A", 0x39C), ("B", 0x3C8), ("SubA", 0x3FC), ("SubB", 0x45C)]:
                    # Also check if header before +0x39C is guaranteed item or direct entries:
                    # Verified on V[9]: +0x39C has {iid, qty, pct} summing to 100%!
                    for iid, qty, pct in read_zero_reward_table(qe, roff):
                        qrew_rows.append((quid, rtype, iid, qty, pct))

    cur.executemany("INSERT INTO quest_monsters (quest_uid, monster_id, is_large) VALUES (?,?,?)", qmon_rows)
    cur.executemany("INSERT INTO quest_rewards (quest_uid, row_type, item_id, qty, pct) VALUES (?,?,?,?,?)", qrew_rows)
    print(f"[Quests] {quest_count} quests, {len(qmon_rows)} monster links, {len(qrew_rows)} reward entries")

    cur.executescript(INDEX_SQL)
    conn.commit()

    # -----------------------------------------------------------------------
    # Sanity Verification on User's Favorite Items & Monsters!
    # -----------------------------------------------------------------------
    print("\n=== SANITY CHECKS ===")
    for q_term in ["Piedra fuego", "Escarabajo raro", "Garra de Wyvern", "Rubí Rathalos"]:
        row = cur.execute("SELECT id, name_es, name_en, rarity, sell_price FROM items WHERE name_es LIKE ? LIMIT 1", (f"%{q_term}%",)).fetchone()
        if not row:
            print(f"  MISSING: {q_term}")
            continue
        iid = row[0]
        md = cur.execute("SELECT COUNT(*) FROM monster_drops WHERE item_id=?", (iid,)).fetchone()[0]
        ga = cur.execute("SELECT COUNT(*) FROM gathering WHERE item_id=?", (iid,)).fetchone()[0]
        qr = cur.execute("SELECT COUNT(*) FROM quest_rewards WHERE item_id=?", (iid,)).fetchone()[0]
        wu = cur.execute("SELECT COUNT(*) FROM weapon_materials WHERE item_id=?", (iid,)).fetchone()[0]
        au = cur.execute("SELECT COUNT(*) FROM armor_materials WHERE item_id=?", (iid,)).fetchone()[0]
        print(f"  Item [{iid}] {row[1]} / {row[2]} (R{row[3]}, {row[4]}z): mon_drops={md}, gather={ga}, quest_rew={qr}, weap_use={wu}, armor_use={au}")

    # Check Rathalos drops + hitzones
    rm = cur.execute("SELECT id, name_es, base_hp FROM monsters WHERE name_es='Rathalos'").fetchone()
    rhz = cur.execute("SELECT COUNT(*) FROM monster_hitzones WHERE monster_id=?", (rm[0],)).fetchone()[0]
    rdr = cur.execute("SELECT rank, method, COUNT(*) FROM monster_drops WHERE monster_id=? GROUP BY rank, method", (rm[0],)).fetchall()
    print(f"  Monster Rathalos (HP={rm[2]}): hitzones={rhz}, drops={rdr}")

    conn.close()
    sz_kb = os.path.getsize(OUT_DB) / 1024.0
    print(f"\nBuilt {OUT_DB} ({sz_kb:.1f} KiB) successfully!")


if __name__ == "__main__":
    main()
