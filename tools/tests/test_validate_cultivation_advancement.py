import json
import re
import shutil
import tempfile
import unittest
from pathlib import Path

from tools.validate_cultivation_advancement import CultivationAdvancementValidator


ROOT = Path(__file__).resolve().parents[2]


class CultivationAdvancementValidationTest(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.fixture_root = Path(self.temp.name)
        self.build_fixture()

    def build_fixture(self) -> None:
        paths = (
            "src/main/java/com/example/yuanxian/cultivation",
            "src/main/java/com/example/yuanxian/client/cultivation",
            "src/main/java/com/example/yuanxian/client/hmenu",
            "src/main/resources/data/yuanxian/yuanxian/realm",
            "src/main/resources/assets/yuanxian/lang",
        )
        for relative in paths:
            source = ROOT / relative
            target = self.fixture_root / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copytree(source, target)

    def validate(self):
        return CultivationAdvancementValidator(self.fixture_root).validate()

    def assert_error_contains(self, result, expected: str) -> None:
        self.assertTrue(
            any(expected in error for error in result.errors),
            f"expected error containing {expected!r}, got {result.errors!r}",
        )

    def test_complete_shipped_fixture_passes(self) -> None:
        self.assertEqual((), self.validate().errors)

    def test_bottleneck_duration_drift_is_rejected(self) -> None:
        path = (
            self.fixture_root
            / "src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json"
        )
        realm = json.loads(path.read_text(encoding="utf-8"))
        realm["stages"][2]["advancement"]["duration_ticks"] = 199
        path.write_text(json.dumps(realm, indent=2) + "\n", encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "yuanxian:qi_refining_3 advancement must be")

    def test_revised_cap_drift_is_rejected(self) -> None:
        path = (
            self.fixture_root
            / "src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json"
        )
        realm = json.loads(path.read_text(encoding="utf-8"))
        realm["stages"][0]["cultivation_cap"] = 1099
        path.write_text(json.dumps(realm, indent=2) + "\n", encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(
            result,
            "yuanxian:qi_refining_1 cultivation_cap must be integer 1100",
        )

    def test_bottleneck_penalty_drift_is_rejected(self) -> None:
        path = (
            self.fixture_root
            / "src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json"
        )
        realm = json.loads(path.read_text(encoding="utf-8"))
        realm["stages"][2]["advancement"]["interruption_stability_loss"] = 4
        path.write_text(json.dumps(realm, indent=2) + "\n", encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "yuanxian:qi_refining_3 advancement must be")

    def test_dynamic_stability_requirement_drift_is_rejected(self) -> None:
        path = (
            self.fixture_root
            / "src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json"
        )
        realm = json.loads(path.read_text(encoding="utf-8"))
        realm["stages"][0]["advancement"]["required_stability"] = 549
        path.write_text(json.dumps(realm, indent=2) + "\n", encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "required_stability must equal half of cultivation_cap")

    def test_success_halving_removal_is_rejected(self) -> None:
        transition = (
            self.fixture_root
            / "src/main/java/com/example/yuanxian/cultivation/meditation/AdvancementProfileTransition.java"
        )
        text = transition.read_text(encoding="utf-8")
        text, count = re.subn(
            r"current\.stability\(\)\s*/\s*2",
            "current.stability() - definition.stabilityCost()",
            text,
            count=1,
        )
        self.assertEqual(1, count)
        transition.write_text(text, encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "retain integer-floor half")
        self.assert_error_contains(result, "must not deduct a fixed stability cost")

    def test_retired_breakthrough_key_is_rejected(self) -> None:
        path = self.fixture_root / "src/main/java/com/example/yuanxian/client/cultivation/ClientCultivationKeyMappings.java"
        text = path.read_text(encoding="utf-8")
        path.write_text(text.replace("key.yuanxian.stop_meditation", "key.yuanxian.start_advancement"), encoding="utf-8")
        self.assert_error_contains(self.validate(), "retired breakthrough key must not be registered")

    def test_panel_must_offer_all_routes_but_cannot_start_heavenly_trial(self) -> None:
        path = self.fixture_root / "src/main/java/com/example/yuanxian/client/hmenu/Breakthrough.java"
        text = path.read_text(encoding="utf-8")
        path.write_text(text.replace("NASCENT_PILL", "TRIAL_FOUNDATION_HEAVEN"), encoding="utf-8")
        result = self.validate()
        self.assert_error_contains(result, "H panel must expose NASCENT_PILL")
        self.assert_error_contains(result, "H panel must not start a heavenly trial")

    def test_trial_interaction_is_bound_to_the_current_window_and_free_hands(self) -> None:
        root = self.fixture_root / "src/main/java/com/example/yuanxian"
        client = (root / "client/cultivation/ClientCultivationEvents.java").read_text()
        use = client.split("void onTrialUse(", 1)[1].split("event.setCanceled(true)", 1)[0]
        for guard in ("event.isUseItem()", "InteractionHand.MAIN_HAND", "HitResult.Type.MISS",
                      "TrialInteraction.available(mc.player)", "NascentTrial.Phase.READY", "Action.NONE"):
            self.assertIn(guard, use)
        self.assertIn("if (useWasDown) return;", client)
        self.assertIn("spirit.attempt(), spirit.strike(), spirit.action()", client)
        hud = (root / "client/cultivation/MeditationProgressLayer.java").read_text()
        for hint in ('Component.keybind("key.use")', "自行碎丹", "挡雷", "散婴", "静坐合神"):
            self.assertIn(hint, hud)

        common = root / "cultivation"
        guard = (common / "TrialInteraction.java").read_text()
        for check in ("getMainHandItem().isEmpty()", "getOffhandItem().isEmpty()", "!player.isUsingItem()"):
            self.assertIn(check, guard)
        nascent = (common / "nascent/NascentTrial.java").read_text()
        confirm = nascent.split("void confirm(", 1)[1].split("attempt.condense(", 1)[0]
        self.assertIn("attempt.phase != Phase.READY", confirm)
        self.assertIn("!TrialInteraction.available(player)", confirm)
        spirit = (common / "tribulation/SpiritTrial.java").read_text()
        intent = spirit.split("void intent(", 1)[1].split("switch (intent.action())", 1)[0]
        for check in ("!TrialInteraction.available(player)", "!attempt.id.equals(intent.attempt())",
                      "attempt.strike != intent.strike()", "action(attempt, profile) != intent.action()"):
            self.assertIn(check, intent)

    def test_client_authored_target_is_rejected(self) -> None:
        network_root = self.fixture_root / "src/main/java/com/example/yuanxian/cultivation/network"
        payload = next(
            path
            for path in network_root.rglob("*.java")
            if path.name == "MeditationIntentPayload.java" and re.search(r"record\s+\w*IntentPayload\s*\(", path.read_text(encoding="utf-8"))
        )
        text = payload.read_text(encoding="utf-8")
        text, count = re.subn(
            r"(record\s+\w*IntentPayload\s*\()([^)]*)(\))",
            r"\1\2, String targetStage\3",
            text,
            count=1,
        )
        self.assertEqual(1, count)
        payload.write_text(text, encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "exactly one action field")
        self.assert_error_contains(result, "must not carry target")

    def test_random_success_path_is_rejected(self) -> None:
        cultivation_root = self.fixture_root / "src/main/java/com/example/yuanxian/cultivation"
        target = next(
            path
            for path in cultivation_root.rglob("*.java")
            if "interruptionStabilityLoss" in path.read_text(encoding="utf-8")
        )
        target.write_text(
            target.read_text(encoding="utf-8")
            + "\nfinal class ForbiddenRandomAdvancement { Random successChance; }\n",
            encoding="utf-8",
        )

        result = self.validate()

        self.assert_error_contains(result, "must remain deterministic")

    def test_clean_server_stop_penalty_is_rejected(self) -> None:
        manager = (
            self.fixture_root
            / "src/main/java/com/example/yuanxian/cultivation/meditation/MeditationManager.java"
        )
        text = manager.read_text(encoding="utf-8")
        text, count = re.subn(
            r"(PENALIZED_INTERRUPTION_REASONS\s*=\s*EnumSet\.of\s*\()",
            r"\1\n            MeditationStopReason.SERVER_STOPPING,",
            text,
            count=1,
        )
        self.assertEqual(1, count)
        manager.write_text(text, encoding="utf-8")

        result = self.validate()

        self.assert_error_contains(result, "SERVER_STOPPING must be non-penalizing")


if __name__ == "__main__":
    unittest.main()
