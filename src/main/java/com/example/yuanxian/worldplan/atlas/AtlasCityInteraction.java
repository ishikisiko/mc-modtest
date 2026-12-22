package com.example.yuanxian.worldplan.atlas;

import java.util.Optional;

/** 区分点击和拖动的手势状态，不依赖界面。 */
public final class AtlasCityInteraction {
    public record Delta(double x, double y) { }
    private final double slop;
    private boolean held, dragged, suppressed;
    private double downX, downY, lastX, lastY, distance;
    private String pressedCity;

    public AtlasCityInteraction(double slop) {
        if (!Double.isFinite(slop) || slop<=0) throw new IllegalArgumentException("Invalid click slop");
        this.slop=slop;
    }
    public void press(double x, double y, String city) {
        held=true; dragged=false; suppressed=false; distance=0;
        downX=lastX=x; downY=lastY=y; pressedCity=city;
    }
    public Delta drag(double x, double y) {
        if (!held) return new Delta(0,0);
        boolean wasDragged=dragged;
        double dx=x-lastX, dy=y-lastY;
        motion(x,y);
        return !dragged ? new Delta(0,0) : wasDragged ? new Delta(dx,dy) : new Delta(x-downX,y-downY);
    }
    private void motion(double x, double y) {
        distance+=Math.hypot(x-lastX,y-lastY); lastX=x; lastY=y;
        if (distance>slop || Math.hypot(x-downX,y-downY)>slop) dragged=true;
    }
    public Optional<String> release(double x, double y, String city) {
        if (!held) return Optional.empty();
        motion(x,y);
        String selected=!dragged && !suppressed && pressedCity!=null && pressedCity.equals(city) ? city : null;
        cancel();
        return Optional.ofNullable(selected);
    }
    public boolean held() { return held; }
    public boolean dragged() { return dragged; }
    public void suppressClick() { suppressed=true; }
    public void cancel() { held=false; dragged=false; suppressed=false; pressedCity=null; }
}
