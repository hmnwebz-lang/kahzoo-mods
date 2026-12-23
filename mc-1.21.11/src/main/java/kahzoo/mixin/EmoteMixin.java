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
            case 2 -> {                                                                 // griddy
                double t = (System.currentTimeMillis() % 100000) / 1000.0;
                float step = (float) Math.sin(t * 11), swing = (float) Math.sin(t * 5.5);
                m.rightLeg.xRot = -Math.max(0, step) * 1.1f;      // heel taps, one foot then the other
                m.leftLeg.xRot = -Math.max(0, -step) * 1.1f;
                if (t % 3.0 < 2.0) {                              // both arms swing together
                    m.rightArm.xRot = swing * 1.2f; m.leftArm.xRot = swing * 1.2f;
                    m.rightArm.zRot = 0.25f; m.leftArm.zRot = -0.25f; m.head.xRot = 0.15f + swing * 0.15f;
                } else {                                          // "glasses" over the eyes
                    m.rightArm.xRot = -2.1f; m.leftArm.xRot = -2.1f;
                    m.rightArm.yRot = -0.55f; m.leftArm.yRot = 0.55f; m.head.zRot = step * 0.15f;
                }
            }
            case 3 -> { m.rightArm.xRot = -1.4f + s * 0.5f; m.leftArm.xRot = -1.4f - s * 0.5f; // 67
                        m.rightArm.zRot = 0.2f; m.leftArm.zRot = -0.2f; }
            case 4 -> { m.rightArm.xRot = 0; m.leftArm.xRot = 0;                            // cheer
                        m.rightArm.zRot = 2.6f + s * 0.2f; m.leftArm.zRot = -2.6f - s * 0.2f; }
            case 5 -> { m.rightArm.xRot = 0; m.rightArm.zRot = 1.9f;                        // dab
                        m.leftArm.xRot = -1.7f; m.leftArm.yRot = 0.9f; m.head.xRot = 0.5f; m.head.yRot = -0.5f; }
            case 6 -> { m.rightArm.xRot = -2.3f; m.rightArm.yRot = -0.6f; }                 // salute
            case 7 -> { m.head.yRot = s * 0.8f; m.rightArm.zRot = 0.6f; m.leftArm.zRot = -0.6f; } // shrug
            case 8 -> { m.rightArm.xRot = -1.4f; m.leftArm.xRot = -1.4f;                    // clap
                        m.rightArm.yRot = -0.45f - s * 0.3f; m.leftArm.yRot = 0.45f + s * 0.3f; }
            case 9 -> { float out = s > 0 ? 2.4f : 0.1f; m.rightArm.xRot = 0; m.leftArm.xRot = 0; // jumping jacks
                        m.rightArm.zRot = out; m.leftArm.zRot = -out;
                        m.rightLeg.zRot = s > 0 ? 0.35f : 0; m.leftLeg.zRot = s > 0 ? -0.35f : 0; }
            case 10 -> { m.rightArm.xRot = s * 0.7f; m.leftArm.xRot = s * 0.7f;             // floss
                         m.rightArm.zRot = s * 0.8f; m.leftArm.zRot = s * 0.8f; m.body.zRot = -s * 0.1f; }
            case 11 -> { m.rightArm.xRot = -1.55f + s * 0.08f; m.leftArm.xRot = -1.55f - s * 0.08f; // zombie
                         m.head.zRot = 0.25f; }
            case 12 -> { float r = s > 0 ? 1 : 0; m.rightArm.xRot = -1.57f * r; m.leftArm.xRot = -1.57f * (1 - r); // robot
                         m.head.yRot = s > 0 ? 0.5f : -0.5f; }
            case 13 -> { m.rightArm.xRot = 0; m.leftArm.xRot = 0;                           // flex
                         m.rightArm.zRot = 1.9f + s * 0.25f; m.leftArm.zRot = -1.9f - s * 0.25f;
                         m.rightArm.yRot = -0.6f; m.leftArm.yRot = 0.6f; }
            case 14 -> { m.rightArm.xRot = -1.57f; m.rightArm.yRot = s * 0.15f; m.head.zRot = s * 0.1f; } // point
            case 15 -> { m.rightArm.xRot = 0; m.leftArm.xRot = 0; m.rightArm.zRot = 1.57f; m.leftArm.zRot = -1.57f; } // T-pose
            case 16 -> { m.rightArm.xRot = -2.2f; m.rightArm.yRot = -0.7f; m.head.xRot = 0.6f; m.head.yRot = s * 0.15f; } // facepalm
            case 17 -> { float a = (System.currentTimeMillis() % 600) / 600f * 6.283f;          // helicopter
                         m.rightArm.xRot = 0; m.leftArm.xRot = 0; m.rightArm.zRot = 1.57f; m.leftArm.zRot = -1.57f;
                         m.rightArm.yRot = a; m.leftArm.yRot = a; }
            case 18 -> { m.rightLeg.xRot = -1.5f; m.leftLeg.xRot = -1.5f; m.rightLeg.yRot = 0.2f; m.leftLeg.yRot = -0.2f; // air sit
                         m.rightArm.xRot = -0.5f; m.leftArm.xRot = -0.5f; }
            case 19 -> {                                                                 // moonwalk
                float p = (System.currentTimeMillis() % 1400) / 700f;
                moonStep(m.rightLeg, p);
                moonStep(m.leftLeg, (p + 1) % 2);
                float glide = (float) Math.sin(p * Math.PI);
                m.rightArm.xRot = glide * 0.45f; m.leftArm.xRot = -glide * 0.45f;
                m.head.xRot = 0.25f; m.head.yRot = glide * 0.12f;
            }
            case 20 -> { m.head.xRot = 0.3f + s * 0.6f; m.rightArm.xRot = -2.6f; m.rightArm.zRot = 0.3f; } // headbang
            case 21 -> { m.rightArm.xRot = -3.0f; m.leftArm.xRot = 0.3f; m.head.xRot = -0.3f; }    // superhero
            case 22 -> { m.rightArm.xRot = -2.5f + s * 0.6f; m.leftArm.xRot = -2.5f + s * 0.6f; m.head.xRot = -0.4f; } // praise
            case 23 -> { float a = (System.currentTimeMillis() % 1200) / 1200f * 6.283f;       // swim
                         m.rightArm.xRot = -a; m.leftArm.xRot = -a - 3.14f;
                         m.rightLeg.xRot = s * 0.4f; m.leftLeg.xRot = -s * 0.4f; }
            case 24 -> { m.rightArm.xRot = -0.5f + s; m.leftArm.xRot = -0.5f + s;             // orange justice
                         m.rightArm.yRot = -0.45f * Math.max(0, s); m.leftArm.yRot = 0.45f * Math.max(0, s);
                         m.rightArm.zRot = 0.3f; m.leftArm.zRot = -0.3f; m.head.zRot = s * 0.2f;
                         m.rightLeg.zRot = Math.max(0, s) * 0.25f; m.leftLeg.zRot = -Math.max(0, -s) * 0.25f; }
            case 25 -> { m.rightArm.xRot = -2.1f; m.rightArm.yRot = -0.65f;                   // take the L
                         m.leftArm.xRot = s * 0.6f; m.leftArm.zRot = -0.5f;
                         m.rightLeg.zRot = Math.max(0, s) * 0.8f; m.leftLeg.zRot = -Math.max(0, -s) * 0.8f; }
            case 26 -> { m.rightArm.xRot = -1.0f + s * 0.45f; m.leftArm.xRot = -1.0f - s * 0.45f; // rickroll
                         m.rightArm.yRot = -0.35f; m.leftArm.yRot = 0.35f; m.head.zRot = s * 0.18f;
                         m.rightLeg.xRot = s * 0.2f; m.leftLeg.xRot = -s * 0.2f; }
            case 27 -> { boolean high = beat(2) == 0;                                         // disco
                         m.rightArm.xRot = high ? -0.2f : -0.7f; m.rightArm.zRot = high ? 2.5f : -0.5f;
                         m.leftArm.zRot = -0.55f; m.head.yRot = high ? 0.35f : -0.35f; }
            case 28 -> { m.rightArm.xRot = -1.15f + Math.abs(s) * 0.25f; m.leftArm.xRot = m.rightArm.xRot; // gangnam
                         m.rightArm.yRot = -0.55f; m.leftArm.yRot = 0.55f;
                         m.rightLeg.zRot = 0.25f; m.leftLeg.zRot = -0.25f;
                         m.rightLeg.xRot = -Math.max(0, s) * 0.7f; m.leftLeg.xRot = -Math.max(0, -s) * 0.7f; }
            case 29 -> { switch (beat(4)) {                                                   // macarena
                             case 0 -> { m.rightArm.xRot = -1.57f; m.leftArm.xRot = -1.57f; }
                             case 1 -> { m.rightArm.xRot = -2.8f; m.leftArm.xRot = -2.8f; m.rightArm.zRot = -0.35f; m.leftArm.zRot = 0.35f; }
                             case 2 -> { m.rightArm.xRot = -1.3f; m.leftArm.xRot = -1.3f; m.rightArm.yRot = -0.8f; m.leftArm.yRot = 0.8f; }
                             default -> { m.rightArm.zRot = 0.6f; m.leftArm.zRot = -0.6f; m.head.zRot = s * 0.2f; }
                         } }
            case 30 -> { m.rightArm.xRot = -0.8f; m.leftArm.xRot = -0.8f;                     // carlton
                         m.rightArm.zRot = s * 0.9f; m.leftArm.zRot = s * 0.9f; m.head.yRot = s * 0.5f; }
            case 31 -> { m.rightArm.zRot = 0.8f + s * 0.55f; m.leftArm.zRot = -0.8f - s * 0.55f; // chicken
                         m.head.xRot = s * 0.3f; m.rightLeg.zRot = 0.15f; m.leftLeg.zRot = -0.15f; }
            default -> { m.rightArm.xRot = -0.8f + s * 0.35f; m.rightArm.yRot = -0.6f;        // air guitar
                         m.leftArm.xRot = -1.3f; m.leftArm.zRot = -0.9f; m.head.xRot = 0.25f + s * 0.25f; }
        }
    }

    // Slide back flat on the floor, then lift the foot and bring it forward
    private static void moonStep(net.minecraft.client.model.geom.ModelPart leg, float p) {
        if (p < 1) leg.xRot = -0.55f + p * 1.05f;
        else {
            leg.xRot = 0.5f - (p - 1) * 1.05f;
            leg.y -= (float) Math.sin((p - 1) * Math.PI) * 2.5f;
        }
    }

    private static int beat(int steps) {
        return (int) (System.currentTimeMillis() / 450 % steps);
    }
}
