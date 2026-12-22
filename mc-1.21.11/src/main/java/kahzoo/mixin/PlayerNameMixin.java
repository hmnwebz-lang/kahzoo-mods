package kahzoo.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerNameMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void kahzoo$badge(CallbackInfoReturnable<Component> cir) {
        Player player = (Player) (Object) this;
        if (!player.level().isClientSide()) return;
        var me = Minecraft.getInstance().player;
        boolean hasMod = (player.getEntityData().get(AvatarAccessor.kahzoo$skinParts()) & 0x80) != 0;
        if (!hasMod && (me == null || !me.getUUID().equals(player.getUUID()))) return;
        var style = Style.EMPTY.withColor(0xFFFFFF)
            .withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("kahzoo", "badge")));
        // the badge is part of the text, so it scales with the name and cannot overlap it
        cir.setReturnValue(Component.empty()
            .append(Component.literal("\uE000").withStyle(style))
            .append(" ")
            .append(cir.getReturnValue()));
    }
}
