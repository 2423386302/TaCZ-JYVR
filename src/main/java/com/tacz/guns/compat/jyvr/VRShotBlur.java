package com.tacz.guns.compat.jyvr;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
/** Operates on the final LEFT/RIGHT eye image, after Oculus and Vivecraft composition. */
public final class VRShotBlur {
    private static final ScopeWorldCopy copy=new ScopeWorldCopy();
    private static boolean failed;
    private static final long[] lastHook=new long[2],lastDraw=new long[2];
    private static long previewUntil;
    private static String state="waiting for eye render";
    public static void close(){copy.close();failed=false;previewUntil=0;lastHook[0]=lastHook[1]=lastDraw[0]=lastDraw[1]=0;state="waiting for eye render";}
    public static int preview(){
        failed=false;previewUntil=System.nanoTime()+5_000_000_000L;
        var p=Minecraft.getInstance().player;
        if(p!=null)p.displayClientMessage(Component.literal("关闭聊天后预览开火模糊，5 秒后自动结束；/jyvr blur status 查看左右眼状态。"),false);
        return 1;
    }
    public static int status(){
        long now=System.nanoTime();var p=Minecraft.getInstance().player;
        if(p!=null)p.displayClientMessage(Component.literal("模糊="+VRConfig.BLUR.get()+", 强度="+VRConfig.BLUR_STRENGTH.get()
            +", 着色器="+(VRScopeShader.shotBlur()!=null)+", 左/右眼回调="+(now-lastHook[0]<2_000_000_000L)+"/"+(now-lastHook[1]<2_000_000_000L)
            +", 左/右眼最近绘制="+(now-lastDraw[0]<10_000_000_000L)+"/"+(now-lastDraw[1]<10_000_000_000L)+", 状态="+state),false);
        return 1;
    }
    private static RenderTarget eyeTarget(int eye)throws ReflectiveOperationException{
        Object holder=VivecraftAccess.call("org.vivecraft.client_vr.ClientDataHolderVR","getInstance",null);
        Object renderer=holder.getClass().getField("vrRenderer").get(holder);
        return ((RenderTarget[])renderer.getClass().getField("framebufferEye").get(renderer))[eye];
    }
    public static void render(){
        String pass=VRClient.pass();int eye="LEFT".equals(pass)?0:"RIGHT".equals(pass)?1:-1;if(eye<0)return;
        long now=System.nanoTime();lastHook[eye]=now;
        var mc=Minecraft.getInstance();
        if(failed||mc.player==null||mc.level==null||mc.screen!=null||mc.isPaused())return;
        float strength=now<previewUntil?1f:VRRecoil.blur();ShaderInstance shader=VRScopeShader.shotBlur();
        if(strength<.001f)return;
        if(shader==null){state="shader unavailable";return;}
        int draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport=new int[4];GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean stencil=GL11.glIsEnabled(GL11.GL_STENCIL_TEST),scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        var colorMask=org.lwjgl.BufferUtils.createByteBuffer(4);GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK,colorMask);
        var previousShader=RenderSystem.getShader();int texture=RenderSystem.getShaderTexture(0);
        try{
            RenderTarget target=eyeTarget(eye);
            if(target==null||target.width<1||target.height<1){state="eye framebuffer unavailable";return;}
            if(!copy.capture(target.frameBufferId,GL30.GL_COLOR_ATTACHMENT0,0,0,target.width,target.height)){state="eye copy failed";return;}
            target.bindWrite(true);
            RenderSystem.disableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableBlend();RenderSystem.disableCull();
            // Raw temporary toggles preserve RenderSystem's cached scissor state when restored below.
            GL11.glDisable(GL11.GL_STENCIL_TEST);GL11.glDisable(GL11.GL_SCISSOR_TEST);RenderSystem.colorMask(true,true,true,true);
            RenderSystem.setShader(()->shader);RenderSystem.setShaderTexture(0,copy.texture());
            shader.safeGetUniform("TexelSize").set(1f/target.width,1f/target.height);
            shader.safeGetUniform("Strength").set(strength);
            shader.safeGetUniform("Direction").set(1f,0f);
            drawQuad();
            if(!copy.capture(target.frameBufferId,GL30.GL_COLOR_ATTACHMENT0,0,0,target.width,target.height)){state="horizontal blur copy failed";return;}
            target.bindWrite(true);RenderSystem.setShaderTexture(0,copy.texture());
            shader.safeGetUniform("Direction").set(0f,1f);
            drawQuad();lastDraw[eye]=now;state="final eye Gaussian blur rendered";
        }catch(ReflectiveOperationException|RuntimeException e){failed=true;state=e.getClass().getSimpleName();com.tacz.guns.GunMod.LOGGER.warn("VR final-eye blur failed",e);}
        finally{
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);
            RenderSystem.viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            RenderSystem.setShader(()->previousShader);RenderSystem.setShaderTexture(0,texture);
            RenderSystem.depthMask(mask);if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
            if(stencil)GL11.glEnable(GL11.GL_STENCIL_TEST);else GL11.glDisable(GL11.GL_STENCIL_TEST);
            if(scissor)GL11.glEnable(GL11.GL_SCISSOR_TEST);else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            RenderSystem.colorMask(colorMask.get(0)!=0,colorMask.get(1)!=0,colorMask.get(2)!=0,colorMask.get(3)!=0);
        }
    }
    private static void drawQuad(){
        var b=Tesselator.getInstance().getBuilder();b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        b.vertex(-1,-1,0).uv(0,0).endVertex();b.vertex(1,-1,0).uv(1,0).endVertex();
        b.vertex(1,1,0).uv(1,1).endVertex();b.vertex(-1,1,0).uv(0,1).endVertex();
        BufferUploader.drawWithShader(b.end());
    }
}
