package dev.retexture.mixin;

import dev.retexture.Rules;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class ItemStackMixin {
    @Inject(method = "getHoverName", at = @At("RETURN"), cancellable = true)
    private void retexture$color(CallbackInfoReturnable<Component> cir) {
        if (Rules.colors.isEmpty() || !Minecraft.getInstance().isSameThread()) return;
        String id = BuiltInRegistries.ITEM.getKey(((ItemStack) (Object) this).getItem()).toString();
        Integer rgb = Rules.colors.getOrDefault(id, Rules.colors.get("*"));
        if (rgb != null) cir.setReturnValue(cir.getReturnValue().copy().withStyle(s -> s.withColor(rgb.intValue())));
    }
}
