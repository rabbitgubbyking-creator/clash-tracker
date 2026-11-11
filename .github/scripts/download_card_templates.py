#!/usr/bin/env python3
"""Download base Clash Royale card icons used by the tracker.

Images are sourced from RoyaleAPI's public cr-api-assets repository.
Only base card icons matching the app's elixir_costs.json are downloaded;
evolution/hero variants are excluded because this detector tracks card identity.
"""
import json
import re
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
TEMPLATES = ASSETS / "templates"
CARD_LIST_URL = (
    "https://api.github.com/repos/RoyaleAPI/cr-api-assets/contents/"
    "cards-150?ref=master"
)

def slug(value):
    return re.sub(r"[^a-z0-9]", "", value.lower())

def main():
    with (ASSETS / "elixir_costs.json").open(encoding="utf-8") as f:
        cards = json.load(f)["cards"]
    wanted = {slug(card["name"]): card["name"] for card in cards}

    request = urllib.request.Request(
        CARD_LIST_URL,
        headers={"User-Agent": "ClashTracker-CardAssets/1.0",
                 "Accept": "application/vnd.github+json"},
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        files = json.load(response)

    TEMPLATES.mkdir(parents=True, exist_ok=True)
    downloaded = set()
    for item in files:
        if item.get("type") != "file" or not item.get("name", "").lower().endswith(".png"):
            continue
        filename = item["name"]
        stem = filename[:-4]
        key = slug(stem)

        # Keep only exact base-card icons. This avoids replacing a base card
        # template with its evolution or hero artwork.
        if key not in wanted or key in downloaded:
            continue

        request = urllib.request.Request(
            item["download_url"],
            headers={"User-Agent": "ClashTracker-CardAssets/1.0"},
        )
        with urllib.request.urlopen(request, timeout=30) as response:
            data = response.read()
        (TEMPLATES / (stem + ".png")).write_bytes(data)
        downloaded.add(key)

    missing = sorted(set(wanted) - downloaded)
    print(f"Downloaded {len(downloaded)} / {len(wanted)} base card icons.")
    if missing:
        print("Missing icon assets for: " + ", ".join(wanted[key] for key in missing))
    if not downloaded:
        raise SystemExit("No card icons downloaded; refusing to build without templates.")

if __name__ == "__main__":
    main()
