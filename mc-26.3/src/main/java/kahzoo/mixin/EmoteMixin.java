package kahzoo.mixin;

import kahzoo.Emotes;
import kahzoo.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Poses players who are emoting. Only the model changes, never the player.
@Mixin(HumanoidModel.class)
public abstract class EmoteMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void kahzoo$emote(HumanoidRenderState state, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(state instanceof AvatarRenderState avatar) || !(level.getEntity(avatar.id) instanceof Player player)) return;
        long[] now = Menu.emoteFor(player.getUUID());
        if (now == null) return;
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        int emote = (int) now[0];
        long time = now[1];
        float[] p = Emotes.pose(emote, time);
        // ease in at the start and out at the end
        float w = Math.max(0, Math.min(1, Math.min(time, 10000 - time) / 300f));
        w = w * w * (3 - 2 * w);
        turn(m.rightArm, w, p[0], p[1], p[2]);
        turn(m.leftArm, w, p[3], p[4], p[5]);
        turn(m.rightLeg, w, p[6], 0, p[7]);
        turn(m.leftLeg, w, p[8], 0, p[9]);
        turn(m.head, w, p[10], p[11], p[12]);
        turn(m.body, w, 0, 0, 0);
        for (ModelPart part : new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg}) part.y -= p[13] * w;
        for (ModelPart part : new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm}) part.x += p[14] * w;
    }

    private static void turn(ModelPart part, float w, float x, float y, float z) {
        float rad = (float) (Math.PI / 180);
        part.xRot += (x * rad - part.xRot) * w;
        part.yRot += (y * rad - part.yRot) * w;
        part.zRot += (z * rad - part.zRot) * w;
    }
}
