package kahzoo.mixin;

import net.minecraft.client.Options;
import net.minecraft.server.level.ClientInformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Skin-layer settings use 7 of 8 bits. The spare one marks "this player has the mod".
@Mixin(Options.class)
public abstract class OptionsMixin {
    @Inject(method = "buildPlayerInformation", at = @At("RETURN"), cancellable = true)
    private void kahzoo$mark(CallbackInfoReturnable<ClientInformation> cir) {
        ClientInformation i = cir.getReturnValue();
        cir.setReturnValue(new ClientInformation(i.language(), i.viewDistance(), i.chatVisibility(), i.chatColors(),
            i.modelCustomisation() | 0x80, i.mainHand(), i.textFilteringEnabled(), i.allowsListing(), i.particleStatus()));
    }
}
