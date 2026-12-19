package com.celularcraft.client.mixin;

import com.celularcraft.client.ArmPoseHook;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Unico mixin do CelularCraft (so no cliente, tolerante a falhas: "require": 0 e configuracao nao obrigatoria). Depois que o
 * jogo posiciona o modelo humanoide, {@link ArmPoseHook} leva o braco esquerdo de quem esta com o celular a pose de uso.
 * Se o alvo nao existir nesta versao, o mixin simplesmente nao e aplicado e o celular aparece flutuando a frente do corpo.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"), require = 0)
	private void celularcraft$offHandPose(HumanoidRenderState state, CallbackInfo ci) {
		HumanoidModel<?> self = (HumanoidModel<?>) (Object) this;
		ArmPoseHook.apply(self, state, self.leftArm);
	}
}
