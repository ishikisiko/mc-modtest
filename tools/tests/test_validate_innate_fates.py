import json
from pathlib import Path
import shutil
import tempfile
import unittest
from tools.validate_innate_fates import ROOT, JAVA, DATA, validate

class FateValidatorTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.addCleanup(self.tmp.cleanup);self.root=Path(self.tmp.name)
        for rel in [DATA,'src/main/resources/data/yuanxian/combat','src/main/resources/data/yuanxian/fates','src/main/resources/assets/yuanxian/lang',JAVA+'cultivation/fate']:
            shutil.copytree(ROOT/rel,self.root/rel)
        for rel in [JAVA+'cultivation/CultivationService.java',JAVA+'cultivation/CultivationAttachments.java',JAVA+'cultivation/network/FateIntentPayload.java',JAVA+'client/hmenu/SelfPage.java',JAVA+'client/hmenu/Fates.java',JAVA+'client/cultivation/AwakeningScreen.java',JAVA+'cultivation/network/CultivationPayloads.java',JAVA+'cultivation/network/AwakeningOpenPayload.java',JAVA+'cultivation/network/AwakeningClosePayload.java',JAVA+'block/SpiritTestingSteleBlock.java']:
            p=self.root/rel;p.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(ROOT/rel,p)
    def edit(self,name,fn):
        p=self.root/DATA/(name+'.json');d=json.loads(p.read_text());fn(d);p.write_text(json.dumps(d))
    def test_current_contract(self):self.assertEqual([],validate(self.root))
    def test_runtime_recovery_must_use_the_shared_actor_entry(self):
        p=self.root/(JAVA+'cultivation/fate/FateRuntime.java')
        p.write_text(p.read_text().replace('FateActors.recoverPower','unsafeRecovery'))
        self.assertTrue(any('FATE_RUNTIME: FateActors.recoverPower' in x for x in validate(self.root)))
    def test_shared_recovery_keeps_the_player_service(self):
        p=self.root/(JAVA+'cultivation/fate/FateActors.java')
        p.write_text(p.read_text().replace('CultivationService.recoverSpiritualPower','CultivationService.unsafeRecovery'))
        self.assertTrue(any('FATE_RECOVERY: player service missing' in x for x in validate(self.root)))
    def test_shared_recovery_keeps_the_npc_service(self):
        p=self.root/(JAVA+'cultivation/fate/FateActors.java')
        p.write_text(p.read_text().replace('NpcCultivationRuntime.recover','NpcCultivationRuntime.unsafeRecovery'))
        self.assertTrue(any('FATE_RECOVERY: NPC service missing' in x for x in validate(self.root)))
    def test_metal_affinity_requires_armor_break_duration(self):
        self.edit('metal_affinity',lambda d:d['effects'].pop('metal_armor_break_ticks'))
        self.assertTrue(any('FATE_METAL_AFFINITY' in x for x in validate(self.root)))
    def test_water_affinity_requires_per_target_cooldown(self):
        self.edit('water_affinity',lambda d:d['effects'].pop('water_slow_cooldown'))
        self.assertTrue(any('FATE_WATER_AFFINITY' in x for x in validate(self.root)))
    def test_everlasting_mortal_growth_is_rejected(self):
        p=self.root/'src/main/resources/data/yuanxian/fates/everlasting.json';d=json.loads(p.read_text())
        d['yearly']['yuanxian:mortal']=[.5,0,0];p.write_text(json.dumps(d))
        self.assertTrue(any('EVERLASTING_RATES' in x for x in validate(self.root)))
    def test_everlasting_quarter_point_credit_is_rejected(self):
        p=self.root/'src/main/resources/data/yuanxian/fates/everlasting.json';d=json.loads(p.read_text())
        d['credit_step']=.25;p.write_text(json.dumps(d))
        self.assertTrue(any('EVERLASTING_PRECISION' in x for x in validate(self.root)))
    def test_everlasting_requires_copy_on_death(self):
        p=self.root/(JAVA+'cultivation/CultivationAttachments.java')
        p.write_text(p.read_text().replace('EverlastingState.CODEC).copyOnDeath()','EverlastingState.CODEC)'))
        self.assertTrue(any('EVERLASTING_PERSISTENCE' in x for x in validate(self.root)))

    def test_placeholder_cannot_hide_real_effects(self):
        self.edit('earth_spirit_body',lambda d:d.update(placeholder=True))
        self.assertTrue(any('PLACEHOLDER_EFFECTS' in x for x in validate(self.root)))
    def test_placeholder_must_disclose_absent_effects(self):
        self.edit('earth_spirit_body',lambda d:d.update(placeholder=True,effects={},description_key='fate.yuanxian.robust.description'))
        self.assertTrue(any('PLACEHOLDER_LABEL' in x for x in validate(self.root)))
    def test_implemented_spirit_cannot_retain_placeholder_name(self):
        p=self.root/'src/main/resources/assets/yuanxian/lang/zh_cn.json';d=json.loads(p.read_text())
        d['fate.yuanxian.phoenix_body']='凤凰灵体（占位）';p.write_text(json.dumps(d))
        self.assertTrue(any('FATE_SPIRIT_LABEL' in x for x in validate(self.root)))
    def test_phoenix_requires_its_complete_base_effects(self):
        self.edit('phoenix_body',lambda d:d['effects'].pop('healing_bonus'))
        self.assertTrue(any('FATE_PHOENIX_BODY' in x for x in validate(self.root)))
    def test_spirit_mechanism_is_not_a_fractional_toggle(self):
        self.edit('metal_spirit_body',lambda d:d['effects'].update(jingang_adaptation=.5))
        self.assertTrue(any('FATE_SPIRIT_MECHANISM' in x for x in validate(self.root)))
    def test_unknown_effect(self):
        self.edit('robust',lambda d:d['effects'].update(unknown_effect=1));self.assertTrue(any('UNKNOWN' in x for x in validate(self.root)))
    def test_effect_bounds(self):
        self.edit('robust',lambda d:d['effects'].update(health=8));self.assertTrue(any('VALUE' in x for x in validate(self.root)))
    def test_recovery_requires_cooldown(self):
        self.edit('alchemist_descendant',lambda d:d['effects'].pop('recovery_cooldown'));self.assertTrue(any('RECOVERY' in x for x in validate(self.root)))
    def test_lifesteal_requires_recovery_cap(self):
        self.edit('wood_spirit_body',lambda d:d['effects'].pop('lifesteal_cap_fraction'))
        self.assertTrue(any('FATE_LIFESTEAL' in x for x in validate(self.root)))
    def test_shield_requires_cooldown(self):
        self.edit('pill_aegis',lambda d:d['effects'].pop('pill_shield_cooldown'))
        self.assertTrue(any('PILL_SHIELD' in x for x in validate(self.root)))
    def test_bones_requires_bounded_knockback(self):
        self.edit('tempered_bones',lambda d:d['effects'].update(bones_knockback_radius=17))
        self.assertTrue(any('VALUE' in x for x in validate(self.root)))
    def test_bones_cannot_be_enabled_without_release_damage(self):
        self.edit('tempered_bones',lambda d:d['effects'].pop('bones_damage_bonus'))
        self.assertTrue(any('BONES' in x for x in validate(self.root)))
    def test_sword_requires_timeout(self):
        self.edit('sword_obsession',lambda d:d['effects'].pop('sword_timeout_ticks'))
        self.assertTrue(any('FATE_SWORD' in x for x in validate(self.root)))
    def test_sword_requires_loaded_wave(self):
        self.edit('sword_obsession',lambda d:d.update(derived_skill='yuanxian:missing'))
        self.assertTrue(any('FATE_DERIVED_SKILL' in x for x in validate(self.root)))
    def test_sword_stacks_are_bounded_integers(self):
        self.edit('sword_obsession',lambda d:d['effects'].update(sword_max_stacks=5.5))
        self.assertTrue(any('VALUE' in x for x in validate(self.root)))
    def test_heart_requires_real_window(self):
        self.edit('innate_sword_heart',lambda d:d['effects'].pop('heart_window_ticks'))
        self.assertTrue(any('FATE_HEART' in x for x in validate(self.root)))
    def test_heart_requires_registered_wave(self):
        self.edit('innate_sword_heart',lambda d:d.update(derived_skill='yuanxian:missing'))
        self.assertTrue(any('FATE_DERIVED_SKILL' in x for x in validate(self.root)))
    def test_wind_requires_speed_duration(self):
        self.edit('wind_step',lambda d:d['effects'].pop('dodge_speed_ticks'))
        self.assertTrue(any('FATE_WIND' in x for x in validate(self.root)))
    def test_fire_requires_interval(self):
        self.edit('fire_spirit_body',lambda d:d['effects'].pop('fire_burn_interval_ticks'))
        self.assertTrue(any('FATE_FIRE' in x for x in validate(self.root)))
    def test_fire_hits_are_bounded_integers(self):
        self.edit('fire_spirit_body',lambda d:d['effects'].update(fire_burst_hits=3.5))
        self.assertTrue(any('VALUE' in x for x in validate(self.root)))
    def test_tier_cost_match(self):
        self.edit('robust',lambda d:d.update(cost=6));self.assertTrue(any('COST' in x for x in validate(self.root)))
    def test_player_catalogue_does_not_require_a_random_draft_or_triple(self):
        for path in (self.root/DATA).glob('*.json'):
            row=json.loads(path.read_text())
            if row['tier']==0:
                row['enabled']=False
                path.write_text(json.dumps(row))
        self.assertEqual([], validate(self.root))

    def test_intent_is_bounded_before_decoding_the_list(self):
        self.mutate_source('cultivation/network/FateIntentPayload.java', 'ByteBufCodecs.list(FateSelection.MAX_POINTS)', 'ByteBufCodecs.list()')
        self.assertTrue(any('FATE_INTENT' in error for error in validate(self.root)))

    def test_martial_aptitude_is_an_integer_award(self):
        self.edit('innate_strength', lambda d: d['effects'].update(fist_aptitude_points=1.5))
        self.assertTrue(any('FATE_EFFECT_VALUE: innate_strength fist_aptitude_points' in e for e in validate(self.root)))
    def test_bilingual_names(self):
        self.edit('robust',lambda d:d.update(translation_key='missing'));self.assertTrue(any('LANG' in x for x in validate(self.root)))
    def test_external_attachment_writer(self):
        (self.root/(JAVA+'cultivation/fate/Evil.java')).write_text('player.setData(CultivationAttachments.FATES.get(), injected);')
        self.assertTrue(any('WRITER' in x for x in validate(self.root)))
    def test_authority_payload(self):
        p=self.root/(JAVA+'cultivation/network/FateIntentPayload.java');p.write_text(p.read_text().replace('long revision, List<String> selected','double damage'))
        self.assertTrue(any('INTENT' in x for x in validate(self.root)))
    def test_missing_copy_on_death(self):
        p=self.root/(JAVA+'cultivation/CultivationAttachments.java');p.write_text(p.read_text().replace('FateState.CODEC).copyOnDeath()','FateState.CODEC)'))
        self.assertTrue(any('PERSISTENCE' in x for x in validate(self.root)))

    def mutate_source(self, rel, before, after):
        p = self.root / (JAVA + rel)
        source = p.read_text()
        self.assertIn(before, source, 'Mutation must change production code')
        p.write_text(source.replace(before, after))

    def test_h_page_cannot_send_selection(self):
        p=self.root/(JAVA+'client/hmenu/SelfPage.java')
        p.write_text(p.read_text()+'\n class Unsafe { void pick() { ClientCultivationIntentSender.sendFate(2,0,7,1); } }')
        self.assertTrue(any('PANEL_READONLY' in e for e in validate(self.root)))

    def test_independent_screen_required(self):
        p=self.root/(JAVA+'client/cultivation/AwakeningScreen.java')
        p.write_text(p.read_text().replace('extends Screen', 'extends PanelPage'))
        self.assertTrue(any('AWAKENING_SCREEN' in e for e in validate(self.root)))

    def test_screen_must_close_session(self):
        p=self.root/(JAVA+'client/cultivation/AwakeningScreen.java')
        p.write_text(p.read_text().replace('AwakeningClosePayload', 'MissingClosePayload').replace('sendAwakeningClose', 'missingClose'))
        self.assertTrue(any('SESSION_CLOSE' in e for e in validate(self.root)))

    def test_session_token_cannot_be_authority_fields(self):
        self.mutate_source('cultivation/network/FateIntentPayload.java','long sessionToken','double damage')
        self.assertTrue(any('FATE_INTENT' in e for e in validate(self.root)))

    def test_close_payload_is_token_only(self):
        self.mutate_source('cultivation/network/AwakeningClosePayload.java','long sessionToken','long sessionToken, boolean confirmed')
        self.assertTrue(any('SESSION_PAYLOAD' in e for e in validate(self.root)))

    def test_stele_gate_components_required(self):
        for token in ('SPIRIT_TESTING_STELE','isAlive','isRemoved','isSpectator','dimension','hasChunkAt','canInteractWithBlock'):
            with self.subTest(token=token):
                p=self.root/(JAVA+'cultivation/fate/SteleAwakeningSessions.java');original=p.read_text()
                self.assertIn(token,original)
                p.write_text(original.replace(token,'omittedGate'))
                self.assertTrue(any('STELE_GATE' in e for e in validate(self.root)))
                p.write_text(original)

    def test_lifecycle_invalidation_required(self):
        for token in ('PlayerLoggedOutEvent','PlayerChangedDimensionEvent','LivingDeathEvent','EntityTeleportEvent','ServerStoppingEvent','ServerTickEvent'):
            with self.subTest(token=token):
                p=self.root/(JAVA+'cultivation/fate/SteleAwakeningSessions.java');original=p.read_text()
                self.assertIn(token,original)
                p.write_text(original.replace(token,'MissingEvent'))
                self.assertTrue(any('SESSION_LIFECYCLE' in e for e in validate(self.root)))
                p.write_text(original)

    def test_network_must_revalidate_session(self):
        self.mutate_source('cultivation/fate/FateService.java','SteleAwakeningSessions.valid','Bypass.always')
        self.assertTrue(any('SESSION_AUTHORITY' in e for e in validate(self.root)))

    def test_common_session_cannot_import_client(self):
        p=self.root/(JAVA+'cultivation/fate/SteleAwakeningSessions.java')
        p.write_text('import com.example.yuanxian.client.cultivation.AwakeningScreen;\n'+p.read_text())
        self.assertTrue(any('CLIENT_IMPORT' in e for e in validate(self.root)))

    def test_shared_transition_rejects_unauthorized(self):
        self.mutate_source('cultivation/fate/FateService.java','if (!authorized)','if (false)')
        self.assertTrue(any('SESSION_AUTHORITY' in e for e in validate(self.root)))

    def test_diagnostic_bypass_requires_permission(self):
        self.mutate_source('cultivation/fate/FateService.java','source.hasPermission(2)','true')
        self.assertTrue(any('DIAGNOSTIC_PERMISSION' in e for e in validate(self.root)))

    def test_network_cannot_use_diagnostic_bypass(self):
        p=self.root/(JAVA+'cultivation/network/CultivationPayloads.java')
        p.write_text(p.read_text()+'\n FateService.diagnosticIntent(source, player, 0, 0, 0);')
        self.assertTrue(any('DIAGNOSTIC_NETWORK' in e for e in validate(self.root)))

    def test_stele_does_not_awaken_existing_root(self):
        self.mutate_source('block/SpiritTestingSteleBlock.java','spiritualRoot().isEmpty()','spiritualRoot().isPresent()')
        self.assertTrue(any('STELE_OPEN' in e for e in validate(self.root)))

    def test_awakening_uses_the_whole_synced_registry(self):
        self.mutate_source('client/cultivation/AwakeningScreen.java','c.fateDefinitions()', 'c.fates().candidates()')
        self.assertTrue(any('FATE_CATALOGUE' in e for e in validate(self.root)))

