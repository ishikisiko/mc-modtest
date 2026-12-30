#!/usr/bin/env python3
"""Fate data and authority contract. Static evidence never substitutes for actual lifecycle/UI checks."""
from __future__ import annotations
import argparse
import json
import math
from pathlib import Path
import re
import zipfile

import sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from tools.validate_cultivation_initiation import _strip_java_comments, _method_body

ROOT = Path(__file__).resolve().parents[1]
JAVA = 'src/main/java/com/example/yuanxian/'
DATA = 'src/main/resources/data/yuanxian/yuanxian/innate_fate'
EFFECTS = {'hearing_range','opening_gift','treasure_range','treasure_chance','treasure_ticks','sect_kinship','wall_fraction','wall_ticks','wall_stun_ticks','wall_cooldown','reflect_chance','reflect_fraction','reflect_cooldown','earth_resistance','dissolve_chance','dissolve_cooldown','water_resistance','harm_immunity','companion_sword','sacred_heart',
           'alchemy_initial_aptitude','forging_initial_aptitude','crafting_mean_shift','crafting_variance_multiplier','school_study','school_mastery','herbal_find_chance','metal_bonus','wood_bonus','water_bonus','earth_bonus','metal_armor_break_fraction','metal_armor_break_ticks','water_slow_fraction','water_slow_ticks','water_slow_cooldown','ground_knockback','everlasting','body_health_bonus','body_defense_bonus','healing_bonus','jingang_adaptation','phoenix','health','speed','knockback','fall_reduction','gain','study','lifesteal_fraction','lifesteal_cap_fraction','fire_bonus','environment_fire_reduction',
           'recovery_threshold','recovery_fraction','recovery_ticks','recovery_cooldown','hunter_bonus',
           'hunter_recovery','hunter_cooldown','low_threshold','low_reduction','low_knockback','damage_bonus',
           'low_speed','low_speed_threshold','power_cap_bonus','skill_refund_fraction',
           'pill_healing_bonus','pill_shield_fraction','pill_shield_ticks','pill_shield_cooldown',
           'air_dodge','dodge_speed_bonus','dodge_speed_ticks',
           'sword_aptitude_points','spear_aptitude_points','fist_aptitude_points',
           'metal_aptitude_points','wood_aptitude_points','water_aptitude_points','fire_aptitude_points','earth_aptitude_points',
           'spear_wound_ticks','spear_wound_range','spear_wound_fraction','spear_wound_cooldown',
           'spear_line_ticks','spear_line_multiplier','spear_line_push_range','spear_line_targets','spear_line_cooldown',
           'muster_ticks','muster_volleys','muster_fraction','muster_target_hits',
           'fist_launch_range','fist_crash_targets','fist_crash_fraction','fist_boss_fraction','fist_launch_cooldown',
           'fist_parry_ticks','fist_parry_limit','fist_parry_cooldown','beast_forms',
           'heart_window_ticks','heart_opening_ticks','heart_cooldown','heart_critical_bonus',
           'fire_burn_fraction','fire_burn_ticks','fire_burn_interval_ticks','fire_burst_hits','fire_burst_multiplier','fire_burst_cooldown_ticks',
           'sword_stack_bonus','sword_max_stacks','sword_timeout_ticks','bones_threshold','bones_damage_bonus','bones_knockback_radius','bones_knockback_strength'}

