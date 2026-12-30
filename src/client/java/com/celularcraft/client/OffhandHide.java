package com.celularcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Esconde o item da off hand enquanto o celular esta a mostra, SEM mexer no item real (continua no slot, so nao e desenhado).
 * Chamado pelos mixins {@code ItemInHandRendererMixin} (primeira pessoa) e {@code LivingEntityMixin} (terceira pessoa,
 * entidades do cliente). Registra que cada gancho rodou, para {@link OffhandRule} saber se pode confiar nele.
 */
public final class OffhandHide {
	private OffhandHide() {}

	private static volatile boolean firstHooked, thirdHooked;

	public static boolean firstHooked() {
		return firstHooked;
	}

	public static boolean thirdHooked() {
		return thirdHooked;
	}

	public static void reset() {
		// os ganchos continuam valendo na proxima conexao: nao zera firstHooked/thirdHooked
	}

	/** Primeira pessoa: devolve o item a desenhar na mao (o da off hand vira "vazio" enquanto o celular esta a mostra). */
	public static ItemStack firstPerson(ItemStack stack) {
		firstHooked = true;
		try {
			Minecraft mc = Minecraft.getInstance();
			LocalPlayer p = mc.player;
			if (p == null || stack == null || stack.isEmpty() || stack != p.getOffhandItem()) return stack;
			boolean usingOff = p.isUsingItem() && p.getUsedItemHand() == InteractionHand.OFF_HAND;
			return OffhandRule.hideFirstPerson(PhoneHud.hand3dActive(), HeldPhones.selfProgress(), usingOff) ? ItemStack.EMPTY : stack;
		} catch (Throwable t) {
			return stack;   // nunca derruba a renderizacao da mao
		}
	}

	/** Terceira pessoa: item na mao `arm` de `entity` (so esconde quando e a mao esquerda de um jogador com o celular). */
	public static ItemStack thirdPerson(LivingEntity entity, HumanoidArm arm, ItemStack current) {
		thirdHooked = true;
		try {
			if (current == null || current.isEmpty() || !(entity instanceof AbstractClientPlayer p) || !entity.level().isClientSide()) return current;
			return OffhandRule.hideThirdPerson(arm == HumanoidArm.LEFT, HeldPhones.armBlend(p), ArmPoseHook.isForced(p.getId())) ? ItemStack.EMPTY : current;
		} catch (Throwable t) {
			return current;
		}
	}
}
