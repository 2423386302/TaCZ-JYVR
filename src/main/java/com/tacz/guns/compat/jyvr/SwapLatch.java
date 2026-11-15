package com.tacz.guns.compat.jyvr;
/** One swap per button press; subsequent firing requires released triggers after the swap. */
public final class SwapLatch {
    private boolean down,blocked;
    private long unlockAt,nextSwap;
    public void reset(){down=blocked=false;unlockAt=nextSwap=0;}
    public boolean press(boolean pressed){boolean rising=pressed&&!down;down=pressed;return rising;}
    public boolean swap(long now){if(now<nextSwap)return false;blocked=true;unlockAt=now+300;nextSwap=now+300;return true;}
    public void update(boolean triggerDown,long now){if(blocked&&!triggerDown&&now>=unlockAt)blocked=false;}
    public boolean blocked(){return blocked;}
}
