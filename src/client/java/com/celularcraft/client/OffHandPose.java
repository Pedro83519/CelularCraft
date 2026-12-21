package com.celularcraft.client;

/**
 * Onde fica a mao esquerda (off hand) e o celular, em codigo puro (testado). Na terceira pessoa o braco esquerdo e levado
 * a uma pose de uso fixa pelo mixin ({@link #ARM_X}, {@link #ARM_Y}); como a pose e conhecida, a posicao da mao sai de
 * trigonometria simples sobre o modelo humanoide do Minecraft (ombro em (5, 2, 0) px, braco de 12 px, escala 0,9375,
 * y invertido e rotacao do corpo por 180 - guinada), sem precisar ler o modelo.
 */
public final class OffHandPose {
	private OffHandPose() {}

	/** Pose de uso do braco esquerdo (radianos): para frente e levemente para dentro, mao na altura do peito. */
	public static final float ARM_X = -1.15f, ARM_Y = 0.55f, ARM_Z = 0f;
	public static final double SCALE = 0.9375;

	public record Result(double[] hand, double[] center, double[] normal, double[][] basis) {}

	/** Ponto no espaco do modelo (px) -> mundo, relativo ao centro dos pes da entidade. */
	public static double[] modelToWorld(double mx, double my, double mz, double yawDeg) {
		double px = -mx / 16.0, py = 1.501 - my / 16.0, pz = mz / 16.0;
		px *= SCALE;
		py *= SCALE;
		pz *= SCALE;
		double yaw = Math.toRadians(yawDeg), cy = Math.cos(yaw), sy = Math.sin(yaw);
		return new double[]{-px * cy + pz * sy, py, -px * sy - pz * cy};
	}

	/** Frente do corpo no mundo. */
	public static double[] front(double yawDeg) {
		double yaw = Math.toRadians(yawDeg);
		return new double[]{-Math.sin(yaw), 0, Math.cos(yaw)};
	}

	/** Posicao da mao (em px do modelo) com o braco na pose de uso multiplicada por e (0 = pendurado, 1 = pose de uso). */
	public static double[] handModel(float e, boolean crouch, boolean slim) {
		double ax = ARM_X * e, ay = ARM_Y * e;
		double pivotY = (slim ? 2.5 : 2.0) + (crouch ? 3.2 : 0.0);
		double len = 9.0;                      // do ombro ao meio da mao
		double y1 = len * Math.cos(ax), z1 = len * Math.sin(ax);   // Rx
		double x2 = z1 * Math.sin(ay), z2 = z1 * Math.cos(ay);     // Ry
		return new double[]{5.0 + x2, pivotY + y1, z2};
	}

	/**
	 * Terceira pessoa: mao, centro do celular, normal da tela (para os olhos) e base. Posicoes relativas a (ex, ey, ez),
	 * que e a posicao dos pes da entidade no mesmo referencial do chamador (normalmente relativo a camera).
	 */
	public static Result third(double ex, double ey, double ez, double bodyYawDeg, boolean crouch, boolean slim, float e) {
		double[] hm = handModel(e, crouch, slim);
		double[] h = modelToWorld(hm[0], hm[1], hm[2], bodyYawDeg);
		double[] f = front(bodyYawDeg);
		double eyeH = crouch ? 1.27 : 1.62;
		double[] eye = {f[0] * 0.10, eyeH, f[2] * 0.10};
		double[] n = PhoneMesh.norm(eye[0] - h[0], eye[1] - h[1], eye[2] - h[2]);
		double[] hint = {f[0], 0.35, f[2]};          // o topo do aparelho aponta para frente
		double[][] bas = PhoneMesh.basis(n, hint);
		double[] c = {h[0] + n[0] * 0.03 + bas[1][0] * 0.045, h[1] + n[1] * 0.03 + bas[1][1] * 0.045, h[2] + n[2] * 0.03 + bas[1][2] * 0.045};
		return new Result(new double[]{h[0] + ex, h[1] + ey, h[2] + ez}, new double[]{c[0] + ex, c[1] + ey, c[2] + ez}, n, bas);
	}

	/** Primeira pessoa: posicoes relativas a camera. Eixos da camera: f (frente), r (direita), u (cima). */
	public record First(double[] shoulder, double[] hand, double[] center, double[][] basis) {}

	public static First first(double[] f, double[] r, double[] u, float e, double t, boolean slim) {
		double out = 1.0 - e;
		double sway = Math.sin(t * 1.7) * 0.004;
		// mao: embaixo a esquerda da visao; ao guardar, desce para fora da tela
		double hf = 0.40 - 0.05 * out, hr = -0.165 - 0.10 * out, hu = -0.215 - 0.40 * out + sway;
		double sf = 0.16, sr = -0.36 - 0.08 * out, su = -0.62 - 0.35 * out;
		double[] H = comb(f, r, u, hf, hr, hu), S = comb(f, r, u, sf, sr, su);
		// celular: sobre a mao, tela virada para a camera, levemente inclinada
		double[] P0 = comb(f, r, u, hf + 0.01, hr + 0.02, hu + 0.085);
		double[] n = PhoneMesh.norm(-P0[0] + 0.0, -P0[1] + 0.06 * u[1], -P0[2]);
		n = PhoneMesh.norm(n[0] + u[0] * 0.18 + r[0] * 0.10, n[1] + u[1] * 0.18 + r[1] * 0.10, n[2] + u[2] * 0.18 + r[2] * 0.10);
		double[][] bas = PhoneMesh.basis(n, new double[]{u[0] + r[0] * 0.14, u[1] + r[1] * 0.14, u[2] + r[2] * 0.14});
		// a ponta do braco (a "palma") fica ATRAS do celular, nunca dentro dele: a caixa do braco tem meia-largura ARM_HALF e a
		// ponta pode estar inclinada, entao recua ARM_HALF*1.45 + espessura do celular em relacao ao plano de tras.
		double back = PHONE_HALF_THICK + ARM_HALF * 1.45;
		double[] H2 = {P0[0] - bas[2][0] * back - bas[1][0] * 0.05, P0[1] - bas[2][1] * back - bas[1][1] * 0.05, P0[2] - bas[2][2] * back - bas[1][2] * 0.05};
		return new First(S, H2, P0, bas);
	}

	/** Meia-largura da caixa do braco em 1a pessoa (HeldPhoneRenderer usa o mesmo valor) e meia espessura maxima do celular. */
	public static final double ARM_HALF = 0.055, PHONE_HALF_THICK = 0.0225;

	private static double[] comb(double[] f, double[] r, double[] u, double a, double b, double c) {
		return new double[]{f[0] * a + r[0] * b + u[0] * c, f[1] * a + r[1] * b + u[1] * c, f[2] * a + r[2] * b + u[2] * c};
	}
}
