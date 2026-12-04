package com.example.yuanxian.client.enchanting;

import com.example.yuanxian.client.workstation.MachineArt.Part;
import com.example.yuanxian.client.workstation.MachineControl;

import net.minecraft.network.chat.Component;

final class EngravedButton extends MachineControl {
    EngravedButton(int x, int y, int w, int h, Component label, OnPress press) {
        super(x, y, w, h, Part.RUNE, label, press);
    }

    EngravedButton(int x, int y, int w, int h, Part part, Component label, OnPress press) {
        super(x, y, w, h, part, label, press);
    }
}
