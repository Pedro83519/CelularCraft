package com.celularcraft.client;

import com.celularcraft.looks.PhoneLooks.Model;

import java.util.ArrayList;
import java.util.List;

/**
 * Modelo 3D do celular v2 (codigo puro, testado): corpo com laterais, aro, vidro da tela (quadro separado com a textura
 * dinamica), modulo de cameras traseiras, botoes laterais, alto-falante e porta USB na base. Os quatro formatos
 * (padrao, fino, robusto, lamina) mudam as medidas, o chanfro dos cantos e os protetores.
 *
 * Eixos locais: +X = direita de quem olha a tela, +Y = topo, +Z = para fora da tela (para os olhos). Cada vertice e
 * {x, y, z, u, v, sombra}; u/v em pixels do atlas 256x256 (ou 0..1 no quadro da tela). Medidas em blocos.
 */
public final class PhoneMesh {
	private PhoneMesh() {}

	public static final int ATLAS = 256;
	// regioes do atlas: {u0, v0, u1, v1}
	static final int[] FRONT = {0, 0, 104, 186}, BACK = {104, 0, 208, 186}, SIDE = {208, 0, 232, 24}, TOP = {232, 0, 256, 24},
		BOTTOM = {208, 24, 256, 48}, LENS = {208, 48, 232, 72}, PLATE = {232, 48, 256, 72}, BUTTON = {208, 72, 232, 96}, FLASH = {232, 72, 256, 96};

	/** plate = meia-largura do modulo de cameras; antenna = antena curta no topo (modelo retro); lenses = numero de lentes (2 ou 3). */
	public record Dim(double hx, double hy, double hz, double chamfer, boolean bumpers, double plate, boolean antenna, int lenses) {
		public Dim(double hx, double hy, double hz, double chamfer, boolean bumpers) {
			this(hx, hy, hz, chamfer, bumpers, 0.024, false, 2);
		}
	}

	public record Built(List<double[][]> body, double[][] screen) {}

	public static Dim dim(Model m) {
		return switch (m) {
			case SLIM -> new Dim(0.077, 0.140, 0.0062, 0, false);
			case RUGGED -> new Dim(0.088, 0.153, 0.0125, 0, true);
			case BLADE -> new Dim(0.080, 0.143, 0.0085, 0.020, false);
			case MINI -> new Dim(0.064, 0.1145, 0.0075, 0.012, false, 0.019, false, 2);         // compacto, cantos suaves
			case MAXI -> new Dim(0.090, 0.161, 0.0085, 0, false, 0.027, false, 2);              // tela grande
			case RETRO -> new Dim(0.082, 0.150, 0.0180, 0, true, 0.020, true, 2);               // "tijolao" grosso com antena
			case PRO -> new Dim(0.080, 0.143, 0.0095, 0.015, false, 0.034, false, 3);           // modulo grande com 3 lentes
			default -> new Dim(0.080, 0.143, 0.0085, 0, false);
		};
	}

	private static double[] v(double x, double y, double z, double u, double vv, double shade) {
		return new double[]{x, y, z, u, vv, shade};
	}

	private static double mapU(int[] r, double t) {
		return r[0] + (r[2] - r[0]) * t;
	}

	private static double mapV(int[] r, double t) {
		return r[1] + (r[3] - r[1]) * t;
	}

	/** Quadrilatero plano em z constante com mapeamento planar da regiao (back = espelhado, visto por tras). */
	private static double[][] planar(double z, double[] xs, double[] ys, Dim d, int[] region, boolean back, double shade) {
		double[][] q = new double[4][];
		for (int i = 0; i < 4; i++) {
			double tu = (xs[i] + d.hx) / (2 * d.hx), tv = (d.hy - ys[i]) / (2 * d.hy);
			if (back) tu = 1 - tu;
			q[i] = v(xs[i], ys[i], z, mapU(region, tu), mapV(region, tv), shade);
		}
		return q;
	}

