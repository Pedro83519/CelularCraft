package com.celularcraft.client;

/**
 * Geometria do celular 3D (codigo puro, sem classes do Minecraft, para ser testado): dado o centro e a direcao do rosto
 * de quem segura, devolve as 6 faces (cada uma com 4 vertices: x, y, z, u, v em pixels do atlas 256x256).
 * Atlas: frente (0,0)-(104,186); costas (104,0)-(208,186); amostra da borda (208,0)-(256,48).
 */
public final class PhoneGeometry {
	private PhoneGeometry() {}

	public static final int ATLAS = 256;
	/** Meio-tamanhos do aparelho em metros (largura 0,19, altura 0,34, espessura 0,02 = proporcao 104:186 da tela). */
	public static final double HX = 0.095, HY = 0.17, HZ = 0.010;
	public static final int FRONT_W = 104, FRONT_H = 186, EDGE_U = 232, EDGE_V = 24;

	/**
	 * @return 6 faces [face][vertice][x,y,z,u,v] (frente, costas, 4 bordas), ou null se a direcao for invalida.
	 *         A frente fica do lado de (tx,ty,tz); +X = (0,1,0) x n e a direita de quem olha a tela.
	 */
	public static double[][][] faces(double cx, double cy, double cz, double tx, double ty, double tz) {
		double nl = Math.sqrt(tx * tx + ty * ty + tz * tz);
		if (nl < 1e-6 || Double.isNaN(nl)) return null;
		double nx = tx / nl, ny = ty / nl, nz = tz / nl;
		double xx = nz, xy = 0.0, xz = -nx;   // (0,1,0) x n
		double xl = Math.sqrt(xx * xx + xy * xy + xz * xz);
		if (xl < 1e-6) {   // olhando reto para cima/baixo
			xx = 1;
			xy = 0;
			xz = 0;
			xl = 1;
		}
		xx /= xl;
		xy /= xl;
		xz /= xl;
		double yx = ny * xz - nz * xy, yy = nz * xx - nx * xz, yz = nx * xy - ny * xx;   // n x X

		// cantos: indice 0 (-X,+Y), 1 (+X,+Y), 2 (+X,-Y), 3 (-X,-Y); frente em +n, costas em -n
		double[][] f = new double[4][], b = new double[4][];
		double[] sx = {-HX, +HX, +HX, -HX}, sy = {+HY, +HY, -HY, -HY};
		for (int i = 0; i < 4; i++) {
			f[i] = new double[]{cx + nx * HZ + xx * sx[i] + yx * sy[i], cy + ny * HZ + xy * sx[i] + yy * sy[i], cz + nz * HZ + xz * sx[i] + yz * sy[i]};
			b[i] = new double[]{cx - nx * HZ + xx * sx[i] + yx * sy[i], cy - ny * HZ + xy * sx[i] + yy * sy[i], cz - nz * HZ + xz * sx[i] + yz * sy[i]};
		}
		double[][][] out = new double[6][][];
		// frente: a esquerda de quem olha e -X => u cresce com +X
		out[0] = new double[][]{v(f[0], 0, 0), v(f[3], 0, FRONT_H), v(f[2], FRONT_W, FRONT_H), v(f[1], FRONT_W, 0)};
		// costas: vistas por tras, a esquerda de quem olha e +X => u cresce com -X
		out[1] = new double[][]{v(b[1], FRONT_W, 0), v(b[2], FRONT_W, FRONT_H), v(b[3], 2 * FRONT_W, FRONT_H), v(b[0], 2 * FRONT_W, 0)};
		for (int e = 0; e < 4; e++) {
			int a = e, c = (e + 1) % 4;
			out[2 + e] = new double[][]{v(f[a], EDGE_U, EDGE_V), v(f[c], EDGE_U, EDGE_V), v(b[c], EDGE_U, EDGE_V), v(b[a], EDGE_U, EDGE_V)};
		}
		return out;
	}

	private static double[] v(double[] p, double u, double v) {
		return new double[]{p[0], p[1], p[2], u, v};
	}
}
