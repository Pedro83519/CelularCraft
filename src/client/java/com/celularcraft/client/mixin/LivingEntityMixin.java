package com.celularcraft.client.mixin;

import com.celularcraft.client.OffhandHide;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Terceira pessoa (e a janela da videochamada): quem monta o desenho do jogador pergunta "que item esta na mao X?"; enquanto o
 * celular esta na mao esquerda a resposta, SO PARA DESENHAR, e "vazio". O item real da off hand nao muda (so cliente; entidades
 * do servidor nao sao afetadas). Se o metodo nao existir nesta versao, o mixin nao e aplicado e o celular volta a evitar a mao ocupada.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "getItemHeldByArm", at = @At("RETURN"), cancellable = true, require = 0)
	private void celularcraft$hideLeftHandItem(HumanoidArm arm, CallbackInfoReturnable<ItemStack> cir) {
		ItemStack now = cir.getReturnValue();
		ItemStack shown = OffhandHide.thirdPerson((LivingEntity) (Object) this, arm, now);
		if (shown != now) cir.setReturnValue(shown);
	}
}
