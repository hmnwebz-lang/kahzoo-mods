package kahzoo.mixin;

import kahzoo.Menu;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The badge is added to the name tag's own text, so it lines up at any distance
@Mixin(EntityRenderer.class)
public abstract class NameTagMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
    private void kahzoo$badge(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
        if (state.nameTag == null || !(entity instanceof Player player) || !Menu.tagBadge(player)) return;
        var icon = Style.EMPTY.withColor(0xFFFFFF)
            .withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("kahzoo", "badge")));
        state.nameTag = Component.empty().append(state.nameTag).append(" ")
            .append(Component.literal("\uE000").withStyle(icon));
    }
}
