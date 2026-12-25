"""총 몸통 모델에서 기본 개머리판을 따로 떼어 낸다 (개머리판 파츠를 달면 기본 개머리판을 숨겨야 하므로).

실행:  python split_stock.py      이미 떼어 냈으면 아무것도 하지 않는다
결과:  models/item/hk416.json            개머리판 요소가 빠진다 (완충관과 그 고정 너트는 총에 남는다)
       models/item/hk416_stock.json      떼어 낸 개머리판 (배치는 총과 같다)
       models/item/hk416_side_stock.json 파츠 화면의 옆모습용
       items/hk416.json                  개머리판 레이어가 추가된다: 개머리판 파츠가 있으면 비우고, 없으면 기본 개머리판

기계식 조준기를 떼어 낸 것(hk416_iron_sights)과 같은 방식이다.
주의: gen_hk416.py 는 이 분리를 모른다. 그 스크립트로 총 모델을 다시 만들면 이 스크립트도 다시 실행해야 한다.
"""
import json
import os

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "ballistic")
MODELS = os.path.join(RES, "models", "item")
PREFIXES = ("stock_", "butt_")


def load(*path):
    with open(os.path.join(RES, *path), encoding="utf-8") as f:
        return json.load(f)


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent)


if __name__ == "__main__":
    body = load("models", "item", "hk416.json")
    moved = [e for e in body["elements"] if e["name"].startswith(PREFIXES)]
    if moved:
        body["elements"] = [e for e in body["elements"] if not e["name"].startswith(PREFIXES)]
        stock = {k: v for k, v in body.items() if k != "elements"}
        stock["elements"] = moved
        dump(body, "models", "item", "hk416.json", indent=None)
        dump(stock, "models", "item", "hk416_stock.json", indent=None)
    dump({"parent": "ballistic:item/hk416_stock", "display": {"gui": load("models", "item", "hk416_side.json")["display"]["gui"]}},
         "models", "item", "hk416_side_stock.json")

    item = load("items", "hk416.json")
    added = 0

    def layer(model):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:stock",
                "on_true": {"type": "minecraft:empty"}, "on_false": {"type": "minecraft:model", "model": model}}

    def walk(node):
        global added
        if isinstance(node, dict):
            if node.get("type") == "minecraft:composite":
                names = json.dumps(node["models"])
                if "ballistic:stock" not in names:
                    side = "hk416_side" in names
                    node["models"].append(layer("ballistic:item/hk416_side_stock" if side else "ballistic:item/hk416_stock"))
                    added += 1
            for child in node.values():
                walk(child)
        elif isinstance(node, list):
            for child in node:
                walk(child)

    walk(item)
    dump(item, "items", "hk416.json")
    print("moved", len(moved), "elements; item layers added", added)