def validate(root: Path = ROOT, jar: Path | None = None) -> list[str]:
    errors=[]
    def need(ok, message):
        if not ok: errors.append(message)
    def read(path):
        try:return (root/path).read_text()
        except OSError:errors.append('Missing '+str(path));return ''
    try:
        definitions={p.stem:json.loads(p.read_text()) for p in sorted((root/DATA).glob('*.json'))}
        rules=json.loads(read('src/main/resources/data/yuanxian/fates/rules.json'))
        langs=[json.loads(read('src/main/resources/assets/yuanxian/lang/'+l+'.json')) for l in ('en_us','zh_cn')]
    except (ValueError,TypeError) as e:return ['Fate JSON: '+str(e)]
    need(any(d.get('enabled', True) for d in definitions.values()), 'FATE_POOL: empty catalogue')
    for name,d in definitions.items():
        tier=d.get('tier');need(type(tier) is int and 0<=tier<=5, 'FATE_TIER: '+name)
        need(type(d.get('cost')) is int and d.get('cost')==tier+1 if type(tier) is int else False,'FATE_COST: '+name)
        need(isinstance(d.get('group'),str) and bool(d['group']),'FATE_GROUP: '+name)
        for k in ('translation_key','description_key'):need(all(d.get(k) in lang for lang in langs),'FATE_LANG: '+name+' '+k)
        effects=d.get('effects')
        need(type(d.get('npc_eligible',True)) is bool,'FATE_NPC_ELIGIBLE: '+name)
        placeholder=d.get('placeholder',False)
        need(type(placeholder) is bool,'FATE_PLACEHOLDER: '+name)
        need(isinstance(effects,dict) and (bool(effects) or placeholder is True),'FATE_EFFECTS: '+name)
        if placeholder is True:
            need(effects=={},'FATE_PLACEHOLDER_EFFECTS: '+name)
            for lang,marker in zip(langs,('no gameplay effects','暂无实际效果')):
                need(marker in lang.get(d.get('description_key'),''),'FATE_PLACEHOLDER_LABEL: '+name)
        if not isinstance(effects,dict):continue
        for k,v in effects.items():
            need(k in EFFECTS,'FATE_EFFECT_UNKNOWN: '+name+' '+k)
            valid=type(v) in (int,float) and math.isfinite(v)
            if k in ('alchemy_initial_aptitude','forging_initial_aptitude'):valid=valid and v==int(v) and 0<=v<=2_147_483_647
            elif k.endswith('_aptitude_points'):valid=valid and v==int(v) and 0<v<=2_147_483_647
            elif k=='crafting_mean_shift':valid=valid and abs(v)<=10000
            elif k=='crafting_variance_multiplier':valid=valid and 0<v<=10000
            elif k.endswith(('ticks','cooldown')):valid=valid and v==int(v) and 1<=v<=24000
            elif k in ('spear_line_multiplier','fist_parry_limit'):valid=valid and 0<v<=10
            elif k.endswith(('_targets','_hits')) or k in ('sword_max_stacks','muster_volleys'):valid=valid and v==int(v) and 1<=v<=64
            elif k=='bones_knockback_radius':valid=valid and 0<v<=16
            elif k.endswith('_range'):valid=valid and 0<v<=32
            else:valid=valid and (-.9 if k=='health' else 0)<=v<=1
            need(valid,'FATE_EFFECT_VALUE: '+name+' '+k)
            need(all('fate.yuanxian.effect.'+k in lang for lang in langs),'FATE_EFFECT_LANG: '+k)
        need(('crafting_mean_shift' in effects)==('crafting_variance_multiplier' in effects),'FATE_CRAFTING_MODIFIER: '+name)
        if effects.get('metal_armor_break_fraction',0)>0:need(effects.get('metal_armor_break_ticks',0)>0,'FATE_METAL_AFFINITY: '+name)
        if effects.get('water_slow_fraction',0)>0:need(all(effects.get(k,0)>0 for k in ('water_slow_ticks','water_slow_cooldown')),'FATE_WATER_AFFINITY: '+name)
        for mechanism in ('jingang_adaptation','phoenix','everlasting'):
            if mechanism in effects:
                need(effects[mechanism]==1,'FATE_SPIRIT_MECHANISM: '+name)
                need(all('占位' not in lang.get(d.get('translation_key'),'') and 'Placeholder' not in lang.get(d.get('translation_key'),'') for lang in langs),'FATE_SPIRIT_LABEL: '+name)
        if effects.get('jingang_adaptation',0)>0:need(effects.get('body_health_bonus',0)>0 and effects.get('body_defense_bonus',0)>0,'FATE_SPIRIT_BODY: '+name)
        if effects.get('phoenix',0)>0:need(all(effects.get(k,0)>0 for k in ('body_health_bonus','healing_bonus','fire_bonus')) and effects.get('environment_fire_reduction')==1,'FATE_PHOENIX_BODY: '+name)
        if effects.get('lifesteal_fraction',0)>0:need(effects.get('lifesteal_cap_fraction',0)>0,'FATE_LIFESTEAL: '+name)
        if effects.get('recovery_fraction',0)>0:need(all(effects.get(k,0)>0 for k in ('recovery_threshold','recovery_ticks','recovery_cooldown')),'FATE_RECOVERY: '+name)
        if effects.get('hunter_recovery',0)>0:need(effects.get('hunter_cooldown',0)>0,'FATE_HUNTER: '+name)
        if effects.get('pill_shield_fraction',0)>0:need(all(effects.get(k,0)>0 for k in ('pill_shield_ticks','pill_shield_cooldown')),'FATE_PILL_SHIELD: '+name)
        if effects.get('bones_threshold',0)>0:need(all(effects.get(k,0)>0 for k in ('bones_damage_bonus','bones_knockback_radius','bones_knockback_strength')),'FATE_BONES: '+name)
        if effects.get('air_dodge',0)>0:
            need(effects['air_dodge']==1 and all(effects.get(k,0)>0 for k in ('dodge_speed_bonus','dodge_speed_ticks')),'FATE_WIND: '+name)
        if effects.get('heart_critical_bonus',0)>0:
            need(all(effects.get(k,0)>0 for k in ('heart_window_ticks','heart_opening_ticks','heart_cooldown')),'FATE_HEART: '+name)
        if effects.get('fire_burn_fraction',0)>0:
            need(all(effects.get(k,0)>0 for k in ('fire_burn_ticks','fire_burn_interval_ticks','fire_burst_hits','fire_burst_multiplier','fire_burst_cooldown_ticks')),'FATE_FIRE: '+name)
        if effects.get('sword_stack_bonus',0)>0:
            need(all(effects.get(k,0)>0 for k in ('sword_max_stacks','sword_timeout_ticks')),'FATE_SWORD: '+name)
        if effects.get('sword_stack_bonus',0)>0 or effects.get('heart_critical_bonus',0)>0:
            skill=d.get('derived_skill','')
            need(isinstance(skill,str) and re.fullmatch(r'[a-z0-9_.-]+:[a-z0-9_/.-]+',skill) is not None,'FATE_DERIVED_SKILL: '+name)
            if isinstance(skill,str) and ':' in skill:
                ns,path=skill.split(':',1)
                target=root/'src/main/resources/data'/ns/'combat/skill'/(path+'.json')
                need(target.is_file(),'FATE_DERIVED_SKILL: missing '+skill)
        need(type(d.get('minimum_aptitude',0)) is int and d.get('minimum_aptitude',0)>=0 and 1<=d.get('maximum_roots',5)<=5,'FATE_ROOT: '+name)
    if definitions.get('everlasting_embryo',{}).get('effects',{}).get('everlasting',0)>0:
        growth=json.loads(read('src/main/resources/data/yuanxian/fates/everlasting.json'))
        need(growth.get('lifespan_bonus')==.5 and growth.get('credit_step')==.5,'FATE_EVERLASTING_PRECISION')
        need(growth.get('yearly')=={
            'yuanxian:mortal':[0,0,0], 'yuanxian:qi_refining':[4,.5,.5],
            'yuanxian:foundation_establishment':[6,1,.5], 'yuanxian:golden_core':[8,1.5,1]},'FATE_EVERLASTING_RATES')
        need('EverlastingState.CODEC).copyOnDeath()' in read(JAVA+'cultivation/CultivationAttachments.java'),'FATE_EVERLASTING_PERSISTENCE')
        need('player.setData(CultivationAttachments.EVERLASTING.get(), replacement)' in read(JAVA+'cultivation/CultivationService.java'),'FATE_EVERLASTING_WRITER')
        for p in (root/(JAVA+'cultivation')).rglob('*.java'):
            if p.name!='CultivationService.java':need(not re.search(r'\.setData\(CultivationAttachments\.EVERLASTING',p.read_text()),'FATE_EVERLASTING_WRITER: '+p.name)
    need(type(rules.get('request_ticks')) is int and rules['request_ticks']>0,'FATE_THROTTLE')
    service=read(JAVA+'cultivation/CultivationService.java')
    need('player.setData(CultivationAttachments.FATES.get(), replacement)' in service,'FATE_WRITER: service boundary missing')
    for p in (root/(JAVA+'cultivation')).rglob('*.java'):
        if p.name!='CultivationService.java':need(not re.search(r'\.setData\(CultivationAttachments\.FATES',p.read_text()),'FATE_WRITER: '+p.name)
    attachment=read(JAVA+'cultivation/CultivationAttachments.java')
    need('FateState.CODEC).copyOnDeath()' in attachment,'FATE_PERSISTENCE: copyOnDeath required')
    payload=read(JAVA+'cultivation/network/FateIntentPayload.java')
    need(bool(re.search(r'record\s+FateIntentPayload\s*\(\s*long revision,\s*List<String> selected,\s*long sessionToken,\s*String school,\s*byte weapon\s*\)', _strip_java_comments(payload))),
         'FATE_INTENT: only revision, selected IDs, session, school and weapon fields are allowed')
    need('ByteBufCodecs.list(FateSelection.MAX_POINTS)' in payload and 'stringUtf8(FateSelection.ID_LENGTH)' in payload,
         'FATE_INTENT: bound the ID count and each ID before decoding')
    runtime=read(JAVA+'cultivation/fate/FateRuntime.java')
    for token in ('BYPASSES_INVULNERABILITY','LivingDropsEvent','FateActors.recoverPower','replaceFates','addPermanentModifier'):
        need(token in runtime,'FATE_RUNTIME: '+token)
    actors=_strip_java_comments(read(JAVA+'cultivation/fate/FateActors.java'))
    recovery=_method_body(actors,'recoverPower') or ''
    need('CultivationService.recoverSpiritualPower' in recovery,'FATE_RECOVERY: player service missing')
    need('NpcCultivationRuntime.recover' in recovery,'FATE_RECOVERY: NPC service missing')
    need('FateSelection.transition' in read(JAVA+'cultivation/fate/FateService.java'),'FATE_AUTHORITY: production must use tested transition')
    page=_strip_java_comments(read(JAVA+'client/hmenu/SelfPage.java')+'\n'+read(JAVA+'client/hmenu/Fates.java'))
    need('extends MenuPage' in page and 'PanelContext' in page, 'FATE_PANEL')
    need('RESUME_FATES' in page, 'FATE_PANEL: resume through the server session')
    need(not re.search(r'sendFate|FateIntentPayload|selection\s*\^=', page), 'FATE_PANEL_READONLY: never select fates in the profile')
    screen=_strip_java_comments(read(JAVA+'client/cultivation/AwakeningScreen.java'))
    need('c.fateDefinitions()' in screen and '.candidates()' not in screen, 'FATE_CATALOGUE: show the synced registry')
    need('extends Screen' in screen and 'sessionToken' in screen and 'sendFate' in screen, 'FATE_AWAKENING_SCREEN: independent session-bound screen required')
    need('AwakeningClosePayload' in screen or 'sendAwakeningClose' in screen, 'FATE_SESSION_CLOSE: screen must close the session')
    sessions=_strip_java_comments(read(JAVA+'cultivation/fate/SteleAwakeningSessions.java'))
    valid=_method_body(sessions, 'valid') or ''
    # Pure numeric transitions are tested in Java; these checks enforce the world authority boundary.
    for token in ('SPIRIT_TESTING_STELE', 'isAlive', 'isRemoved', 'isSpectator', 'dimension', 'hasChunkAt', 'canInteractWithBlock'):
        need(token in sessions, 'FATE_STELE_GATE: '+token)
    need(bool(valid) and ('token' in valid.lower()), 'FATE_STELE_GATE: validate the submitted token')
    for token in ('PlayerLoggedOutEvent','PlayerChangedDimensionEvent','LivingDeathEvent','EntityTeleportEvent','ServerStoppingEvent','ServerTickEvent'):
        need(token in sessions, 'FATE_SESSION_LIFECYCLE: '+token)
    service_source=_strip_java_comments(read(JAVA+'cultivation/fate/FateService.java'))
    intent=_method_body(service_source, 'intent') or ''
    need('SteleAwakeningSessions.valid' in intent, 'FATE_SESSION_AUTHORITY: network intent must revalidate stele session')
    need('FateSelection.transition' not in intent or intent.find('SteleAwakeningSessions.valid') < intent.find('FateSelection.transition'), 'FATE_SESSION_AUTHORITY: validate session before transition')
    for name, fields in (('AwakeningOpenPayload', r'(?:java\.util\.)?Optional<BlockPos> stelePos,\s*long sessionToken'), ('AwakeningClosePayload', r'long sessionToken')):
        source=_strip_java_comments(read(JAVA+'cultivation/network/'+name+'.java'))
        need(bool(re.search(r'record\s+'+name+r'\s*\(\s*'+fields+r'\s*\)',source)), 'FATE_SESSION_PAYLOAD: '+name)
    opener=_strip_java_comments(read(JAVA+'block/SpiritTestingSteleBlock.java'))
    for token in ('SteleAwakeningSessions.open', 'AwakeningOpenPayload', 'spiritualRoot().isEmpty()', 'syncToClient'):
        need(token in opener, 'FATE_STELE_OPEN: '+token)
    request=_method_body(service_source, 'request') or ''
    need('if (!authorized)' in request and 'FateSelection.transition' in request, 'FATE_SESSION_AUTHORITY: shared transition must reject unauthorized requests')
    diagnostic=_method_body(service_source, 'diagnosticIntent') or ''
    need('source.hasPermission(2)' in diagnostic, 'FATE_DIAGNOSTIC_PERMISSION: fixture bypass requires permission source')
    network=_strip_java_comments(read(JAVA+'cultivation/network/CultivationPayloads.java'))
    need('diagnosticIntent' not in network, 'FATE_DIAGNOSTIC_NETWORK: network cannot call fixture bypass')
    for p in (root/(JAVA+'cultivation')).rglob('*.java'):
        need(not re.search(r'import\s+(?:net\.minecraft\.client|com\.example\.yuanxian\.client)\.', _strip_java_comments(p.read_text())), 'FATE_CLIENT_IMPORT: '+p.name)
    if jar:
        try:
            with zipfile.ZipFile(jar) as z:
                files=[*sorted((root/DATA).glob('*.json')),root/'src/main/resources/data/yuanxian/fates/rules.json',root/'src/main/resources/data/yuanxian/fates/rework.json',
                       root/'src/main/resources/data/yuanxian/combat/fate_abilities.json',
                       root/'src/main/resources/data/yuanxian/fates/martial.json']
                for p in files:need(z.read(p.relative_to(root/'src/main/resources').as_posix())==p.read_bytes(),'FATE_JAR_RESOURCE: '+p.name)
                for name in ('FateState','FateService','FateRuntime','FateSelection','SteleAwakeningSessions','FateExtras','FateDefenses','HeavyHandRuntime','CompanionSwordRuntime','SacredHeart'):
                    need(f'com/example/yuanxian/cultivation/fate/{name}.class' in z.namelist(),'FATE_JAR_CLASS: '+name)
                for name in ('AwakeningOpenPayload','AwakeningClosePayload'):
                    need(f'com/example/yuanxian/cultivation/network/{name}.class' in z.namelist(), 'FATE_JAR_CLASS: '+name)
                need('com/example/yuanxian/client/cultivation/AwakeningScreen.class' in z.namelist(), 'FATE_JAR_CLASS: AwakeningScreen')
        except (OSError,KeyError,zipfile.BadZipFile) as e:errors.append('FATE_JAR: '+str(e))
    return errors

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--root',type=Path,default=ROOT);parser.add_argument('--jar',type=Path);args=parser.parse_args()
    errors=validate(args.root,args.jar)
    for e in errors:print(e)
    print('Innate fates: '+('FAIL' if errors else 'PASS'))
    return bool(errors)
if __name__=='__main__':raise SystemExit(main())
