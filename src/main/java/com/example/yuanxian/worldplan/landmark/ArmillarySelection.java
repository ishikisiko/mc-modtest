package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.cultivation.CultivationService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.SimpleContainerData;

/** 只接收选择和步进按钮，转移量由服务器限幅。数值跨越菜单的单个 16 位同步槽。 */
public final class ArmillarySelection extends SimpleContainerData {
    public static final int FROM = 10, TO = 20;
    public static final int MINUS_TEN = 30, MINUS = 31, PLUS = 32, PLUS_TEN = 33, ALL = 34;
    private static final int SOURCE = 0, TARGET = 1, AMOUNT = 2, BASE = 4;

    ArmillarySelection() {
        super(BASE + ArmillaryTransfer.IDS.size() * 4);
        set(TARGET,1);
    }

    private int read(int at) {
        return (get(at) & 65535) | get(at+1) << 16;
    }

    private void write(int at, int value) {
        set(at,value & 65535);
        set(at+1,value >>> 16);
    }

    public int source() { return get(SOURCE); }
    public int target() { return get(TARGET); }
    public int amount() { return read(AMOUNT); }
    public int score(int id) { return read(BASE+4*id); }
    public int trained(int id) { return read(BASE+4*id+2); }
    public int limit() { return ArmillaryTransfer.limit(trained(source()),score(target())); }

    void refresh(ServerPlayer player, boolean opening) {
        var state = CultivationService.aptitudes(player);
        int first = -1;
        for (int i = 0; i < ArmillaryTransfer.IDS.size(); i++) {
            String id = ArmillaryTransfer.IDS.get(i);
            int points = AptitudeRuntime.score(player,id);
            int trained = state.trained(id,points);
            write(BASE+4*i,points);
            write(BASE+4*i+2,trained);
            if (first < 0 && trained > 0) first = i;
        }
        if (opening && first >= 0) selectSource(first);
        clampAmount(amount());
    }

    private void selectSource(int index) {
        set(SOURCE,index);
        if (!ArmillaryTransfer.pair(source(),target())) {
            int first = index < ArmillaryTransfer.ELEMENTS ? 0 : ArmillaryTransfer.ELEMENTS;
            set(TARGET,first == index ? index+1 : first);
        }
    }

    private void clampAmount(long amount) {
        int max = limit();
        write(AMOUNT,Math.clamp(amount,Math.min(1,max),max));
    }

    boolean click(int button) {
        if (button >= FROM && button < FROM + ArmillaryTransfer.IDS.size()) {
            selectSource(button-FROM);
            clampAmount(1);
            return true;
        }
        if (button >= TO && button < TO + ArmillaryTransfer.IDS.size() && ArmillaryTransfer.pair(source(),button-TO)) {
            set(TARGET,button-TO);
            clampAmount(amount());
            return true;
        }
        long next = switch (button) {
            case MINUS_TEN -> amount()-10L;
            case MINUS -> amount()-1L;
            case PLUS -> amount()+1L;
            case PLUS_TEN -> amount()+10L;
            case ALL -> limit();
            default -> Long.MIN_VALUE;
        };
        if (next == Long.MIN_VALUE) return false;
        clampAmount(next);
        return true;
    }

    LandmarkProblem apply(ServerPlayer player) {
        return ArmillaryTransfer.apply(player,source(),target(),amount(),score(source()),score(target()));
    }
}