class AwakeningControlReadbackTest(unittest.TestCase):
    def evidence(self, text, size=(960,540)):
        from types import SimpleNamespace
        from tools.innate_fates_evidence import FateEvidence
        tmp=tempfile.TemporaryDirectory();self.addCleanup(tmp.cleanup)
        log=Path(tmp.name)/'client.log';log.write_text(text)
        evidence=object.__new__(FateEvidence)
        evidence.s=SimpleNamespace(game=SimpleNamespace(client_log=log,size=size))
        return evidence

    def test_actual_latest_control_rects(self):
        e=self.evidence('AWAKENING_UI gui=480x270 step=REVIEW\nAWAKENING_UI control=confirm x=28 y=230 w=424 h=19\n'
                        'AWAKENING_UI gui=480x270 step=fates\nAWAKENING_UI control=fate_robust x=28 y=230 w=138 h=19\n')
        self.assertEqual({'fate_robust':(28,230,138,19)},e.geometry())

    def test_stale_gui_cannot_supply_click_coordinates(self):
        e=self.evidence('AWAKENING_UI gui=480x270 step=REVIEW\nAWAKENING_UI control=confirm x=28 y=230 w=424 h=19\n',size=(640,480))
        with self.assertRaisesRegex(RuntimeError,'No current rendered'):e.geometry()

    def test_omitted_fate_fields_decode_to_codec_defaults(self):
        from tools.innate_fates_evidence import FateEvidence
        omitted={'revision':5,'awakening_session':12}
        explicit={**omitted,'selected':[],'confirmed':False,
                  'recovery_ready_at':0,'healing_ticks':0,'healing_per_tick':0.0,'hunter_ready_at':0}
        decoded=FateEvidence.decoded_state(omitted)
        self.assertEqual(explicit,decoded)
        self.assertEqual(FateEvidence.draft(FateEvidence.decoded_state(explicit)),FateEvidence.draft(decoded))
        self.assertNotIn('locked',decoded)
        self.assertNotIn('candidates',decoded)
        self.assertEqual(12,decoded['awakening_session'])
