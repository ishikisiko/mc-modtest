"""十六套登记表。SETS[id](slim) 返回一套模型。"""
from . import huashen, jinwu, low, mid, taiyin, yuanying

SETS = {
    "xuantie": low.xuantie, "qi_moqing": low.moqing, "qi_tingyu": low.tingyu, "qi_chixia": low.chixia,
    "zhuji_baiqing_lingyun": mid.baiqing, "zhuji_yuheng_yizhuang": mid.yuheng, "zhuji_wuyao_yeque": mid.wuyao,
    "jindan_jinwu": jinwu.make, "jindan_taiyin": taiyin.make, "jindan_zixiao": mid.zixiao,
    "yuanying_xinghe": yuanying.xinghe, "yuanying_jiuse": yuanying.jiuse, "yuanying_qingdi": yuanying.qingdi,
    "huashen_taixu": huashen.taixu, "huashen_xuanji": huashen.xuanji, "huashen_dari": huashen.dari,
}