	/** Face frontal/traseira inteira (3 quadrilateros se houver chanfro). */
	private static void plane(List<double[][]> out, double z, Dim d, int[] region, boolean back, double shade) {
		double c = d.chamfer, hx = d.hx, hy = d.hy;
		if (c <= 0) {
			out.add(planar(z, new double[]{-hx, hx, hx, -hx}, new double[]{hy, hy, -hy, -hy}, d, region, back, shade));
			return;
		}
		out.add(planar(z, new double[]{-hx, hx, hx, -hx}, new double[]{hy - c, hy - c, -hy + c, -hy + c}, d, region, back, shade));
		out.add(planar(z, new double[]{-hx + c, hx - c, hx, -hx}, new double[]{hy, hy, hy - c, hy - c}, d, region, back, shade));
		out.add(planar(z, new double[]{-hx, hx, hx - c, -hx + c}, new double[]{-hy + c, -hy + c, -hy, -hy}, d, region, back, shade));
	}

	/** Parede entre dois pontos (x0,y0) e (x1,y1) do contorno, de z=-hz a z=+hz, com a regiao inteira esticada. */
	private static void wall(List<double[][]> out, double x0, double y0, double x1, double y1, double hz, int[] r, double shade) {
		out.add(new double[][]{v(x0, y0, hz, r[0], r[1], shade), v(x1, y1, hz, r[2], r[1], shade), v(x1, y1, -hz, r[2], r[3], shade), v(x0, y0, -hz, r[0], r[3], shade)});
	}

