import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Turns art/frost_disc_source.jpeg into the flat textures; weapon_models.py then builds the 3D models. Run: java tools/DiscTextures.java */
public class DiscTextures {
	static final int GRID = 50, ICON = 64;
	static final String OUT = "src/main/resources/assets/realsurvival/textures/";
	static final int[][] disc = new int[GRID][GRID];

	public static void main(String[] args) throws Exception {
		BufferedImage source = ImageIO.read(new File("art/frost_disc_source.jpeg"));
		double cell = source.getWidth() / (double) GRID;
		BufferedImage entity = image(GRID, GRID);
		for (int y = 0; y < GRID; y++) for (int x = 0; x < GRID; x++) {
			int rgb = source.getRGB((int) ((x + 0.5) * cell), (int) ((y + 0.5) * cell));
			int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
			if (r > 180 && g < 90 && b > 180) continue;
			double radius = Math.hypot(x + 0.5 - GRID / 2.0, y + 0.5 - GRID / 2.0);
			int alpha = radius > 13.5 ? 225 : 255; // slightly see-through ice blades
			disc[y][x] = alpha << 24 | rgb & 0xFFFFFF;
			entity.setRGB(x, y, disc[y][x]);
		}
		save(entity, "entity/frost_disc.png");

		BufferedImage right = image(ICON, ICON), ghost = image(ICON, ICON);
		stamp(right, 0, 0);
		for (int y = 0; y < ICON; y++) for (int x = 0; x < ICON; x++) if (right.getRGB(x, y) >>> 24 != 0) ghost.setRGB(x, y, 0x40A0E0FF);
		save(ghost, "item/frost_disc_away.png");

		String[][] flakes = {
			{"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."},
			{"..#.#..", "...#...", "#..#..#", ".#####.", "#..#..#", "...#...", "..#.#.."},
			{".......", "...#...", "..#.#..", ".#.#.#.", "..#.#..", "...#...", "......."}};
		for (int i = 0; i < flakes.length; i++) {
			BufferedImage flake = image(8, 8);
			for (int y = 0; y < 7; y++) for (int x = 0; x < 7; x++) if (flakes[i][y].charAt(x) == '#') flake.setRGB(x, y, x == 3 && y == 3 ? 0xFFFFFFFF : 0xFFD8F4FF);
			save(flake, "particle/drifting_snow_" + i + ".png");
		}
	}

	/** Draws the turned disc, fully opaque: see-through blades look patchy on a held item. */
	static void stamp(BufferedImage to, int top, double angle) {
		double cos = Math.cos(angle), sin = Math.sin(angle), scale = 1.24;
		for (int y = 0; y < ICON; y++) for (int x = 0; x < ICON; x++) {
			double dx = (x + 0.5 - ICON / 2.0) / scale, dy = (y + 0.5 - ICON / 2.0) / scale;
			int u = (int) Math.floor(dx * cos + dy * sin + GRID / 2.0), v = (int) Math.floor(-dx * sin + dy * cos + GRID / 2.0);
			if (u >= 0 && v >= 0 && u < GRID && v < GRID && disc[v][u] != 0) to.setRGB(x, top + y, disc[v][u] | 0xFF000000);
		}
	}

	static BufferedImage image(int w, int h) { return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); }
	static void save(BufferedImage image, String name) throws Exception { ImageIO.write(image, "png", new File(OUT + name)); }
}
