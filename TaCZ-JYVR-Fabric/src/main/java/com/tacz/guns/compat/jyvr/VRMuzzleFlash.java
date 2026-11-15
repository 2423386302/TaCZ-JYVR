package com.tacz.guns.compat.jyvr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.client.model.SlotModel;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.resource.modifier.custom.SilenceModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/** One random decision per shot, independent hand state, and a fresh transform for each eye. */
public final class VRMuzzleFlash {
    private static final SlotModel sprite=new SlotModel(true);
    private static boolean suppressed(ItemStack gun){
        if(!(gun.getItem() instanceof IGun g))return false;
        var id=g.getAttachmentId(gun,AttachmentType.MUZZLE);
        if(com.tacz.guns.api.DefaultAssets.isEmptyAttachmentId(id))id=g.getBuiltInAttachmentId(gun,AttachmentType.MUZZLE);
        return TimelessAPI.getCommonAttachmentIndex(id).map(i->{
            var modifier=i.getData().getModifier().get(SilenceModifier.ID);
            return modifier!=null&&modifier.getValue() instanceof it.unimi.dsi.fastutil.Pair<?,?> pair&&Boolean.TRUE.equals(pair.right());
        }).orElse(false);
    }
    public static void render(GunDisplayInstance display,ItemStack gun,PoseStack handSpace,Matrix4f muzzle){
        if(!VRRecoil.flash(gun)||suppressed(gun)||VRClient.scopeScene())return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();var pose=new PoseStack();
        pose.mulPose(handSpace.last().pose());pose.mulPose(muzzle);
        pose.last().normal().set(new org.joml.Matrix3f(pose.last().pose()).invert().transpose());
        var flash=display.getMuzzleFlash();
        // Refabricated's renew effect uses particle IDs and normally has no legacy texture.
        // An explicit disabled flash remains disabled; otherwise use the measured-muzzle fallback.
        if(flash!=null && flash.isRenew() && flash.getFirstPersonFlashId()==null)return;
        if(flash!=null && flash.getTexture()!=null){
            float scale=.5f*flash.getScale();pose.scale(scale,scale,scale);
            pose.mulPose(Axis.ZP.rotationDegrees(VRRecoil.flashRotation(gun)));pose.translate(0,-1,0);
            var type=RenderType.entityTranslucentEmissive(flash.getTexture());
            sprite.renderToBuffer(pose,buffers.getBuffer(type),15728880,OverlayTexture.NO_OVERLAY,-1);buffers.endBatch(type);
        }else{
            // Packs without a flash texture still get a small emissive flame at the measured muzzle.
            var type=RenderType.lightning();var out=buffers.getBuffer(type);
            for(int axis=0;axis<3;axis++){
                pose.pushPose();pose.mulPose(Axis.ZP.rotationDegrees(axis*60+VRRecoil.flashRotation(gun)));
                float[][] points={{-.055f,0,0},{.055f,0,0},{.012f,0,-.22f},{-.012f,0,-.22f}};
                for(var v:points)out.addVertex(pose.last().pose(),v[0],v[1],v[2]).setColor(1f,.65f,.08f,.9f);pose.popPose();
            }
            buffers.endBatch(type);
        }
    }
}
