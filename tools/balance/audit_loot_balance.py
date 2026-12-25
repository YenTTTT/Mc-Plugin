"""Read-only loot audit. Requires PyYAML; writes CSV/JSON reports only to --output.

Models candidate-pool eligibility and reward expectation, not live spawn throughput,
actual TTK, trading markets, or third-party rewards. Formula snapshot: Lv.1-60 v2.
"""
from __future__ import annotations

import argparse
import collections
import csv
import hashlib
import json
import math
from pathlib import Path
import random
import re
import statistics

import yaml

REPO = Path(__file__).resolve().parents[2]
THEMES = ("plains", "forest", "desert", "swamp", "cave", "ice", "mountain", "nether", "ocean", "end")
EXCLUDED = {"event-only", "summon-only"}
SPLITS = {"magma_core_small", "magma_core_medium"}


def load(path):
    return yaml.safe_load(Path(path).read_text(encoding="utf-8-sig")) or {}


def templates(root):
    mobs, locations = {}, {}
    for path in sorted((root / "mobs/types").glob("*.yml")):
        for key, data in load(path).items():
            if not isinstance(data, dict):
                continue
            if key in mobs:
                raise ValueError(f"Duplicate mob definition requires runtime-order review: {key}")
            mobs[key], locations[key] = data, path.relative_to(root).as_posix()
    return mobs, locations


def bounds(data):
    span = data.get("level-range", {})
    return span.get("min", 1), span.get("max", 1)


def natural(key, data):
    tags = set(data.get("tags", []))
    return (not data.get("boss", False) and not tags & EXCLUDED and key not in SPLITS
            and bool(tags & (set(THEMES) | {"snow"})) and bounds(data)[0] <= 60)


def wilderness(data):
    tags = set(data.get("tags", []))
    return bool(data.get("boss")) and "wilderness-boss" in tags and not tags & EXCLUDED and bounds(data)[0] <= 60


def exp(data, level):
    value = data.get("exp", 0)
    return value.get("base", 0) + level * value.get("per-level", 0) if isinstance(value, dict) else value


def role(key, data):
    tags = data.get("tags", [])
    if "group-boss" in tags:
        return "GROUP_BOSS"
    if data.get("boss"):
        return "WILDERNESS_BOSS"
    return "ELITE" if "elite" in tags or "elite" in key else "NORMAL"


def reference_dps(level):
    # InitialBalanceModel.referenceDps: balanced allocation, sword, reference gear,
    # 80% accuracy and default 5%/1.5 criticals. Not player telemetry.
    primary = math.floor(3 * (level - 1) * .6) + math.floor(.4 * (level - 1))
    return (8 + .45 * (level - 1) + .25 * primary) * 1.6 * .8 * 1.025


def amount(value):
    parts = str(value).split("-")
    lo, hi = (int(parts[0]), int(parts[-1]))
    if lo < 0 or hi < lo:
        raise ValueError(f"Invalid drop quantity: {value}")
    return (lo + hi) / 2


def export(path, rows):
    if not rows:
        return
    with path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)


