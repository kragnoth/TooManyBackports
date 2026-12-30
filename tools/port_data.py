#!/usr/bin/env python3
"""Converts data packs and resource packs between 26.1.2 and 26.4. Works on any mod folder, needs only Python.

  python3 port_data.py <mod folder>                show what would change (default: nothing is written)
  python3 port_data.py <mod folder> --apply        write the files, move renamed folders
  python3 port_data.py <mod folder> --reverse      26.4 -> 26.1.2, where nothing gets lost

It looks for data/<namespace>/ and assets/<namespace>/ anywhere below the folder, but not in build/, .git/ and the like.
Things it can't convert are listed as file:line with a link into pitfalls.md; everything else in such a file is still converted.
Commit first: the way back is git. Convert each file only once: a second run changes nothing except
cooking times in blasting and smoking recipes, which it would double again.
"""
import argparse
import json
import re
import sys
from collections import Counter
from pathlib import Path

from porting_data import SKIP_DIRS

FORMATS = json.loads((Path(__file__).resolve().parent.parent / "data" / "formats.json").read_text("utf-8"))
LOOT = ("loot_table", "predicate", "item_modifier", "advancement", "enchantment", "enchantment_provider", "villager_trade", "loot_modifiers")
CAN_SHEAR = {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}}
CAN_SILK_TOUCH = {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}
NAMED = {"minecraft:tool/can_shear": CAN_SHEAR, "minecraft:tool/can_silk_touch": CAN_SILK_TOUCH}
# fields that hold an entity predicate (inside conditions, triggers and other entity predicates)
ENTITY = {"source_entity", "direct_entity", "vehicle", "passenger", "targeted_entity", "looking_at", "entity_struck"}
RAW = {"components", "custom_data", "nbt", "tag_nbt", "neoforge:conditions", "display", "description", "minecraft:components", "minecraft:nbt"}  # copied as they are
# what a tree of 26.1.2 has below its trunk; 26.4 has a file for it
SOIL = {"type": "minecraft:rule_based", "rules": [{"if_true": {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_block_tag", "tag": "minecraft:cannot_replace_below_tree_trunk"}}, "then": "minecraft:dirt"}]}
OLD_SOIL = {"type": "minecraft:rule_based_state_provider", "rules": [{"if_true": SOIL["rules"][0]["if_true"], "then": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:dirt"}}}]}
CATEGORIES = ("ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature", "water_ambient", "water_creature")
STATE_FIELDS = {"state", "output_state", "block_state", "default_fluid", "default_state", "data", "states", "low_states", "high_states", "inner_placements", "valid_base_block", "stem_state", "hat_state", "decor_state", "contents", "rim", "target"}
PROVIDER_FIELDS = tuple(FORMATS["provider_fields"])


def ns(text):
    return text if not isinstance(text, str) or ":" in text else "minecraft:" + text


def short(text):
    return text.removeprefix("minecraft:") if isinstance(text, str) else text


def whole(v):
    """2.0 -> 2: fields that want a whole number refuse the other form in 26.4"""
    return int(v) if isinstance(v, float) and v.is_integer() else v


def old_condition(n):
    """A condition as 26.1.2 writes it. In 26.4 `condition` is a field of pools, entries and modifiers and may hold a plain ID."""
    return isinstance(n, dict) and isinstance(n.get("condition"), str) and not {"type", "rolls", "entries", "items", "modifier"} & set(n)


def listed(v):
    return v if isinstance(v, list) else [v]


class Converter:
    """One file. `notes` collects (text to look for, message, anchor in pitfalls.md)."""

    def __init__(self, folder, reverse=False):
        self.folder, self.reverse, self.notes = folder, reverse, []
        self.loot = folder.split("/")[0] in LOOT
        self.world = folder.startswith("worldgen/")
        self.states = folder in ("worldgen/configured_feature", "worldgen/feature", "worldgen/placed_feature", "worldgen/processor_list")

    def note(self, word, message, anchor):
        if (word, message, anchor) not in self.notes:
            self.notes.append((word, message, anchor))

    # ---- entry points

    def convert(self, data):
        top = self.folder.split("/")[0]
        handler = getattr(self, ("old_" if self.reverse else "new_") + self.folder.replace("/", "_"), None)
        if self.loot:
            data = self.loot_file(data)
        elif self.world or top in ("neoforge",):
            data = self.walk(data, None)
        if handler:
            data = handler(data)
        return self.ids(data)

    def ids(self, node, key=None):
        """Renamed tags, wherever a #tag is written, or a plain ID in a field called tag."""
        if isinstance(node, dict):
            return {k: self.ids(v, k) for k, v in node.items()}
        if isinstance(node, list):
            return [self.ids(v, key) for v in node]
        if isinstance(node, str) and (node.startswith("#minecraft:") or key in ("tag", "destination")):
            sign, name = ("#", node[1:]) if node[0] == "#" else ("", node)
            names = FORMATS["tag_ids"] if not self.reverse else {b: a for a, b in FORMATS["tag_ids"].items()}
            if name in names:
                return sign + names[name]
            if not self.reverse and name in FORMATS["tag_ids_manual"]:
                self.note(name, f"the tag {name} is gone: {FORMATS['tag_ids_manual'][name]}", "tags")
        return node

    # ---- block states, also inside loot tables and enchantments

    def state(self, node):
        if not self.reverse:
            props = node.get("Properties")
            return {"id": node["Name"], "properties": props} if props else node["Name"]
        return {"Name": node["id"], **({"Properties": node["properties"]} if node.get("properties") else {})}

    # ---- loot tables, conditions, item modifiers, advancements

    def loot_file(self, data):
        top = self.folder.split("/")[0]
        if top == "advancement" and isinstance(data, dict):
            return {k: {n: self.criterion(c) for n, c in v.items()} if k == "criteria" else v for k, v in data.items()}
        if top == "predicate":
            if isinstance(data, list):
                return self.condition(data)
            if self.reverse and data.get("type") == "minecraft:all_of":
                pass
            return self.condition(data)
        if top == "item_modifier":
            return [self.walk(f, "functions") for f in data] if isinstance(data, list) else self.walk(data, "functions")
        return self.walk(data, None)

    def criterion(self, c):
        fields = c.get("conditions")
        if not isinstance(fields, dict):
            return c
        names = FORMATS["trigger_fields"].get(short(ns(c.get("trigger", ""))), {})
        if self.reverse:
            names = {b: a for a, b in names.items()}
        out = {}
        for k, v in fields.items():
            name = names.get(k, k)
            if self.reverse and k in names and isinstance(v, (list,)) or self.reverse and k in names and isinstance(v, str) and v.startswith("#"):
                self.note(k, f"{name} takes a single ID in 26.1.2", "trigger-fields")
            if isinstance(v, list) and v and old_condition(v[0]):
                v = self.condition(v)
            elif self.reverse and k == "victims" and isinstance(v, list):
                v = [[self.condition(x)] if self.is_condition(k, x) else self.walk(x, k) for x in v]
            elif self.reverse and isinstance(v, (dict, str)) and self.is_condition(k, v):
                v = self.condition(v)
                v = v["terms"] if v.get("condition") == "minecraft:all_of" else [v]
            elif k in ("player", "entity", "zombie", "villager", "parent", "partner", "child", "projectile", "bystander", "lightning", "shooter", "source") and isinstance(v, dict) and "condition" not in v and not self.reverse and not self.is_condition(k, v):
                v = {"type": "minecraft:entity_properties", "entity": "this", "predicate": self.entity(v)}  # the short form
            else:
                v = self.walk(v, k)
            out[name] = v
        if self.reverse and "state" in out and short(ns(c.get("trigger", ""))) == "bee_nest_destroyed":
            self.note("state", "bee_nest_destroyed has no state in 26.1.2", "trigger-fields")
        return {**c, "conditions": out}

    def is_condition(self, key, v):
        """26.4: does this trigger field hold a loot condition?"""
        return isinstance(v, dict) and isinstance(v.get("type"), str) and (short(v["type"]) in FORMATS["loot_conditions"]) and key != "damage"

    def condition(self, node):
        """One condition, or a list of them going forward."""
        if not self.reverse:
            if isinstance(node, list):
                return self.condition(node[0]) if len(node) == 1 else {"type": "minecraft:all_of", "terms": [self.condition(n) for n in node]}
            if not old_condition(node):
                return node
            for name, same in NAMED.items():
                if node == same:
                    return name
            kind = short(ns(node["condition"]))
            rest = {k: v for k, v in node.items() if k != "condition"}
            if kind == "reference":
                return rest["name"]
            if kind == "block_state_property":
                return {"type": "minecraft:match_block", "blocks": rest["block"], **({"state": rest["properties"]} if rest.get("properties") else {})}
            if kind == "value_check":
                self.note("value_check", "value_check became int_value_check and float_value_check; int was assumed", "loot")
                return {"type": "minecraft:int_value_check", **{("test" if k == "range" else k): self.walk(v, k) for k, v in rest.items()}}
        else:
            if isinstance(node, str):
                return NAMED.get(node) or {"condition": "minecraft:reference", "name": node}
            if isinstance(node, list):
                return {"condition": "minecraft:all_of", "terms": [self.condition(n) for n in node]}
            if not isinstance(node, dict) or "type" not in node:
                return node
            kind = short(ns(node["type"]))
            rest = {k: v for k, v in node.items() if k != "type"}
            if kind == "match_block":
                block = rest.get("blocks")
                if not isinstance(block, str) or block.startswith("#") or set(rest) - {"blocks", "state"}:
                    self.note("match_block", "match_block with a tag, a list or more fields has no counterpart in 26.1.2", "loot")
                return {"condition": "minecraft:block_state_property", "block": block, **({"properties": rest["state"]} if "state" in rest else {})}
            if kind in ("int_value_check", "float_value_check"):
                return {"condition": "minecraft:value_check", **{("range" if k == "test" else k): self.walk(v, k) for k, v in rest.items()}}
        out = {}
        for k, v in rest.items():
            if k == "predicate" and kind == "entity_properties":
                v = self.entity(v)
            elif k == "terms":
                v = [self.condition(t) for t in v] if isinstance(v, list) else v
            elif k == "term":
                v = self.condition(v)
            else:
                v = self.walk(v, k)
            out[k] = v
        known = node["type" if self.reverse else "condition"]
        return {("condition" if self.reverse else "type"): known, **out}

    def entity(self, node):
        if not isinstance(node, dict):
            return node
        out = {}
        for k, v in node.items():
            k = short(k)
            if not self.reverse:
                if k == "type":
                    out["minecraft:entity_type"] = v
                elif k == "type_specific":
                    kind = short(ns(v["type"]))
                    kind = {"slime": "cube_mob"}.get(kind, kind)
                    out[f"minecraft:type_specific/{kind}"] = {a: self.sub(a, b) for a, b in v.items() if a != "type"}
                else:
                    out[ns(k)] = self.sub(k, v)
            else:
                if k == "entity_type":
                    out["type"] = v
                elif k.startswith("type_specific/"):
                    if "type_specific" in out:
                        self.note("type_specific", "26.1.2 allows only one type_specific", "advancements")
                    kind = {"cube_mob": "slime"}.get(k[14:], k[14:])
                    out["type_specific"] = {"type": ns(kind), **{a: self.sub(a, b) for a, b in v.items()}}
                else:
                    if k not in FORMATS["entity_predicate_fields"]:
                        self.note(k, f"26.1.2 has no {k} in entity predicates and would ignore it", "entity-type-key")
                    out[k] = self.sub(k, v)
        return out

    def sub(self, k, v):
        return self.entity(v) if k in ENTITY else self.walk(v, k)

    def function(self, node):
        if not self.reverse:
            if isinstance(node, str):
                return node
            if "function" not in node:
                return self.fields(node)
            kind = short(ns(node["function"]))
            rest = {k: v for k, v in node.items() if k != "function"}
            if kind == "reference" and not rest.get("conditions"):
                return rest["name"]
            if kind == "reference":
                self.note(rest["name"], "a reference with conditions: put it in a sequence with the condition", "loot")
            if kind == "exploration_map" and "destination" not in rest:
                rest["destination"] = "#minecraft:on_treasure_maps"  # was the default
            if kind == "limit_count" and isinstance(rest.get("limit"), (int, float)):
                rest["limit"] = {"min": whole(rest["limit"]), "max": whole(rest["limit"])}
            if kind == "set_loot_table":
                rest["loot_table_id"] = rest.pop("name", None)
                if rest.pop("type", None):
                    self.note("set_loot_table", "check the block entity type of set_loot_table by hand", "loot")
            return self.loot_node({"type": node["function"], **self.fields(rest)}, kind)
        if isinstance(node, str):
            return {"function": "minecraft:reference", "name": node}
        rest = {k: v for k, v in node.items() if k != "type"}
        kind = short(ns(node["type"]))
        if kind == "set_loot_table":
            self.note("set_loot_table", "26.1.2 needs the block entity type and calls the table name", "loot")
        return {"function": node["type"], **self.loot_node(self.fields(rest), kind)}

    def fields(self, node):
        return {n: w for k, v in node.items() for n, w in self.field(k, v)}

    def field(self, k, v):
        """One field of a loot table, entry or modifier -> the fields it becomes."""
        if k in RAW:
            return [(k, v)]
        if not self.reverse:
            if k == "conditions" and isinstance(v, list):
                return [("condition", self.condition(v))] if v else []
            if k in ("rolls", "bonus_rolls", "count") and re.search(r"\d\.(?!0\b)\d", json.dumps(v)):
                self.note(k, f"{k} has to be a whole number in 26.4, also inside a number provider", "loot")
            if k in ("functions", "given_item_modifiers", "modifiers") and isinstance(v, list) and all(isinstance(f, dict) and "function" in f for f in v):
                name = {"functions": "modifier", "given_item_modifiers": "given_item_modifier"}.get(k, k)
                return [(name, [self.function(f) for f in v])] if v or k == "modifiers" else []
            if k in ("on_fail", "on_pass", "modifier") and isinstance(v, (dict, list)):
                done = [self.function(f) for f in listed(v)]
                return [(k, done if isinstance(v, list) else done[0])]
        else:
            if k == "condition":
                done = self.condition(v)
                return [("conditions", done["terms"] if done.get("condition") == "minecraft:all_of" else [done])]
            if k in ("modifier", "given_item_modifier") and isinstance(v, (dict, list, str)):
                return [({"modifier": "functions"}.get(k, "given_item_modifiers"), [self.function(f) for f in listed(v)])]
            if k in ("on_fail", "on_pass"):
                return [(k, [self.function(f) for f in v] if isinstance(v, list) else self.function(v))]
        return [(k, self.walk(v, k))]

    def walk(self, node, key):
        if isinstance(node, list):
            if self.loot and not self.reverse and node and all(old_condition(n) for n in node):
                return self.condition(node)
            return [self.walk(n, key) for n in node]
        if not isinstance(node, dict):
            if self.reverse and isinstance(node, str) and (key == "block_state" or self.states and (key in STATE_FIELDS or (key or "").endswith(PROVIDER_FIELDS))):
                if short(node) in FORMATS["named_state_providers"]:
                    if node == "minecraft:soil_beneath_tree":
                        return OLD_SOIL
                    self.note(node, "named state providers don't exist in 26.1.2, write the provider out", "trunk-below")
                    return node
                return self.provided({"Name": node}, key)
            if self.loot and key in FORMATS["whole_number_fields"]:
                return whole(node)
            return node
        if key in ENTITY and self.loot:
            return self.entity(node)
        if self.loot and not self.reverse and old_condition(node):
            return self.condition(node)
        if self.loot and self.reverse and key in ("requirements", "merchant_predicate"):
            return self.condition(node)
        if self.loot and not self.reverse and isinstance(node.get("function"), str):
            return self.function(node)
        if not self.reverse and set(node) <= {"Name", "Properties"} and isinstance(node.get("Name"), str):
            return self.state(node)
        kind = node.get("type")
        kind = short(ns(kind)) if isinstance(kind, str) else None
        if not self.reverse and kind == "simple_state_provider":
            return self.walk(node["state"], "state")
        if self.reverse and self.is_state(node) and (self.world or key == "block_state"):
            return self.provided(self.state(node), key)
        node = self.fields(node) if self.loot else {k: self.walk(v, k) for k, v in node.items()}
        providers = FORMATS["state_providers"] if not self.reverse else {b: a for a, b in FORMATS["state_providers"].items()}
        if kind in providers and (key or "").endswith(PROVIDER_FIELDS):
            node["type"] = "minecraft:" + providers[kind]
        if kind == "matching_fluids":
            node = self.fluids(node)
        if not self.reverse and kind == "rule_based_state_provider" and node == SOIL:
            return "minecraft:soil_beneath_tree"
        if self.loot:
            return self.loot_node(node, kind)
        return self.world_node(node, kind, key)

    def loot_node(self, node, kind):
        if not self.reverse:
            if kind == "sum" and "summands" in node:
                node = {("inputs" if k == "summands" else k): v for k, v in node.items()} | {"type": "minecraft:add"}
            elif kind == "tag" and isinstance(node.get("name"), str):
                node = {("items" if k == "name" else k): ("#" + v if k == "name" else v) for k, v in node.items()}
            if kind == "score" and "scale" in node:
                self.note(node["type"], "score has no scale any more, multiply with mul", "loot")
            if kind == "enchantment_level":
                self.note(node["type"], "enchantment_level is a fraction provider; as a count it needs from_float around it", "loot")
            if kind == "exploration_map" and isinstance(node.get("destination"), str) and node["destination"][0] != "#":
                node = {**node, "destination": "#" + node["destination"]}
            if set(node) == {"id", "expected"} and isinstance(node["id"], str) and node["id"][0] != "#":
                node = {**node, "id": "#" + node["id"]}
        else:
            if kind == "add" and "inputs" in node:
                node = {("summands" if k == "inputs" else k): v for k, v in node.items()} | {"type": "minecraft:sum"}
            elif kind in FORMATS["new_number_providers"]:
                self.note(node["type"], f"the number provider {kind} doesn't exist in 26.1.2", "loot")
            elif kind == "tag" and isinstance(node.get("items"), str) and node["items"][0] == "#":
                node = {("name" if k == "items" else k): (v[1:] if k == "items" else v) for k, v in node.items()}
            if kind == "exploration_map" and isinstance(node.get("destination"), str):
                if node["destination"][0] != "#":
                    self.note("destination", "26.1.2 only takes a structure tag as destination", "loot")
                node = {**node, "destination": node["destination"].removeprefix("#")}
            if set(node) == {"id", "expected"} and isinstance(node["id"], str):
                if node["id"][0] != "#":
                    self.note(node["id"], "26.1.2 only takes damage type tags here", "loot")
                node = {**node, "id": node["id"].removeprefix("#")}
        return node

    # ---- worldgen

    def is_state(self, node):
        return isinstance(node.get("id"), str) and set(node) <= {"id", "properties"}

    def fluids(self, node):
        """26.1.2 has separate fluids for flowing water and lava, 26.4 a state"""
        found = listed(node.get("fluids", []))
        both = lambda f: f"minecraft:flowing_{short(f)}"
        if not self.reverse:
            keep = [f for f in found if not short(f).startswith("flowing_")]
            flows = [f for f in found if short(f).startswith("flowing_")]
            if not flows and keep and all(short(f) in ("water", "lava") for f in keep):
                return {**node, "state": {"source": "true"}}
            if flows and not all(both(f) in map(ns, flows) for f in keep) or flows and not keep:
                self.note(flows[0], "flowing fluids are a state of the fluid now: \"state\": {\"source\": \"false\"}", "flowing-fluids")
            elif flows:
                return {**node, "fluids": keep if len(keep) > 1 else keep[0]}
        else:
            state = node.get("state")
            node = {k: v for k, v in node.items() if k != "state"}
            if state is None and any(short(f) in ("water", "lava") for f in found):
                return {**node, "fluids": [x for f in found for x in ([f, both(f)] if short(f) in ("water", "lava") else [f])]}
            if state not in (None, {"source": "true"}):
                self.note("matching_fluids", "26.1.2 can't ask for this fluid state", "flowing-fluids")
        return node

    def provided(self, state, key):
        is_provider = (key or "").endswith(PROVIDER_FIELDS) and (self.loot or key != "block_state")
        return {"type": "minecraft:simple_state_provider", "state": state} if is_provider else state

    def world_node(self, node, kind, key):
        if not self.reverse:
            if "config" in node and isinstance(node["config"], dict) and "type" in node and set(node) == {"type", "config"}:
                node = {"type": node["type"], **node["config"]}
                self.feature_type(node, kind)
            if kind == "random_offset":
                spread = node.get("xz_spread", 0)
                node = {"type": "minecraft:offset", **({"x": spread, "y": node.get("y_spread", 0), "z": spread})}
            if set(node) >= {"minCount", "maxCount", "type"}:
                node = self.spawner(node)
        else:
            if kind == "offset" and set(node) <= {"type", "x", "y", "z"}:
                if node.get("x", 0) != node.get("z", 0):
                    self.note("minecraft:offset", "random_offset can't have different values for x and z", "worldgen-data")
                node = {"type": "minecraft:random_offset", "xz_spread": node.get("x", 0), "y_spread": node.get("y", 0)}
            if key == "feature" and "type" in node and self.states:
                node = self.old_worldgen_feature(node)
            if key in ("spawns", "spawners") and set(node) >= {"count", "type"}:
                node = self.spawner(node)
        return node

    def feature_type(self, node, kind):
        if kind in FORMATS["features_gone"]:
            self.note(kind, f"the feature type {kind} is gone: {FORMATS['features_gone'][kind]}", "retired-features")
        if kind in FORMATS["features_changed"]:
            self.note(node["type"], f"{kind} has other fields in 26.4: {FORMATS['features_changed'][kind]}", "changed-features")
        if kind == "root_system":
            node.setdefault("level_test_distance", 0)
            node.setdefault("max_level_deviation", 0)

    def spawner(self, node):
        if not self.reverse:
            low, high = node["minCount"], node["maxCount"]
            count = low if low == high else {"type": "minecraft:uniform", "max_inclusive": high, "min_inclusive": low}
            return {**{k: v for k, v in node.items() if k not in ("minCount", "maxCount")}, "count": count}
        count = node["count"]
        low, high = (count, count) if isinstance(count, int) else (count.get("min_inclusive"), count.get("max_inclusive"))
        if low is None or not isinstance(count, int) and short(count.get("type")) != "uniform":
            self.note("count", "minCount and maxCount can only express a uniform count", "worldgen-data")
            return node
        return {**{k: v for k, v in node.items() if k != "count"}, "minCount": low, "maxCount": high}

    def new_worldgen_configured_carver(self, d):
        self.note("yScale", "carvers were restructured (count, thickness, room_vertical_radius_multiplier; no lava_level, replaceable, debug_settings): compare with the game's cave.json", "carvers")
        return d

    def old_worldgen_feature(self, d):
        if not isinstance(d, dict) or "type" not in d:
            return d
        kind = short(ns(d["type"]))
        if kind in FORMATS["features_new"]:
            self.note(d["type"], f"26.1.2 has no feature type {kind}", "retired-features")
        if kind in FORMATS["features_changed"]:
            self.note(d["type"], f"{kind} has other fields in 26.4: {FORMATS['features_changed'][kind]}", "changed-features")
        return {"type": d["type"], "config": {k: v for k, v in d.items() if k != "type"}}

    def new_worldgen_biome(self, d):
        d = dict(d)
        spawners, costs, chance = d.pop("spawners", None), d.pop("spawn_costs", None), d.pop("creature_spawn_probability", None)
        attributes = dict(d.pop("attributes", {}))
        if spawners is not None:
            # every category is written out, as in the game's files
            attributes["minecraft:gameplay/natural_mob_spawns"] = {"argument": {"spawn_costs": costs or {}, "spawns_by_category": {k: v for k, v in spawners.items() if v}}, "modifier": "overlay"}
        if chance is not None:
            attributes["minecraft:gameplay/creature_world_gen_spawn_probability"] = chance
        return {**({"attributes": attributes} if attributes else {}), **d}

    def old_worldgen_biome(self, d):
        d = dict(d)
        attributes = dict(d.pop("attributes", {}))
        spawns = attributes.pop("minecraft:gameplay/natural_mob_spawns", None)
        chance = attributes.pop("minecraft:gameplay/creature_world_gen_spawn_probability", None)
        out = {**({"attributes": attributes} if attributes else {}), **d, "spawners": {c: [] for c in CATEGORIES}, "spawn_costs": {}}
        if spawns:
            arg = spawns.get("argument", spawns)
            for c, entries in arg.get("spawns_by_category", {}).items():
                out["spawners"][c] = [self.spawner(e) for e in entries]
            out["spawn_costs"] = arg.get("spawn_costs", {})
        if chance is not None:
            out["creature_spawn_probability"] = chance
        return out

    def new_worldgen_noise(self, d):
        self.note("firstOctave", "own noises need their amplitudes checked by hand", "noise-math")
        return d

    def new_worldgen_noise_settings(self, d):
        self.note("surface_rule", "noise settings, surface rules and density functions aren't converted", "worldgen-data")
        return d

    def new_worldgen_density_function(self, d):
        self.note("type", "density functions aren't converted", "worldgen-data")
        return d

    # ---- the rest

    def recipe_time(self, d, factor):
        if isinstance(d, dict) and short(ns(d.get("type", ""))) in ("blasting", "smoking"):
            time = d.get("cookingtime", 100 if factor == 2 else None)
            if isinstance(time, (int, float)):
                d = {**d, "cookingtime": max(1, int(time * factor))}
                if time * factor % 1:
                    self.note("cookingtime", "odd cooking time was rounded", "cooking-time")
        return d

    def new_recipe(self, d):
        if isinstance(d, dict) and short(ns(d.get("type", ""))) in ("smelting", "campfire_cooking") and "cookingtime" not in d:
            d = {**d, "cookingtime": 200 if short(ns(d["type"])) == "smelting" else 100}
        return self.recipe_time(d, 2)

    def old_recipe(self, d):
        if isinstance(d, dict) and short(ns(d.get("type", ""))) == "brewing":
            self.note("brewing", "brewing recipes are code in 26.1.2", "brewing")
        return self.recipe_time(d, 0.5)

    def rename_deep(self, node, names):
        if isinstance(node, dict):
            return {names.get(k, k): self.rename_deep(v, names) for k, v in node.items()}
        return [self.rename_deep(v, names) for v in node] if isinstance(node, list) else node

    def new_dimension_type(self, d):
        return self.rename_deep(d, {"explodes": "destroy_on_use"})

    def old_dimension_type(self, d):
        return self.rename_deep(d, {"destroy_on_use": "explodes"})

    def new_trim_material(self, d):
        d = dict(d)
        name = d.pop("asset_name", None)
        if d.pop("override_armor_assets", None):
            self.note("override_armor_assets", "darker palettes for armour of the same material are trim_overrides in assets/<ns>/equipment now", "trim")
        if name:
            d["palette_id"] = f"{name.partition(':')[0] if ':' in name else 'minecraft'}:trim/{name.rpartition(':')[2]}"
        return d

    def old_trim_material(self, d):
        d = dict(d)
        name = d.pop("palette_id", None)
        if name:
            d["asset_name"] = name.rpartition("/")[2]
            self.note("palette_id", "override_armor_assets has to be added by hand", "trim")
        return d

    def new_neoforge_data_maps_item(self, d):
        return d


# ---- finding and writing files

def split(path):
    """.../data/<ns>/<folder>/<name>.json -> (part before, "data", ns, folders and name)"""
    parts = path.parts
    for i in range(len(parts) - 3, 0, -1):
        if parts[i] in ("data", "assets"):
            return Path(*parts[:i]), parts[i], parts[i + 1], parts[i + 2:]
    return None


def folder_of(rest):
    if rest[0] in ("worldgen", "neoforge", "data_maps") and len(rest) > 2:
        return "/".join(rest[:2])
    return rest[0]


def models(data, reverse, notes):
    """assets/<ns>/models: only `shade` changed"""
    for e in data.get("elements", ()) if isinstance(data, dict) else ():
        if not reverse and e.get("shade") is False:
            del e["shade"]
            e["shade_direction_override"] = "up"
        elif not reverse:
            e.pop("shade", None)
        elif "shade_direction_override" in e:
            if e.pop("shade_direction_override") == "up":
                e["shade"] = False
            else:
                notes.append(("shade_direction_override", "26.1.2 can only turn shading off", "shade"))
    return data


def new_path(rest, reverse, kind, namespace):
    """Where a file lives in the other version."""
    text = "/".join(rest)
    for old, new in FORMATS["folders"][kind].items():
        a, b = (new, old) if reverse else (old, new)
        if text.startswith(a + "/"):
            return tuple((b + text[len(a):]).split("/"))
    if kind == "data" and namespace == "minecraft" and rest[0] == "tags":
        base = "/".join(rest[:-1])
        for old, new in FORMATS["tag_ids"].items():
            a, b = (new, old) if reverse else (old, new)
            name = a.removeprefix("minecraft:")
            if text.endswith(f"/{name}.json") and (b != a):
                return tuple(text.replace(name + ".json", b.removeprefix("minecraft:") + ".json").split("/"))
    return rest


def convert_file(path, text, reverse=False):
    """(converted object or None when nothing changed, notes)"""
    where = split(path)
    kind, namespace, rest = where[1:]
    data = json.loads(text)
    before = json.dumps(data)
    if kind == "assets":
        notes = []
        return (models(data, reverse, notes), notes) if rest[0] == "models" else (data, notes) if json.dumps(data) == before else (data, notes)
    folder = folder_of(rest)
    c = Converter(folder, reverse)
    if rest[0] == "tags":
        out = c.ids(data)
    else:
        out = c.convert(data)
    return out, c.notes


def warnings(where, reverse):
    """Files that need hand work whatever is in them."""
    kind, namespace, rest = where[1:]
    text = f"{kind}/{'/'.join(rest)}"
    for w in FORMATS["hand_work"]:
        if w["direction"] in ("both", "reverse" if reverse else "forward") and re.search(w["path"], text):
            yield w["message"], w["anchor"]


def line_of(text, word):
    i = text.find(f'"{word}"')
    i = i if i >= 0 else text.find(str(word))
    return text.count("\n", 0, max(i, 0)) + 1


def indent_of(text):
    m = re.search(r"\n([ \t]+)\S", text)
    return ("\t" if m[1][0] == "\t" else len(m[1])) if m else None


def files(root):
    for path in sorted(root.rglob("*")):
        if path.is_file() and not SKIP_DIRS & set(path.relative_to(root).parts[:-1]) and split(path):
            yield path


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("folder", type=Path)
    p.add_argument("--apply", action="store_true", help="write the changes")
    p.add_argument("--reverse", action="store_true", help="26.4 -> 26.1.2")
    p.add_argument("--quiet", action="store_true", help="only the hand work and the totals")
    a = p.parse_args()
    root = a.folder.resolve()
    if not root.is_dir():
        sys.exit(f"{a.folder} is not a folder")
    count, todo = Counter(), []
    for path in files(root):
        where = split(path)
        shown = path.relative_to(root)
        target = where[0].joinpath(where[1], where[2], *new_path(where[3], a.reverse, where[1], where[2]))
        for message, anchor in warnings(where, a.reverse):
            todo.append((f"{shown}:1", message, anchor))
        text = new = None
        if path.suffix == ".json":
            try:
                text = path.read_text("utf-8")
                data, notes = convert_file(path, text, a.reverse)
                todo += [(f"{shown}:{line_of(text, w)}", message, anchor) for w, message, anchor in notes]
                if json.dumps(data) != json.dumps(json.loads(text)):
                    new = json.dumps(data, indent=indent_of(text), ensure_ascii=False) + ("\n" if text.endswith("\n") else "")
            except (ValueError, KeyError, TypeError, AttributeError) as e:
                todo.append((f"{shown}:1", f"not converted, unexpected content ({type(e).__name__}: {e})", "loot"))
                count["failed"] += 1
        if new is None and target == path:
            count["unchanged"] += 1
            continue
        count["changed" if new is not None else "moved only"] += 1
        if not a.quiet:
            print(f"{'convert' if new is not None else 'move   '} {shown}" + (f" -> {target.relative_to(root)}" if target != path else ""))
        if a.apply:
            if target != path and target.exists():
                todo.append((f"{shown}:1", f"not moved, {target.relative_to(root)} exists", "worldgen-data"))
                target = path
            if new is not None:
                path.write_text(new, "utf-8")
            if target != path:
                target.parent.mkdir(parents=True, exist_ok=True)
                path.rename(target)
    if todo:
        print("\nNeeds a hand:")
        for place, message, anchor in dict.fromkeys(todo):
            print(f"  {place}: {message}  [pitfalls.md#{anchor}]")
    print("\n" + ", ".join(f"{n} {k}" for k, n in count.items()) + ("" if a.apply else "  (dry run, nothing written; --apply writes)"))


if __name__ == "__main__":
    main()
