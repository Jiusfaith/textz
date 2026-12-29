package dev.retexture.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.retexture.Rules;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemModelResolver.class)
public class ItemModelResolverMixin {
    @WrapOperation(method = "appendItemLayers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
    private Object retexture$swap(ItemStack stack, DataComponentType<?> type, Operation<Object> original) {
        Object value = original.call(stack, type);
        if (type != DataComponents.ITEM_MODEL || Rules.list.isEmpty()) return value;
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        Component custom = stack.get(DataComponents.CUSTOM_NAME);
        String name = custom == null ? null : custom.getString();
        Rules.Rule best = null;
        for (Rules.Rule r : Rules.list) {
            if (!r.enabled || !r.item.equals(item) || !r.matches(name)) continue;
            if (best == null || (!best.onlyNamed && r.onlyNamed)) best = r; // name rules beat always-on ones
        }
        return best == null ? value : Identifier.fromNamespaceAndPath("retexture", best.id);
    }
}