	/** Caixa alinhada aos eixos; a regiao e esticada em cada face. */
	private static void aabb(List<double[][]> out, double x0, double x1, double y0, double y1, double z0, double z1, int[] r, double shade) {
		double[][][] f = {
			{{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}},   // +z
			{{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}},   // -z
			{{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}},   // +x
			{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}},   // -x
			{{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}},   // +y
			{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}    // -y
		};
		double[] sh = {1.0, 0.9, 0.86, 0.78, 1.0, 0.66};
		int[][] uv = {{r[0], r[1]}, {r[2], r[1]}, {r[2], r[3]}, {r[0], r[3]}};
		for (int i = 0; i < 6; i++) {
			double[][] q = new double[4][];
			for (int k = 0; k < 4; k++) q[k] = v(f[i][k][0], f[i][k][1], f[i][k][2], uv[k][0], uv[k][1], shade * sh[i]);
			out.add(q);
		}
	}

	/** Monta o aparelho (em coordenadas locais, centro na origem). */
	public static Built build(Model model) {
		Dim d = dim(model);
		double hx = d.hx, hy = d.hy, hz = d.hz, c = d.chamfer;
		List<double[][]> b = new ArrayList<>();
		plane(b, hz, d, FRONT, false, 1.0);
		plane(b, -hz, d, BACK, true, 0.94);
		// laterais (com cantos chanfrados quando houver)
		wall(b, hx, hy - c, hx, -hy + c, hz, SIDE, 0.86);          // direita
		wall(b, -hx, -hy + c, -hx, hy - c, hz, SIDE, 0.78);        // esquerda
		wall(b, -hx + c, hy, hx - c, hy, hz, TOP, 1.0);            // topo
		wall(b, hx - c, -hy, -hx + c, -hy, hz, BOTTOM, 0.66);      // base: porta USB + alto-falantes
		if (c > 0) {
			wall(b, hx, hy - c, hx - c, hy, hz, SIDE, 0.95);
			wall(b, -hx + c, hy, -hx, hy - c, hz, SIDE, 0.9);
			wall(b, hx - c, -hy, hx, -hy + c, hz, SIDE, 0.75);
			wall(b, -hx, -hy + c, -hx + c, -hy, hz, SIDE, 0.7);
		}
		// modulo de cameras traseiras (canto superior esquerdo visto por tras = +X)
		double plateH = model == Model.RUGGED || model == Model.RETRO ? 0.0065 : model == Model.PRO ? 0.0060 : 0.0045;
		double ph = d.plate, pcx = hx - ph - 0.016, pcy = hy - ph - 0.016;
		aabb(b, pcx - ph, pcx + ph, pcy - ph, pcy + ph, -hz - plateH, -hz, PLATE, 1.0);
		double lens = ph * 0.355, off = ph * 0.46, lz = -hz - plateH - 0.0025;
		aabb(b, pcx - off - lens, pcx - off + lens, pcy + off - lens, pcy + off + lens, lz, -hz - plateH, LENS, 1.0);
		aabb(b, pcx + off - lens, pcx + off + lens, pcy - off - lens, pcy - off + lens, lz, -hz - plateH, LENS, 1.0);
		if (d.lenses >= 3) aabb(b, pcx - off - lens, pcx - off + lens, pcy - off - lens, pcy - off + lens, lz, -hz - plateH, LENS, 1.0);
		double fl = ph * 0.15;
		aabb(b, pcx + off - fl, pcx + off + fl, pcy + off - fl, pcy + off + fl, -hz - plateH - 0.001, -hz - plateH, FLASH, 1.0);
		if (d.antenna) {   // antena curta no canto superior (lado oposto aos botoes)
			aabb(b, -hx + 0.012, -hx + 0.026, hy, hy + 0.032, -0.006, 0.006, SIDE, 0.85);
			aabb(b, -hx + 0.010, -hx + 0.028, hy + 0.032, hy + 0.040, -0.0075, 0.0075, BUTTON, 0.95);
		}
		// botoes laterais (direita): liga/desliga e volume
		double bz = Math.min(0.0035, hz * 0.8);
		aabb(b, hx, hx + 0.003, 0.020, 0.062, -bz, bz, BUTTON, 1.0);
		aabb(b, hx, hx + 0.003, 0.070, 0.098, -bz, bz, BUTTON, 1.0);
		aabb(b, hx, hx + 0.003, 0.102, 0.130, -bz, bz, BUTTON, 1.0);
		if (d.bumpers) {   // protetores dos cantos da capa robusta
			double pz = hz + 0.004, w = 0.026;
			for (int sx = -1; sx <= 1; sx += 2) {
				for (int sy = -1; sy <= 1; sy += 2) {
					double x0 = sx > 0 ? hx - w : -hx - 0.004, x1 = sx > 0 ? hx + 0.004 : -hx + w;
					double y0 = sy > 0 ? hy - w : -hy - 0.004, y1 = sy > 0 ? hy + 0.004 : -hy + w;
					aabb(b, x0, x1, y0, y1, -pz, pz, SIDE, 0.8);
				}
			}
		}
		// vidro da tela: moldura 4/104 nas laterais, 9/186 em cima e 6/186 embaixo (igual ao atlas)
		double mx = 4.0 / 104 * 2 * hx, top = 9.0 / 186 * 2 * hy, bot = 6.0 / 186 * 2 * hy;
		double zs = hz + (d.bumpers ? 0.0004 : 0.0006);
		double[][] screen = {
			v(-hx + mx, hy - top, zs, 0, 0, 1), v(hx - mx, hy - top, zs, 1, 0, 1), v(hx - mx, -hy + bot, zs, 1, 1, 1), v(-hx + mx, -hy + bot, zs, 0, 1, 1)
		};
		return new Built(b, screen);
	}

	// ------------------------------------------------------------------ base e colocacao no mundo
	public static double[] norm(double x, double y, double z) {
		double l = Math.sqrt(x * x + y * y + z * z);
		return l < 1e-9 ? new double[]{0, 0, 1} : new double[]{x / l, y / l, z / l};
	}

	public static double[] cross(double[] a, double[] b) {
		return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	public static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	/** Base {X, Y, N}: N = normal da tela (para os olhos), Y = "cima" do aparelho mais proximo de upHint, X = Y x N. */
	public static double[][] basis(double[] n, double[] upHint) {
		double[] N = norm(n[0], n[1], n[2]);
		double[] X = cross(upHint, N);
		if (dot(X, X) < 1e-8) X = cross(new double[]{0, 0, 1}, N);
		if (dot(X, X) < 1e-8) X = new double[]{1, 0, 0};
		X = norm(X[0], X[1], X[2]);
		double[] Y = cross(N, X);
		return new double[][]{X, Y, N};
	}

	/** Leva um vertice local ao mundo: centro + X*x + Y*y + N*z. */
	public static double[] toWorld(double[] c, double[][] bas, double x, double y, double z) {
		return new double[]{
			c[0] + bas[0][0] * x + bas[1][0] * y + bas[2][0] * z,
			c[1] + bas[0][1] * x + bas[1][1] * y + bas[2][1] * z,
			c[2] + bas[0][2] * x + bas[1][2] * y + bas[2][2] * z};
	}

	public static List<double[][]> place(List<double[][]> local, double[] c, double[][] bas, double scale) {
		List<double[][]> out = new ArrayList<>(local.size());
		for (double[][] q : local) out.add(placeQuad(q, c, bas, scale));
		return out;
	}

	public static double[][] placeQuad(double[][] q, double[] c, double[][] bas, double scale) {
		double[][] r = new double[4][];
		for (int i = 0; i < 4; i++) {
			double[] w = toWorld(c, bas, q[i][0] * scale, q[i][1] * scale, q[i][2] * scale);
			r[i] = new double[]{w[0], w[1], w[2], q[i][3], q[i][4], q[i][5]};
		}
		return r;
	}

	// ------------------------------------------------------------------ braco (primeira pessoa)
	/**
	 * Braco esquerdo como caixa de B (ombro, fora da tela) ate H (mao), com a textura de pele 64x64 do jogador.
	 * Regioes do braco esquerdo: origem (32,48), tamanho 4 (3 no modelo fino) x 12 x 4.
	 */
	public static List<double[][]> arm(double[] B, double[] H, double half, boolean slim, double[] upHint) {
		double[] dir = norm(H[0] - B[0], H[1] - B[1], H[2] - B[2]);       // do ombro para a mao
		double[] X = cross(upHint, dir);
		if (dot(X, X) < 1e-8) X = cross(new double[]{0, 0, 1}, dir);
		X = norm(X[0], X[1], X[2]);
		double[] Z = cross(X, dir);
		double wpx = slim ? 3 : 4, hpx = 12, dpx = 4;
		int u0 = 32, v0 = 48;
		double hw = slim ? half * 0.75 : half;
		double[] mid = {(B[0] + H[0]) / 2, (B[1] + H[1]) / 2, (B[2] + H[2]) / 2};
		double hl = Math.sqrt((H[0] - B[0]) * (H[0] - B[0]) + (H[1] - B[1]) * (H[1] - B[1]) + (H[2] - B[2]) * (H[2] - B[2])) / 2;
		double[][] bas = {X, dir, Z};   // x local = X, y local = ao longo do braco (ombro -> mao), z local = Z
		// faces: cada uma com sua regiao de pele {u0,v0,u1,v1}
		double[][] rect = {
			{u0 + dpx, v0, u0 + dpx + wpx, v0 + dpx},                        // topo (ombro)
			{u0 + dpx + wpx, v0, u0 + dpx + 2 * wpx, v0 + dpx},              // base (mao)
			{u0, v0 + dpx, u0 + dpx, v0 + dpx + hpx},                        // lado -x
			{u0 + dpx, v0 + dpx, u0 + dpx + wpx, v0 + dpx + hpx},            // frente (+z)
			{u0 + dpx + wpx, v0 + dpx, u0 + 2 * dpx + wpx, v0 + dpx + hpx},  // lado +x
			{u0 + 2 * dpx + wpx, v0 + dpx, u0 + 2 * dpx + 2 * wpx, v0 + dpx + hpx} // costas (-z)
		};
		double[] sh = {0.9, 0.7, 0.8, 1.0, 0.85, 0.9};
		double[][][] f = new double[6][4][];
		// corners em (x,yAlongArm,z) locais: y=-hl ombro, +hl mao
		double hd = half;
		double[][][] loc = {
			{{-hw, -hl, hd}, {hw, -hl, hd}, {hw, -hl, -hd}, {-hw, -hl, -hd}},   // topo
			{{-hw, hl, -hd}, {hw, hl, -hd}, {hw, hl, hd}, {-hw, hl, hd}},       // base
			{{-hw, -hl, -hd}, {-hw, -hl, hd}, {-hw, hl, hd}, {-hw, hl, -hd}},   // -x
			{{-hw, -hl, hd}, {hw, -hl, hd}, {hw, hl, hd}, {-hw, hl, hd}},       // +z
			{{hw, -hl, hd}, {hw, -hl, -hd}, {hw, hl, -hd}, {hw, hl, hd}},       // +x
			{{hw, -hl, -hd}, {-hw, -hl, -hd}, {-hw, hl, -hd}, {hw, hl, -hd}}    // -z
		};
		List<double[][]> out = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			double[] r = rect[i];
			double[][] uv = {{r[0], r[1]}, {r[2], r[1]}, {r[2], r[3]}, {r[0], r[3]}};
			double[][] q = new double[4][];
			for (int k = 0; k < 4; k++) {
				double[] w = toWorld(mid, bas, loc[i][k][0], loc[i][k][1], loc[i][k][2]);
				q[k] = new double[]{w[0], w[1], w[2], uv[k][0], uv[k][1], sh[i]};
			}
			out.add(q);
		}
		return out;
	}
}
