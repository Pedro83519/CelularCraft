package com.celularcraft.client.mixin;

import com.celularcraft.client.OffhandHide;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Primeira pessoa: troca o item da off hand por "vazio" so na hora de DESENHAR (o item real nao muda) enquanto o celular esta a
 * mostra. O parametro e escolhido pelo tipo (so ha um ItemStack na lista de argumentos), entao nao depende da assinatura
 * completa do metodo. Se nao for aplicado nesta versao do jogo, o celular volta a evitar a mao ocupada (OffhandRule).
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	@ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, require = 0)
	private ItemStack celularcraft$hideOffhandItem(ItemStack stack) {
		return OffhandHide.firstPerson(stack);
	}
}
