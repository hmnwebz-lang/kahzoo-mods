package kahzoo.mixin;

import kahzoo.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Visual pose for your own model only. Nothing is sent to the server.
@Mixin(HumanoidModel.class)
public abstract class EmoteMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void kahzoo$emote(HumanoidRenderState state, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        int emote = Menu.playingEmote();
        if (emote < 0 || player == null || !(state instanceof AvatarRenderState avatar) || avatar.id != player.getId()) return;
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        float s = (float) Math.sin((System.currentTimeMillis() % 100000) / 1000.0 * 8);
        switch (emote) {
            case 0 -> { m.rightArm.xRot = 0; m.rightArm.zRot = 2.5f + s * 0.35f; }          // wave
            case 1 -> { m.rightArm.zRot = 1.2f + s; m.leftArm.zRot = -1.2f + s;             // dance
                        m.rightArm.xRot = 0; m.leftArm.xRot = 0; m.head.zRot = s * 0.2f; }
            case 2 -> { m.rightLeg.xRot = s * 0.9f; m.leftLeg.xRot = -s * 0.9f;             // griddy
                        m.rightArm.xRot = -1.3f + s * 0.9f; m.leftArm.xRot = -1.3f - s * 0.9f; m.head.xRot = 0.2f; }
            case 3 -> { m.rightArm.xRot = -1.4f + s * 0.5f; m.leftArm.xRot = -1.4f - s * 0.5f; // 67
                        m.rightArm.zRot = 0.2f; m.leftArm.zRot = -0.2f; }
            case 4 -> { m.rightArm.xRot = 0; m.leftArm.xRot = 0;                            // cheer
                        m.rightArm.zRot = 2.6f + s * 0.2f; m.leftArm.zRot = -2.6f - s * 0.2f; }
            case 5 -> { m.rightArm.xRot = 0; m.rightArm.zRot = 1.9f;                        // dab
                        m.leftArm.xRot = -1.7f; m.leftArm.yRot = 0.9f; m.head.xRot = 0.5f; m.head.yRot = -0.5f; }
            case 6 -> { m.rightArm.xRot = -2.3f; m.rightArm.yRot = -0.6f; }                 // salute
            default -> { m.head.yRot = s * 0.8f; m.rightArm.zRot = 0.6f; m.leftArm.zRot = -0.6f; } // shrug
        }
    }
}