def simulate_materials(shapes, config, samples):
    rng = random.Random(20261025)
    targets = {k: collections.Counter("".join(v)) for k, v in shapes.items()}
    full = collections.Counter()
    for k in ("SWORD", "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "RING", "NECKLACE"):
        full.update(targets[k])
    targets = {"STAFF": targets["STAFF"], "SWORD": targets["SWORD"], "SEVEN_ITEM_SET": full}
    rows = []
    chances = config["drops"]
    if any(chances[k] <= 0 for k in ("essence-chance", "binding-chance", "boss-core-chance")):
        raise ValueError("Material simulation requires positive drop chances; disabled inputs cannot reach every recipe")
    for mode in ("T1_T3_IRON_NOT_MODELED", "T4_T7_THEMED_BOSS_FIRST"):
        for name, target in targets.items():
            normals, bosses = [], []
            for _ in range(samples):
                m = b = c = n = boss_count = 0
                if mode.startswith("T4"):
                    while c < target["C"]:
                        boss_count += 1
                        if rng.random() < chances["essence-chance"]:
                            m += rng.randint(3, 5)
                        if rng.random() < chances["binding-chance"]:
                            b += rng.randint(2, 4)
                        if rng.random() < chances["boss-core-chance"]:
                            c += rng.randint(1, 2)
                while m < target["M"] or b < target["B"]:
                    n += 1
                    if rng.random() < chances["essence-chance"]:
                        m += rng.randint(1, 2)
                    if rng.random() < chances["binding-chance"]:
                        b += 1
                normals.append(n)
                bosses.append(boss_count)
            normals.sort()
            bosses.sort()
            rows.append(dict(mode=mode, target=name, essence=target["M"], binding=target["B"], iron_or_core=target["C"],
                             normal_kills_mean=round(statistics.mean(normals), 4), normal_kills_p90=normals[math.ceil(.9*samples)-1],
                             boss_kills_mean=round(statistics.mean(bosses), 4), boss_kills_p90=bosses[math.ceil(.9*samples)-1],
                             samples=samples, seed=20261025))
    return rows


def main():
    parser = argparse.ArgumentParser(__doc__)
    parser.add_argument("--config-root", type=Path, default=REPO / "src/main/resources/config")
    parser.add_argument("--output", type=Path, default=REPO / "docs/data/loot_audit")
    parser.add_argument("--samples", type=int, default=50000)
    args = parser.parse_args()
    if not 1000 <= args.samples <= 1000000:
        parser.error("samples must be 1000..1000000")
    root, output = args.config_root.resolve(), args.output.resolve()
    if output == root or root in output.parents:
        parser.error("Output must be outside the input config tree")
    output.mkdir(parents=True, exist_ok=True)
    mobs, locations = templates(root)
    source_mobs, _ = templates(REPO / "src/main/resources/config")
    crafting = load(root / "crafting_progression.yml")
    spawner = load(root / "mob_spawner.yml")
    merchant_tiers = sorted((int(k), v) for k, v in crafting["tiers"].items())

    weapons = {k: v for p in sorted((root / "weapons/types").glob("*.yml")) for k, v in load(p).items() if isinstance(v, dict)}
    armors = load(root / "equipment/armors.yml")["armors"]
    accessories = load(root / "equipment/accessories.yml")["accessories"]
    mob_rows, drop_rows = [], []
    for key, data in mobs.items():
        low, high = bounds(data)
        l = max(1, min(60, (low + min(60, high)) // 2))
        drops = data.get("drops", {})
        goods = {d["material"]: d["chance"] * amount(d.get("amount", 1)) for d in drops.get("vanilla-items", [])}
        mob_rows.append(dict(mob_id=key, config=locations[key], name=data.get("name", key), min_level=low, max_level=high,
                             natural_candidate=natural(key, data), wilderness_candidate=wilderness(data), role=role(key, data),
                             representative_level=l, raw_rpg_xp=exp(data, l), same_level_normal_rank_xp=max(1, int(exp(data,l))),
                             same_level_boss_rank_xp=max(1, int(exp(data,l)*5)), diamonds_per_kill=goods.get("DIAMOND",0),
                             emeralds_per_kill=goods.get("EMERALD",0), tags=";".join(data.get("tags", []))))
        for kind, field, id_key in (("weapon", "custom-weapons", "weapon-key"), ("equipment", "custom-equipment", "equipment-key")):
            for drop in drops.get(field, []):
                item = drop[id_key]
                pool = weapons if kind == "weapon" else armors if drop.get("type", "accessory") == "armor" else accessories
                definition = pool.get(item)
                raw_level = None if definition is None else (definition.get("limits", {}).get("required-level", definition.get("min-level",0))
                             if kind == "weapon" else definition.get("required_level",1))
                chance = drop.get("chance", .01)
                if not 0 <= chance <= 1:
                    raise ValueError(f"Invalid probability: {key}/{item}")
                drop_rows.append(dict(mob=key, item=item, type=kind, chance=chance, valid_reference=definition is not None,
                                      natural_source=natural(key,data), wilderness_source=wilderness(data), raw_required_level=raw_level,
                                      mean_kills=round(1/chance,3) if chance else "infinite",
                                      kills_95pct=math.ceil(math.log(.05)/math.log1p(-chance)) if 0 < chance < 1 else 1 if chance else "infinite"))

    pool_rows = []
    for level in range(1,61):
        elite_chance = min(.07, min(.07,max(0,spawner["tiers"]["elite"]["chance"])) + level//10*.01)
        for theme in THEMES:
            if theme == "nether" and level < 30 or theme == "end" and level < 50:
                continue
            for time in ("day", "night"):
                candidates = [(key,data) for key,data in mobs.items() if natural(key,data) and bounds(data)[0] <= level <= bounds(data)[1]
                              and (theme in data.get("tags",[]) or theme == "ice" and "snow" in data.get("tags",[]))
                              and data.get("spawn-time","all") in ("all", time)]
                if not candidates:
                    continue
                rewards = [max(1,int(exp(d,level))) for k,d in candidates]
                mean = statistics.mean(rewards)
                mix = statistics.mean((1-elite_chance)*max(1,int(exp(d,level)))+elite_chance*max(1,int(exp(d,level)*2.5)) for k,d in candidates)
                pool_rows.append(dict(level=level, theme=theme, time=time, count=len(candidates), xp_min=min(rewards), xp_mean=round(mean,4),
                                      xp_max=max(rewards), xp_mean_with_random_elites=round(mix,4),
                                      same_level_kills_per_level_ratio=round(level*100/mix,4),
                                      min_mob=candidates[rewards.index(min(rewards))][0], max_mob=candidates[rewards.index(max(rewards))][0]))

    java = (REPO / "src/main/java/com/customrpg/crafting/CraftingCatalog.java").read_text(encoding="utf-8")
    shapes = {k:re.findall(r'"([ MBC]{3})"',s) for k,name,s in re.findall(r'(\w+)\("([^"]+)",\s*((?:"[ MBC]{3}"(?:,\s*)?)+)\)',java)}
    assert len(shapes)==14, "Recipe shape parser must be checked after Java enum edits"
    material_rows = simulate_materials(shapes,crafting,args.samples)
    boss_rows = []
    for level in (8,18,28,38,48,58,60):
        normal_hp = reference_dps(level)*5
        base_hp = normal_hp*14*.8
        modified_hp = min(1024,base_hp)*spawner["tiers"]["boss"]["stat-multiplier"]
        xp = (30+8*level)*5
        boss_rows.append(dict(level=level, base_role_hp=round(base_hp,4), post_spawn_boss_hp=round(modified_hp,4),
                              role_dr=.2, reference_ttk_seconds=round(modified_hp/.8/reference_dps(level),4),
                              same_level_xp=xp, own_level_fraction=round(xp/(100*level),4)))
    gear_counts=collections.Counter(r["type"] for r in drop_rows if r["natural_source"] or r["wilderness_source"])
    possible_items={r["item"] for r in drop_rows if r["valid_reference"] and (r["natural_source"] or r["wilderness_source"])}
    non_natural_items={r["item"] for r in drop_rows if r["valid_reference"]}-possible_items
    summary=dict(config_root=str(root), formula_snapshot="InitialBalanceModel v2 Lv1-60; static candidate pools, not live telemetry",
                 mob_count=len(mobs), source_mob_count=len(source_mobs), natural_candidate_count=sum(natural(k,d) for k,d in mobs.items()),
                 wilderness_candidate_count=sum(wilderness(d) for d in mobs.values()),
                 above_cap_mobs=[k for k,d in mobs.items() if bounds(d)[0]>60],
                 no_environment_tags=[k for k,d in mobs.items() if not d.get("tags")],
                 config_difference=[k for k in sorted(source_mobs.keys()|mobs.keys()) if source_mobs.get(k)!=mobs.get(k)],
                 invalid_references=[r for r in drop_rows if not r["valid_reference"]],
                 naturally_sourced_legacy_gear=len(possible_items), legacy_gear_without_natural_source=len(non_natural_items),
                 legacy_gear_without_natural_source_ids=sorted(non_natural_items),
                 reachable_drop_rows_by_type=dict(gear_counts), crafting_material_simulation=material_rows,
                 wilderness_boss_model=boss_rows,
                 input_sha256={p.relative_to(root).as_posix():hashlib.sha256(p.read_bytes()).hexdigest()
                               for p in sorted(root.rglob("*.yml")) if p.is_file() and ("mobs/types" in p.as_posix()
                               or p.name in ("crafting_progression.yml","world_zones.yml","mob_spawner.yml","wilderness_bosses.yml","potions.yml"))})
    export(output/"mobs.csv",mob_rows)
    export(output/"item_drops.csv",drop_rows)
    export(output/"level_pools.csv",pool_rows)
    export(output/"material_costs.csv",material_rows)
    (output/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(json.dumps({k:v for k,v in summary.items() if k in {"mob_count","source_mob_count","natural_candidate_count","wilderness_candidate_count","naturally_sourced_legacy_gear","legacy_gear_without_natural_source","crafting_material_simulation","wilderness_boss_model"}},ensure_ascii=True,indent=2))


if __name__ == "__main__":
    main()
