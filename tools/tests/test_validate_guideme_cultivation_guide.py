import json
import tempfile
import textwrap
import unittest
import zipfile
from pathlib import Path

from PIL import Image

from tools.validate_guideme_cultivation_guide import (
    GuideMECultivationGuideValidator,
    PACKAGED_GUIDE_ROOT,
)


class GuideMECultivationGuideValidationTest(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.build_fixture()

    def write(self, relative: str, content: str) -> None:
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(textwrap.dedent(content).strip() + "\n", encoding="utf-8")

    def write_json(self, relative: str, value: object) -> None:
        self.write(relative, json.dumps(value, ensure_ascii=False, indent=2))

    def build_fixture(self) -> None:
        self.write(
            "gradle.properties",
            """
            mod_id=yuanxian
            mod_version=0.25.1-fix1
            guideme_version=21.1.17
            """,
        )
        self.write(
            "build.gradle",
            """
            repositories {
                mavenCentral()
            }
            dependencies {
                compileOnly "org.appliedenergistics:guideme:${guideme_version}:api"
                runtimeOnly "org.appliedenergistics:guideme:${guideme_version}"
            }
            neoForge {
                runs {
                    guide {
                        client()
                        systemProperty 'guideme.yuanxian.cultivation.sources', file('guidebook').absolutePath
                        systemProperty 'guideme.yuanxian.cultivation.sourcesNamespace', 'yuanxian'
                        systemProperty 'guideme.showOnStartup', 'yuanxian:cultivation'
                        systemProperty 'guideme.validateAtStartup', 'yuanxian:cultivation'
                    }
                }
            }
            apply from: 'gradle/yx-resources.gradle'
            """,
        )
        self.write(
            "gradle/yx-resources.gradle",
            """
            def guide = tasks.register('yxGuidebook', Exec) {
                inputs.dir('guidebook').withPathSensitivity(PathSensitivity.RELATIVE)
                def result = buildRoot.dir('yx/guidebook')
                outputs.dir(result)
                commandLine runner, '-B', '-m', 'tools.yxbuild.guidebook', project.relativePath(result.get().asFile)
            }
            tasks.named('processResources') {
                from(guide) {
                    into 'assets/yuanxian/guides/yuanxian/cultivation'
                }
            }
            """,
        )
        self.write(
            "src/main/resources/META-INF/neoforge.mods.toml",
            """
            modLoader = "javafml"
            loaderVersion = "[4,)"
            [[mods]]
            modId = "yuanxian"
            version = "0.25.1-fix1"

            [[dependencies.yuanxian]]
            modId = "guideme"
            type = "required"
            versionRange = "[21.1.17,22)"
            ordering = "AFTER"
            side = "BOTH"
            """,
        )
        self.write_json(
            "src/main/resources/assets/yuanxian/guideme_guides/cultivation.json",
            {
                "default_language": "zh_cn",
                "item_settings": {
                    "display_name": {
                        "type": "translatable",
                        "translate": "item.yuanxian.cultivation_handbook",
                    },
                    "tooltip_lines": [
                        {
                            "type": "translatable",
                            "translate": "item.yuanxian.cultivation_handbook.tooltip",
                        }
                    ],
                    "model": "yuanxian:item/cultivation_handbook",
                },
            },
        )
        self.write_json(
            "src/main/resources/assets/yuanxian/models/item/cultivation_handbook.json",
            {"parent": "minecraft:item/generated", "textures": {"layer0": "yuanxian:item/cultivation_handbook"}},
        )
        texture = self.root / "src/main/resources/assets/yuanxian/textures/item/cultivation_handbook.png"
        texture.parent.mkdir(parents=True, exist_ok=True)
        Image.new("RGBA", (64, 64)).save(texture)
        keys = {
            "key.yuanxian.open_cultivation_profile": "Profile",
            "key.yuanxian.start_normal_meditation": "Normal",
            "key.yuanxian.start_spirit_meditation": "Spirit",
            "key.yuanxian.stop_meditation": "Stop",
            "key.yuanxian.start_advancement": "Advance",
        }
        for locale, name, tooltip in (
            ("en_us", "Cultivation Primer", "Open the cultivation guide"),
            ("zh_cn", "修行入门录", "打开修行指南"),
        ):
            self.write_json(
                f"src/main/resources/assets/yuanxian/lang/{locale}.json",
                {
                    **keys,
                    "item.yuanxian.cultivation_handbook": name,
                    "item.yuanxian.cultivation_handbook.tooltip": tooltip,
                },
            )

        self.write(
            "src/main/java/com/example/yuanxian/block/ModBlocks.java",
            """
            final class ModBlocks {
                static final Object SPIRIT_TESTING_STELE =
                    BLOCKS.registerBlock("spirit_testing_stele", Block::new, properties());
                static final Object TECHNIQUE_INHERITANCE_STELE =
                    BLOCKS.registerBlock("technique_inheritance_stele", Block::new, properties());
                static final Object SPIRIT_STONE_ORE =
                    BLOCKS.registerBlock("spirit_stone_ore", Block::new, properties());
                static final Object DEEPSLATE_SPIRIT_STONE_ORE =
                    BLOCKS.registerBlock("deepslate_spirit_stone_ore", Block::new, properties());
            }
            """,
        )
        self.write(
            "src/main/java/com/example/yuanxian/item/ModItems.java",
            """
            final class ModItems {
                static final Object SPIRIT_TESTING_STELE_ITEM =
                    ITEMS.registerItem("spirit_testing_stele", props -> new BlockItem(block, props));
                static final Object TECHNIQUE_INHERITANCE_STELE_ITEM =
                    ITEMS.registerItem("technique_inheritance_stele", props -> new BlockItem(block, props));
                static final Object LOW_GRADE_SPIRIT_STONE =
                    ITEMS.registerSimpleItem("low_grade_spirit_stone");
                static final Object SPIRIT_STONE_ORE_ITEM =
                    ITEMS.registerItem("spirit_stone_ore", props -> new BlockItem(block, props));
                static final Object DEEPSLATE_SPIRIT_STONE_ORE_ITEM =
                    ITEMS.registerItem("deepslate_spirit_stone_ore", props -> new BlockItem(block, props));
                static final Object CULTIVATION_HANDBOOK =
                    ITEMS.registerItem("cultivation_handbook",
                        props -> new CultivationHandbookItem(props.stacksTo(1)));
                void display(Object output) {
                    output.accept(TECHNIQUE_INHERITANCE_STELE_ITEM.get());
                    output.accept(CULTIVATION_HANDBOOK.get());
                }
            }
            """,
        )
        self.write(
            "src/main/java/com/example/yuanxian/item/CultivationHandbookItem.java",
            """
            final class CultivationHandbookItem extends Item {
                static final ResourceLocation GUIDE = ResourceLocation.fromNamespaceAndPath(
                    YuanxianMod.MOD_ID, "cultivation");
                InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                    ItemStack stack = player.getItemInHand(hand);
                    if (level.isClientSide()) {
                        GuidesCommon.openGuide(player, GUIDE);
                    }
                    return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
                }
                void appendHoverText(ItemStack stack, TooltipContext context,
                        List<Component> tooltip, TooltipFlag flag) {
                    tooltip.add(Component.translatable(
                        "item.yuanxian.cultivation_handbook.tooltip"));
                }
            }
            """,
        )
        self.write(
            "src/main/java/com/example/yuanxian/client/cultivation/ClientCultivationKeyMappings.java",
            "\n".join((*[f'key("{key}");' for key in keys], "GLFW_KEY_PERIOD;")),
        )

        index_zh = """
            ---
            navigation:
              title: 修行入门录
              icon: yuanxian:cultivation_handbook
            item_ids:
              - yuanxian:cultivation_handbook
            ---
            # 修行入门录
            先测灵唤醒灵根，再传承吐纳诀。之后依次积累进度、巩固稳定度并确定性冲关。
            当前可通过炼气九层和筑基初中后期修炼至化神后期。
            [入门仪式](getting_started/initiation.md)
            [打坐与冲关](getting_started/cultivation_loop.md)
            <SubPages icons={true} />
        """
        index_en = """
            ---
            navigation:
              title: Cultivation Primer
              icon: yuanxian:cultivation_handbook
            item_ids:
              - yuanxian:cultivation_handbook
            ---
            # Cultivation Primer
            Awaken a spiritual root, inherit Basic Breathing, fill progress, consolidate stability,
            and use deterministic advancement through Qi Refining IX and Foundation Establishment.
            Spirit Transformation late is the release ceiling.
            [Initiation](getting_started/initiation.md)
            [Cultivation Loop](getting_started/cultivation_loop.md)
            <SubPages icons={true} />
        """
        initiation_zh = """
            ---
            navigation:
              title: 入门仪式
              parent: index.md
              position: 10
            item_ids:
              - yuanxian:spirit_testing_stele
              - yuanxian:technique_inheritance_stele
            ---
            # 入门仪式
            分别右键测灵碑和传承碑。重复测灵不会重抽灵根，重复传承不会重置吐纳诀熟练度。
            <Row><BlockImage id="yuanxian:spirit_testing_stele" />
            <ItemLink id="yuanxian:technique_inheritance_stele" /></Row>
        """
        initiation_en = """
            ---
            navigation:
              title: Initiation
              parent: index.md
              position: 10
            item_ids:
              - yuanxian:spirit_testing_stele
              - yuanxian:technique_inheritance_stele
            ---
            # Initiation
            Right-click the testing stele and inheritance stele separately. Repeating testing does not
            reroll the root, and repeating inheritance does not reset Basic Breathing mastery.
            <Row><BlockImage id="yuanxian:spirit_testing_stele" />
            <ItemLink id="yuanxian:technique_inheritance_stele" /></Row>
        """
        key_tags = " ".join(f'<KeyBind id="{key}" />' for key in keys)
        loop_zh = f"""
            ---
            navigation:
              title: 打坐与冲关
              parent: index.md
              position: 20
            item_ids:
              - yuanxian:low_grade_spirit_stone
              - yuanxian:spirit_stone_ore
              - yuanxian:deepslate_spirit_stone_ore
            ---
            # 打坐与冲关
            控制：{key_tags}
            满足资格后准备 40 tick。普通打坐每 10 tick 按亲和度增长；灵石模式每 10 tick 增长 50。
            阶段灵石成本为 1 / 1 / 2 / 3。进度达到上限后才增加稳定度。
            上限依次为 1000/500、1100/550、1200/600、1300/650；冲关时长 100/100/120/200。
            成功后稳定度整数除以 2；最后一次中断损失 5。凡人寿元 80，炼气寿元 120。
            移动、跳跃、受伤或互动会中断。寿元耗尽会阻止开始。化神后期是当前上限。
            <ItemLink id="yuanxian:low_grade_spirit_stone" />
            <Row><BlockImage id="yuanxian:spirit_stone_ore" />
            <BlockImage id="yuanxian:deepslate_spirit_stone_ore" /></Row>
        """
        loop_en = f"""
            ---
            navigation:
              title: Cultivation Loop
              parent: index.md
              position: 20
            item_ids:
              - yuanxian:low_grade_spirit_stone
              - yuanxian:spirit_stone_ore
              - yuanxian:deepslate_spirit_stone_ore
            ---
            # Cultivation Loop
            Controls: {key_tags}
            After eligibility, preparation takes 40 ticks. Normal meditation gains affinity every 10 ticks;
            spirit-stone mode gains 50 every 10 ticks. Stage costs are 1 / 1 / 2 / 3.
            Progress must be full before stability grows. Caps are 1000/500, 1100/550, 1200/600,
            and 1300/650; durations are 100/100/120/200. Success retains integer-floor half stability.
            The last interruption costs 5. Mortal lifespan is 80 and Qi Refining lifespan is 120.
            Movement, jumping, damage, or interaction interrupts the session. Spirit Transformation late is the ceiling.
            <ItemLink id="yuanxian:low_grade_spirit_stone" />
            <Row><BlockImage id="yuanxian:spirit_stone_ore" />
            <BlockImage id="yuanxian:deepslate_spirit_stone_ore" /></Row>
        """
        for relative, content in (
            ("guidebook/index.md", index_zh),
            ("guidebook/getting_started/initiation.md", initiation_zh),
            ("guidebook/getting_started/cultivation_loop.md", loop_zh),
            ("guidebook/_en_us/index.md", index_en),
            ("guidebook/_en_us/getting_started/initiation.md", initiation_en),
            ("guidebook/_en_us/getting_started/cultivation_loop.md", loop_en),
        ):
            self.write(relative, content)

        self.write(
            "README.md",
            """
            GuideME is required on the client and required on the server.
            Use `/give @s yuanxian:cultivation_handbook` or
            `/guidemec yuanxian:cultivation open`. Authors run `./gradlew runGuide`.
            Run `python3 tools/validate_guideme_cultivation_guide.py`.
            Manual rendering and interaction remain `not_verified`.
            Artifact: `build/libs/yuanxian-0.25.1-fix1.jar`.
            """,
        )
        self.write(
            "CHANGELOG.md",
            """
            # Changelog
            ## 0.25.1-fix1
            Added GuideME integration and `yuanxian:cultivation_handbook`.
            """,
        )
        self.write(
            "docs/ai-kb/31_guideme_cultivation_guide.md",
            """
            # GuideME Cultivation Guide
            Root `guidebook/` is the source for `yuanxian:cultivation`.
            Preview with `/guidemec yuanxian:cultivation open`.
            Validate with `tools/validate_guideme_cultivation_guide.py`.
            """,
        )
        self.write("docs/ai-kb/INDEX.md", "[GuideME](31_guideme_cultivation_guide.md)")
        self.write(
            "AGENTS.md",
            "Run `tools/validate_guideme_cultivation_guide.py`; see `31_guideme_cultivation_guide.md`.",
        )

    def validate(self, *, jar: Path | None = None):
        return GuideMECultivationGuideValidator(self.root).validate(jar=jar)

    def assert_error_contains(self, result, expected: str) -> None:
        self.assertTrue(
            any(expected in error for error in result.errors),
            f"expected error containing {expected!r}, got {result.errors!r}",
        )

    def build_jar(
            self,
            *,
            omit: str | None = None,
            embed_guideme: bool = False,
            overrides: dict[str, bytes] | None = None) -> Path:
        jar = self.root / "fixture.jar"
        overrides = overrides or {}
        source_entries = {
            "META-INF/neoforge.mods.toml":
                "src/main/resources/META-INF/neoforge.mods.toml",
            "assets/yuanxian/guideme_guides/cultivation.json":
                "src/main/resources/assets/yuanxian/guideme_guides/cultivation.json",
            "assets/yuanxian/models/item/cultivation_handbook.json":
                "src/main/resources/assets/yuanxian/models/item/cultivation_handbook.json",
            "assets/yuanxian/textures/item/cultivation_handbook.png":
                "src/main/resources/assets/yuanxian/textures/item/cultivation_handbook.png",
            "assets/yuanxian/lang/en_us.json":
                "src/main/resources/assets/yuanxian/lang/en_us.json",
            "assets/yuanxian/lang/zh_cn.json":
                "src/main/resources/assets/yuanxian/lang/zh_cn.json",
        }
        with zipfile.ZipFile(jar, "w") as archive:
            for entry, relative in source_entries.items():
                if entry != omit:
                    if entry in overrides:
                        archive.writestr(entry, overrides[entry])
                    else:
                        archive.write(self.root / relative, entry)
            for page in sorted((self.root / "guidebook").rglob("*.md")):
                relative = page.relative_to(self.root / "guidebook").as_posix()
                entry = f"{PACKAGED_GUIDE_ROOT}/{relative}"
                if entry != omit:
                    if entry in overrides:
                        archive.writestr(entry, overrides[entry])
                    else:
                        archive.write(page, entry)
            for entry in (
                "com/example/yuanxian/item/ModItems.class",
                "com/example/yuanxian/item/CultivationHandbookItem.class",
            ):
                if entry != omit:
                    archive.writestr(entry, b"class")
            for entry, data in overrides.items():
                if entry.startswith("data/yuanxian/recipe/") and entry != omit:
                    archive.writestr(entry, data)
            if embed_guideme:
                archive.writestr("guideme/GuidesCommon.class", b"class")
                archive.writestr("META-INF/jarjar/guideme-21.1.17.jar", b"jar")
        return jar

    def test_complete_fixture_passes_without_jar(self) -> None:
        result = self.validate()
        self.assertEqual((), result.errors)
        self.assertIn("skipped_missing", result.jar_status)

    def test_release_version_is_derived_from_gradle_properties(self) -> None:
        for relative in (
            "gradle.properties",
            "src/main/resources/META-INF/neoforge.mods.toml",
            "README.md",
            "CHANGELOG.md",
        ):
            path = self.root / relative
            path.write_text(
                path.read_text(encoding="utf-8").replace("0.25.1-fix1", "0.26.0"),
                encoding="utf-8",
            )

        result = self.validate()
        self.assertEqual((), result.errors)

    def test_current_terminal_is_required_in_both_languages(self) -> None:
        for relative, terminal in (("guidebook/index.md", "化神后期"),
                                   ("guidebook/_en_us/index.md", "Spirit Transformation late")):
            with self.subTest(relative=relative):
                path = self.root / relative
                original = path.read_text(encoding="utf-8")
                path.write_text(original.replace(terminal, "unknown terminal"), encoding="utf-8")
                self.assert_error_contains(self.validate(), "Late Spirit Transformation release ceiling")
                path.write_text(original, encoding="utf-8")

    def test_new_terminal_cannot_coexist_with_stale_old_ceiling_claim(self) -> None:
        path = self.root / "guidebook/_en_us/getting_started/cultivation_loop.md"
        path.write_text(path.read_text(encoding="utf-8") + "\nQi Refining IV is the ceiling.\n", encoding="utf-8")
        self.assert_error_contains(self.validate(), "obsolete Qi Refining IV release ceiling")

    def test_english_terminal_word_order_matches_the_actual_guide(self) -> None:
        for relative in ("guidebook/_en_us/index.md", "guidebook/_en_us/getting_started/cultivation_loop.md"):
            path = self.root / relative
            path.write_text(path.read_text(encoding="utf-8").replace("Spirit Transformation late", "Late Spirit Transformation"), encoding="utf-8")
        self.assertEqual((), self.validate().errors)

    def test_local_jar_dependency_is_rejected(self) -> None:
        path = self.root / "build.gradle"
        path.write_text(
            path.read_text(encoding="utf-8")
            + '\nruntimeOnly files("guideme-21.1.17.jar")\n',
            encoding="utf-8",
        )
        self.assert_error_contains(self.validate(), "local GuideME jar wiring is forbidden")

    def test_guide_mapping_requires_an_active_producer_and_its_output(self) -> None:
        for filename, original, replacement, error in (
            ("build.gradle", "apply from:", "// apply from:", "missing resource script"),
            ("gradle/yx-resources.gradle", "inputs.dir('guidebook')", "inputs.dir('other')", "must assemble"),
            ("gradle/yx-resources.gradle", "from(guide)", "from(other)", "must map yxGuidebook"),
            ("gradle/yx-resources.gradle", "into 'assets/", "into 'data/", "must map yxGuidebook"),
        ):
            with self.subTest(original=original):
                path = self.root / filename
                text = path.read_text(encoding="utf-8")
                path.write_text(text.replace(original, replacement), encoding="utf-8")
                try:
                    self.assert_error_contains(self.validate(), error)
                finally:
                    path.write_text(text, encoding="utf-8")

    def test_missing_english_page_is_rejected(self) -> None:
        (self.root / "guidebook/_en_us/getting_started/initiation.md").unlink()
        self.assert_error_contains(self.validate(), "required core guide pages are missing")

    def add_chinese_page(self, body: str = "新增的中文玩法说明。") -> None:
        self.write("guidebook/getting_started/forging.md", f"""
            ---
            navigation:
              title: 炼器
              parent: index.md
              position: 55
              icon: yuanxian:cultivation_handbook
            ---
            # 炼器
            {body}
        """)

    def test_new_chinese_page_is_validated_without_requiring_an_english_mirror(self) -> None:
        self.add_chinese_page()
        index = self.root / "guidebook/index.md"
        index.write_text(index.read_text() + "\n[炼器](./getting_started/forging.md)\n", encoding="utf-8")
        self.assertEqual((), self.validate().errors)

    def test_new_page_broken_link_and_unknown_item_are_rejected(self) -> None:
        self.add_chinese_page('[缺页](./missing.md) <ItemLink id="yuanxian:missing_item" />')
        result = self.validate()
        self.assert_error_contains(result, "internal page link does not resolve")
        self.assert_error_contains(result, "ItemLink references unknown registered item")

    def test_missing_embedded_recipe_is_rejected(self) -> None:
        self.add_chinese_page('<Recipe id="yuanxian:missing_recipe" />')
        self.assert_error_contains(self.validate(), "Recipe references missing recipe")

    def test_html_comment_cannot_hide_a_guide_page_parse_failure(self) -> None:
        self.add_chinese_page("<!-- unsupported comment -->")
        self.assert_error_contains(self.validate(), "HTML comments cannot be parsed")
        self.add_chinese_page("{/* supported MDX comment */}")
        self.assertEqual((), self.validate().errors)

    def test_new_page_must_be_in_jar_and_match_source_bytes(self) -> None:
        self.add_chinese_page()
        entry = f"{PACKAGED_GUIDE_ROOT}/getting_started/forging.md"
        self.assertEqual((), self.validate(jar=self.build_jar()).errors)
        self.assert_error_contains(self.validate(jar=self.build_jar(omit=entry)), "page tree must exactly match authored pages")
        self.assert_error_contains(self.validate(jar=self.build_jar(overrides={entry: b"stale\n"})), "packaged entry differs from source truth")

    def test_implemented_tribulation_cannot_be_documented_as_unavailable(self) -> None:
        self.write("src/main/java/com/example/yuanxian/cultivation/tribulation/TribulationManager.java", "class TribulationManager {}")
        self.add_chinese_page("金丹雷劫尚未实现。")
        self.assert_error_contains(self.validate(), "implemented Golden Core tribulation is unavailable")

    def test_generated_recipe_requires_packaged_entry_only_when_inspecting_jar(self) -> None:
        self.write("tools/logistics/space_array_shapes.json",
                   '{"parts":{"fuel":{"id":"spirit_stone_interface"}}}')
        self.add_chinese_page('<Recipe id="yuanxian:spirit_stone_interface" />')
        self.assertEqual((), self.validate().errors)
        entry = "data/yuanxian/recipe/spirit_stone_interface.json"
        self.assert_error_contains(self.validate(jar=self.build_jar()), f"missing packaged entry {entry}")
        self.assertEqual((), self.validate(jar=self.build_jar(overrides={entry: b"{}"})).errors)
        self.add_chinese_page('<Recipe id="yuanxian:missing_logistics_recipe" />')
        self.assert_error_contains(self.validate(), "Recipe references missing recipe yuanxian:missing_logistics_recipe")

    def test_broken_internal_link_is_rejected(self) -> None:
        path = self.root / "guidebook/index.md"
        path.write_text(
            path.read_text(encoding="utf-8").replace(
                "getting_started/initiation.md", "getting_started/missing.md"
            ),
            encoding="utf-8",
        )
        self.assert_error_contains(self.validate(), "internal page link does not resolve")

    def test_unknown_item_reference_is_rejected(self) -> None:
        path = self.root / "guidebook/getting_started/cultivation_loop.md"
        path.write_text(
            path.read_text(encoding="utf-8").replace(
                'id="yuanxian:low_grade_spirit_stone"', 'id="yuanxian:missing_stone"', 1
            ),
            encoding="utf-8",
        )
        self.assert_error_contains(self.validate(), "ItemLink references unknown registered item")

    def test_model_parent_drift_is_rejected(self) -> None:
        self.write_json(
            "src/main/resources/assets/yuanxian/models/item/cultivation_handbook.json",
            {"parent": "guideme:item/guide_base"},
        )
        self.assert_error_contains(self.validate(), "authored yuanxian:item/cultivation_handbook texture")

    def test_preview_id_and_command_order_drift_are_rejected(self) -> None:
        build = self.root / "build.gradle"
        build.write_text(
            build.read_text(encoding="utf-8").replace(
                "'guideme.showOnStartup', 'yuanxian:cultivation'",
                "'guideme.showOnStartup', 'yuanxian:cultivation!index.md'",
            ),
            encoding="utf-8",
        )
        readme = self.root / "README.md"
        readme.write_text(
            readme.read_text(encoding="utf-8").replace(
                "/guidemec yuanxian:cultivation open",
                "/guidemec open yuanxian:cultivation",
            ),
            encoding="utf-8",
        )
        result = self.validate()
        self.assert_error_contains(result, "runGuide missing exact preview setting")
        self.assert_error_contains(result, "preview command order is wrong")

    def test_server_unguarded_open_is_rejected(self) -> None:
        path = self.root / "src/main/java/com/example/yuanxian/item/CultivationHandbookItem.java"
        text = path.read_text(encoding="utf-8")
        text = text.replace("if (level.isClientSide()) {", "if (true) {", 1)
        path.write_text(text, encoding="utf-8")
        self.assert_error_contains(self.validate(), "must be guarded by level.isClientSide()")

    def test_legacy_g_stop_binding_is_rejected(self) -> None:
        path = self.root / "src/main/java/com/example/yuanxian/client/cultivation/ClientCultivationKeyMappings.java"
        path.write_text(
            path.read_text(encoding="utf-8").replace("GLFW_KEY_PERIOD", "GLFW_KEY_G"),
            encoding="utf-8",
        )
        result = self.validate()
        self.assert_error_contains(result, "stop meditation must default to period")
        self.assert_error_contains(result, "leave GuideME's default G hotkey unreserved")

    def test_practical_jar_with_exact_entries_passes(self) -> None:
        jar = self.build_jar()
        result = self.validate(jar=jar)
        self.assertEqual((), result.errors)
        self.assertIn("checked", result.jar_status)

    def test_jar_missing_page_and_embedding_guideme_is_rejected(self) -> None:
        omitted = f"{PACKAGED_GUIDE_ROOT}/_en_us/index.md"
        jar = self.build_jar(omit=omitted, embed_guideme=True)
        result = self.validate(jar=jar)
        self.assert_error_contains(result, f"missing packaged entry {omitted}")
        self.assert_error_contains(result, "must not copy GuideME class")
        self.assert_error_contains(result, "must not embed GuideME jar")

    def test_jar_missing_mod_metadata_is_rejected(self) -> None:
        omitted = "META-INF/neoforge.mods.toml"
        result = self.validate(jar=self.build_jar(omit=omitted))
        self.assert_error_contains(result, f"missing packaged entry {omitted}")

    def test_jar_mod_metadata_drift_is_rejected(self) -> None:
        entry = "META-INF/neoforge.mods.toml"
        result = self.validate(jar=self.build_jar(overrides={entry: b"stale metadata\n"}))
        self.assert_error_contains(result, f"packaged entry differs from source truth: {entry}")


if __name__ == "__main__":
    unittest.main()
