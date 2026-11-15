package com.tacz.guns.compat.jyvr;
/** Per-hand trigger latch and charging, independent of rendering and the main-hand operator. */
public final class OffhandTrigger {
    private boolean fired,charging;
    public float progress(){return progress;}
    public boolean charging(){return charging;}
    private float progress;
    public void reset(){fired=false;charging=false;progress=0;}
    public float update(boolean down,boolean continuous,boolean ready,String type,float increase,float decrease,
                        float max,float threshold,float spent,boolean duringCooldown){
        if(!down)fired=false;
        boolean pressing=down&&(continuous||!fired);
        boolean canCharge=ready||duringCooldown;
        charging=type!=null&&canCharge&&(pressing||("DELAY".equals(type)&&progress>0));
        boolean shoot=false;
        if(type==null){shoot=pressing&&ready;progress=0;}
        else if("HOLD".equals(type)){
            if(charging&&canCharge)progress=Math.min(max,progress+increase);
            else if(!down&&ready&&progress>=threshold)shoot=true;
            else progress=Math.max(0,progress-decrease);
        }else if((charging||("DELAY".equals(type)&&progress>0))&&canCharge){
            progress=Math.min(max,progress+increase);shoot=ready&&progress>=max;
        }else progress=Math.max(0,progress-decrease);
        if(!shoot)return -1;
        float result=progress;fired=true;
        progress=type==null||"DELAY".equals(type)||"HOLD".equals(type)?0:Math.max(0,progress-spent);
        return result;
    }
}
