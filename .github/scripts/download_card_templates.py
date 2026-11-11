#!/usr/bin/env python3
"""Replace card templates with RoyaleAPI's current cards-150 PNG collection.

RoyaleAPI granted reuse permission on X, provided the project credits them,
does not claim the artwork, and does not use it maliciously.
"""
import json
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TEMPLATES = ROOT / "app" / "src" / "main" / "assets" / "templates"
CARD_LIST_URL = (
    "https://api.github.com/repos/RoyaleAPI/cr-api-assets/contents/"
    "cards-150?ref=master"
)
HEADERS = {
    "User-Agent": "ClashTracker-CardAssets/1.0",
    "Accept": "application/vnd.github+json",
}


def fetch(url):
    request = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(request, timeout=45) as response:
        return response.read()


def main():
    files = json.loads(fetch(CARD_LIST_URL).decode("utf-8"))
    pngs = [
        item for item in files
        if item.get("type") == "file"
        and item.get("name", "").lower().endswith(".png")
        and item.get("download_url")
    ]
    if not pngs:
        raise SystemExit("RoyaleAPI returned no card PNG files; existing files were kept.")

    TEMPLATES.mkdir(parents=True, exist_ok=True)

    # Download and validate everything before removing any existing images.
    with tempfile.TemporaryDirectory(dir=TEMPLATES.parent) as temp_dir:
        temp = Path(temp_dir)
        downloaded = []
        for item in pngs:
            data = fetch(item["download_url"])
            if not data.startswith(b"\\x89PNG\\r\\n\\x1a\\n"):
                raise SystemExit(f"Invalid PNG received for {item['name']}; existing files were kept.")
            target = temp / item["name"]
            target.write_bytes(data)
            downloaded.append(target)

        if len(downloaded) < 100:
            raise SystemExit(
                f"Only {len(downloaded)} PNGs downloaded; refusing to replace the current collection."
            )

        # Replace the old collection only after all new files passed validation.
        for old_file in TEMPLATES.glob("*.png"):
            old_file.unlink()
        for new_file in downloaded:
            new_file.replace(TEMPLATES / new_file.name)

    print(f"Replaced old card images with {len(downloaded)} RoyaleAPI PNGs.")
    print("Evolution and Hero variants are included when present in cards-150.")
    print("CardDetector will continue matching only filenames mapped to base card names.")


if __name__ == "__main__":
    main()
