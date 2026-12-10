from __future__ import annotations

import contextlib
import io
import json
import tempfile
import unittest
from pathlib import Path

from PIL import Image

from tools import gen_manual_textures as gen


class ManualTexturesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.files = gen.outputs()
        cls.rules = json.loads(cls.files[gen.ASSETS / "manual_art.json"])

    def test_authored_masks_and_export_dimensions(self) -> None:
        for art in gen.variant_styles():
            name = art["name"]
            base, tint = (gen.load_png(gen.ART / f"{name}{suffix}.png") for suffix in ("", "_tint"))
            for a, b in zip(base.getdata(), tint.getdata()):
                self.assertFalse(a[3] and b[3], name)
                self.assertEqual(b[0], b[1], name)
                self.assertEqual(b[1], b[2], name)
            for grade in gen.GRADES:
                path = gen.TEXTURE_DIR / gen.FOLDER / grade / f"{name}.png"
                with Image.open(io.BytesIO(self.files[path])) as image:
                    self.assertEqual(image.size, (64, 64))
                if grade in ("di", "tian"):
                    self.assertEqual(self.files[path], (gen.ART / f"{name}_{grade}.png").read_bytes())

    def test_models_resolve_to_existing_textures_and_exact_style_thresholds(self) -> None:
        for category in gen.CATEGORIES:
            choices = [row for row in self.rules if row["category"] == category]
            for grade in gen.GRADES:
                default = gen.MODEL_DIR / f"manual_{category}_{grade}.json"
                rules = json.loads(self.files[default])
                low = [entry["predicate"][gen.PREDICATE] for entry in rules.get("overrides", [])]
                self.assertEqual(low, [entry["value"] for entry in choices])
                self.assertEqual(low, sorted(set(low)))
                self.assertTrue(all(0 < value <= 1 for value in low))
                for override, choice in zip(rules.get("overrides", []), choices):
                    self.assertEqual(override["model"], f"{gen.NAMESPACE}:item/{gen.FOLDER}/{grade}/{choice['name']}")

        for model in (data for path, data in self.files.items() if path.is_relative_to(gen.MODEL_DIR)):
            texture = json.loads(model)["textures"]["layer0"].removeprefix(f"{gen.NAMESPACE}:item/")
            self.assertIn(gen.TEXTURE_DIR / f"{texture}.png", self.files)

    def test_all_learned_techniques_resolve_to_their_category_art(self) -> None:
        data = gen.ROOT / "src/main/resources/data" / gen.NAMESPACE / gen.NAMESPACE / "technique"
        by_technique = {row["technique"]: row for row in self.rules if "technique" in row}
        by_school = {row["school"]: row for row in self.rules if "school" in row}
        by_heart = {row["heart"]: row for row in self.rules if "heart" in row}
        used = set()
        for path in data.glob("*.json"):
            technique = json.loads(path.read_bytes())
            if technique["grade"] == 0:
                continue
            category = technique["category"]
            selected = by_technique.get(f"{gen.NAMESPACE}:{path.stem}")
            if selected is None and category == "active":
                selected = by_school.get(technique.get("school"))
            elif selected is None and category == "core":
                selected = by_heart.get(technique["effects"]["core"].get("heart", {}).get("slot"))
            if selected is not None:
                self.assertEqual(selected["category"], category)
                used.add(selected["name"])
        self.assertEqual(used, {row["name"] for row in self.rules})

    def test_check_detects_drift_and_matches_committed_outputs(self) -> None:
        self.assertEqual(gen.main(["--check"]), 0)
        with tempfile.TemporaryDirectory() as temp, contextlib.redirect_stdout(io.StringIO()), \
                contextlib.redirect_stderr(io.StringIO()):
            directory = Path(temp)
            self.assertEqual(gen.main(["--texture-dir", str(directory)]), 0)
            self.assertEqual(gen.main(["--check", "--texture-dir", str(directory)]), 0)
            (directory / gen.FOLDER / "di/body.png").unlink()
            self.assertEqual(gen.main(["--check", "--texture-dir", str(directory)]), 1)


if __name__ == "__main__":
    unittest.main()
