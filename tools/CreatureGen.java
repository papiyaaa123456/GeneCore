import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Generates 6 genetically modified creature texture maps (vanilla 64x32 UV layout) plus one
 * reference sheet per creature (front / side / rear views + the UV texture map).
 * Usage: java CreatureGen.java <minecraft-client-extra.jar> <resourcesDir> <previewDir>
 */
public class CreatureGen {
    static int rgb(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ texture modifications
    static BufferedImage copy(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                out.setRGB(x, y, src.getRGB(x, y));
            }
        }
        return out;
    }

    static boolean isOrangeYellow(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        return r > 150 && g > 90 && b < 110 && r > b + 60;
    }

    static BufferedImage featherSkin(BufferedImage base, int light, int mid, int dark, boolean preserveWarm) {
        BufferedImage out = copy(base);
        Random rnd = new Random(77);
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int c = base.getRGB(x, y);
                if (((c >>> 24) & 255) < 16) {
                    continue;
                }
                if (preserveWarm && isOrangeYellow(c)) {
                    continue;
                }
                int pick = rnd.nextInt(100);
                int col;
                if ((x + y) % 4 == 0 && pick < 70) {
                    col = light;
                } else if (pick < 30) {
                    col = dark;
                } else {
                    col = mid;
                }
                out.setRGB(x, y, col);
            }
        }
        return out;
    }

    static BufferedImage maneSkin(BufferedImage base) {
        BufferedImage out = copy(base);
        Random rnd = new Random(31);
        int body = rgb(176, 122, 69), bodyD = rgb(122, 78, 40), leg = rgb(110, 70, 36), mane = rgb(74, 46, 22), maneHi = rgb(150, 95, 48);
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int c = base.getRGB(x, y);
                if (((c >>> 24) & 255) < 16) {
                    continue;
                }
                int pick = rnd.nextInt(100);
                int col = pick < 25 ? bodyD : body;
                // mane stripes on the upper half of the texture (head/back region)
                if (y < 16 && ((x + y * 2) % 7 < 3)) {
                    col = (pick < 50) ? mane : maneHi;
                }
                if (y >= 24) {
                    col = leg;
                }
                out.setRGB(x, y, col);
            }
        }
        return out;
    }

    static BufferedImage spottedChicken(BufferedImage base, boolean rainbow) {
        BufferedImage out = copy(base);
        int[] rainbowPalette = {rgb(53, 198, 214), rgb(140, 92, 240), rgb(224, 82, 62), rgb(255, 182, 72), rgb(127, 233, 242), rgb(125, 240, 190)};
        int cowBrown = rgb(107, 74, 50), white = rgb(244, 244, 244), cream = rgb(228, 220, 205);
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int c = base.getRGB(x, y);
                if (((c >>> 24) & 255) < 16 || isOrangeYellow(c)) {
                    continue;
                }
                // keep dark eye pixels
                int lum = ((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255);
                if (lum < 90) {
                    continue;
                }
                if (rainbow) {
                    int band = (x / 3 + y / 2) % rainbowPalette.length;
                    int col = rainbowPalette[Math.floorMod(band + (x * y) % 2, rainbowPalette.length)];
                    out.setRGB(x, y, col);
                } else {
                    double blob = Math.sin(x * 0.7) * Math.cos(y * 0.9) + Math.sin((x + y) * 0.35);
                    out.setRGB(x, y, blob > 0.35 ? cowBrown : (blob < -0.5 ? cream : white));
                }
            }
        }
        return out;
    }

    static BufferedImage mutantSheepSkin(BufferedImage base) {
        BufferedImage out = copy(base);
        Random rnd = new Random(99);
        int[] glow = {rgb(79, 227, 193), rgb(125, 240, 190), rgb(127, 233, 242)};
        int[] body = {rgb(61, 43, 82), rgb(42, 30, 60), rgb(86, 64, 106)};
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int c = base.getRGB(x, y);
                if (((c >>> 24) & 255) < 16) {
                    continue;
                }
                // lighter regions of the vanilla texture (wool) become purple body; darker (face/legs) stay dark
                int lum = ((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255);
                int col = lum > 420 ? body[rnd.nextInt(body.length)] : rgb(36, 26, 52);
                if (rnd.nextInt(100) < 7 && lum > 300) {
                    col = glow[rnd.nextInt(glow.length)];
                }
                out.setRGB(x, y, col);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ reference art
    static final class Canvas {
        final int w, h;
        final int[] p;

        Canvas(int w, int h) {
            this.w = w;
            this.h = h;
            this.p = new int[w * h];
        }

        void rect(int x, int y, int ww, int hh, int c) {
            for (int yy = y; yy < y + hh; yy++) {
                for (int xx = x; xx < x + ww; xx++) {
                    if (xx >= 0 && yy >= 0 && xx < this.w && yy < this.h) {
                        this.p[yy * this.w + xx] = c;
                    }
                }
            }
        }

        void px(int x, int y, int c) {
            if (x >= 0 && y >= 0 && x < this.w && y < this.h) {
                this.p[y * this.w + x] = c;
            }
        }

        BufferedImage image(int scale) {
            BufferedImage img = new BufferedImage(this.w * scale, this.h * scale, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < this.h; y++) {
                for (int x = 0; x < this.w; x++) {
                    for (int dy = 0; dy < scale; dy++) {
                        for (int dx = 0; dx < scale; dx++) {
                            img.setRGB(x * scale + dx, y * scale + dy, this.p[y * this.w + x]);
                        }
                    }
                }
            }
            return img;
        }
    }

    static final class Palette {
        int body, bodyDark, face, leg, accent, pattern; // pattern: 0 feather, 1 mane, 2 spots, 3 rainbow, 4 glow
        int eye = rgb(24, 24, 30);
    }

    static void decorate(Canvas c, int x0, int y0, int w, int h, Palette pal, int seed) {
        Random rnd = new Random(seed);
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                int pick = rnd.nextInt(100);
                if (pal.pattern == 0 && (x + y) % 3 == 0 && pick < 60) {
                    c.px(x, y, rgb(255, 252, 240));
                } else if (pal.pattern == 1 && (x + y * 2) % 6 < 2) {
                    c.px(x, y, pal.accent);
                } else if (pal.pattern == 2 && pick < 18) {
                    c.px(x, y, pal.bodyDark);
                } else if (pal.pattern == 3 && pick < 45) {
                    int[] cols = {rgb(53, 198, 214), rgb(140, 92, 240), rgb(224, 82, 62), rgb(255, 182, 72)};
                    c.px(x, y, cols[rnd.nextInt(cols.length)]);
                } else if (pal.pattern == 4 && pick < 9) {
                    c.px(x, y, pal.accent);
                }
            }
        }
    }

    static Canvas quadrupedView(String view, Palette pal) {
        Canvas c = new Canvas(48, 44);
        if (view.equals("front")) {
            c.rect(8, 10, 32, 18, pal.body);
            decorate(c, 8, 10, 32, 18, pal, 11);
            c.rect(10, 28, 5, 12, pal.leg);
            c.rect(17, 30, 5, 10, pal.bodyDark);
            c.rect(26, 30, 5, 10, pal.bodyDark);
            c.rect(33, 28, 5, 12, pal.leg);
            c.rect(18, 4, 12, 12, pal.face);
            c.rect(15, 5, 3, 3, pal.face);
            c.rect(30, 5, 3, 3, pal.face);
            c.rect(21, 9, 2, 2, pal.eye);
            c.rect(26, 9, 2, 2, pal.eye);
            c.rect(22, 13, 4, 2, pal.bodyDark);
            if (pal.pattern == 1) {
                c.rect(19, 2, 10, 3, pal.accent);
            }
        } else if (view.equals("side")) {
            c.rect(14, 12, 28, 16, pal.body);
            decorate(c, 14, 12, 28, 16, pal, 22);
            c.rect(16, 28, 5, 12, pal.leg);
            c.rect(22, 28, 5, 12, pal.bodyDark);
            c.rect(32, 28, 5, 12, pal.bodyDark);
            c.rect(38, 28, 5, 12, pal.leg);
            c.rect(4, 6, 12, 12, pal.face);
            c.rect(6, 4, 3, 3, pal.face);
            c.rect(8, 10, 2, 2, pal.eye);
            c.rect(4, 14, 3, 3, pal.bodyDark);
            c.rect(42, 12, 3, 5, pal.accent);
            if (pal.pattern == 1) {
                c.rect(5, 3, 12, 3, pal.accent);
                c.rect(14, 10, 6, 3, pal.accent);
            }
        } else {
            c.rect(8, 10, 32, 18, pal.body);
            decorate(c, 8, 10, 32, 18, pal, 33);
            c.rect(11, 28, 6, 12, pal.bodyDark);
            c.rect(31, 28, 6, 12, pal.bodyDark);
            c.rect(14, 5, 3, 3, pal.face);
            c.rect(31, 5, 3, 3, pal.face);
            c.rect(20, 6, 8, 4, pal.face);
            c.rect(22, 14, 4, 6, pal.accent);
            if (pal.pattern == 1) {
                c.rect(21, 4, 6, 3, pal.accent);
            }
        }
        return c;
    }

    static Canvas chickenView(String view, Palette pal) {
        Canvas c = new Canvas(48, 44);
        int comb = rgb(224, 82, 62), beak = rgb(224, 160, 60), leg = rgb(230, 170, 60);
        if (view.equals("front")) {
            c.rect(16, 16, 16, 14, pal.body);
            decorate(c, 16, 16, 16, 14, pal, 41);
            c.rect(12, 18, 4, 8, pal.bodyDark);
            c.rect(32, 18, 4, 8, pal.bodyDark);
            c.rect(19, 6, 10, 10, pal.face);
            c.rect(21, 3, 2, 3, comb);
            c.rect(24, 2, 2, 4, comb);
            c.rect(27, 3, 2, 3, comb);
            c.rect(22, 8, 2, 2, pal.eye);
            c.rect(25, 8, 2, 2, pal.eye);
            c.rect(22, 12, 4, 3, beak);
            c.rect(23, 15, 2, 2, comb);
            c.rect(20, 30, 2, 8, leg);
            c.rect(26, 30, 2, 8, leg);
        } else if (view.equals("side")) {
            c.rect(14, 16, 22, 14, pal.body);
            decorate(c, 14, 16, 22, 14, pal, 52);
            c.rect(16, 18, 12, 8, pal.bodyDark);
            c.rect(8, 6, 10, 10, pal.face);
            c.rect(10, 3, 2, 3, comb);
            c.rect(13, 2, 2, 4, comb);
            c.rect(4, 11, 4, 3, beak);
            c.rect(11, 8, 2, 2, pal.eye);
            c.rect(10, 14, 2, 3, comb);
            c.rect(34, 10, 7, 8, pal.accent);
            c.rect(37, 7, 5, 6, pal.accent);
            c.rect(20, 30, 2, 8, leg);
            c.rect(26, 30, 2, 8, leg);
        } else {
            c.rect(16, 16, 16, 14, pal.body);
            decorate(c, 16, 16, 16, 14, pal, 63);
            c.rect(18, 9, 12, 8, pal.accent);
            c.rect(21, 6, 6, 5, pal.accent);
            c.rect(20, 30, 2, 8, leg);
            c.rect(26, 30, 2, 8, leg);
        }
        return c;
    }

    static void sheet(Path out, String kind, Palette pal, BufferedImage texture) throws IOException {
        BufferedImage img = new BufferedImage(920, 240, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(new Color(0x1B2027));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        String[] views = {"front", "side", "rear"};
        for (int i = 0; i < 3; i++) {
            Canvas c = kind.equals("chicken") ? chickenView(views[i], pal) : quadrupedView(views[i], pal);
            g.drawImage(c.image(3), 16 + i * 168, 54, null);
            g.setColor(new Color(0x2E3742));
            g.fillRect(16 + i * 168 - 4, 50, 152, 140);
            g.drawImage(c.image(3), 16 + i * 168, 54, null);
        }
        g.setColor(new Color(0x2E3742));
        g.fillRect(524, 54, 272, 140);
        g.drawImage(texture, 532, 60, 256, 128, null);
        g.dispose();
        Files.createDirectories(out.getParent());
        ImageIO.write(img, "png", out.toFile());
    }

    static Palette pal(String name) {
        Palette p = new Palette();
        switch (name) {
            case "feathered_sheep" -> {
                p.body = rgb(242, 234, 216);
                p.bodyDark = rgb(216, 203, 176);
                p.face = rgb(232, 220, 200);
                p.leg = rgb(201, 183, 154);
                p.accent = rgb(255, 255, 255);
                p.pattern = 0;
            }
            case "swift_mane_sheep" -> {
                p.body = rgb(176, 122, 69);
                p.bodyDark = rgb(122, 78, 40);
                p.face = rgb(201, 143, 90);
                p.leg = rgb(138, 90, 48);
                p.accent = rgb(74, 46, 22);
                p.pattern = 1;
            }
            case "dairy_chicken" -> {
                p.body = rgb(244, 244, 244);
                p.bodyDark = rgb(107, 74, 50);
                p.face = rgb(255, 255, 255);
                p.leg = rgb(224, 169, 60);
                p.accent = rgb(217, 87, 75);
                p.pattern = 2;
            }
            case "prism_chicken" -> {
                p.body = rgb(53, 198, 214);
                p.bodyDark = rgb(140, 92, 240);
                p.face = rgb(127, 233, 242);
                p.leg = rgb(224, 169, 60);
                p.accent = rgb(224, 82, 62);
                p.pattern = 3;
            }
            case "plumed_cow" -> {
                p.body = rgb(237, 230, 214);
                p.bodyDark = rgb(205, 191, 164);
                p.face = rgb(217, 203, 176);
                p.leg = rgb(168, 140, 102);
                p.accent = rgb(255, 255, 255);
                p.pattern = 0;
            }
            default -> {
                p.body = rgb(61, 43, 82);
                p.bodyDark = rgb(42, 30, 60);
                p.face = rgb(86, 64, 106);
                p.leg = rgb(46, 36, 64);
                p.accent = rgb(79, 227, 193);
                p.pattern = 4;
            }
        }
        return p;
    }

    static BufferedImage readEntry(ZipFile zip, String needle) throws IOException {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry e = entries.nextElement();
            if (e.getName().endsWith(needle)) {
                try (InputStream in = zip.getInputStream(e)) {
                    return ImageIO.read(in);
                }
            }
        }
        throw new IOException("entry not found: " + needle);
    }

    public static void main(String[] args) throws Exception {
        Path res = Path.of(args[1]);
        Path previewDir = Path.of(args[2]);
        Path entityDir = res.resolve("assets/genecore/textures/entity");
        Files.createDirectories(entityDir);
        try (ZipFile zip = new ZipFile(new File(args[0]))) {
            BufferedImage sheep = readEntry(zip, "entity/sheep/sheep.png");
            BufferedImage chicken = readEntry(zip, "entity/chicken.png");
            BufferedImage cow = readEntry(zip, "entity/cow/cow.png");
            System.out.println("vanilla textures: sheep=" + sheep.getWidth() + "x" + sheep.getHeight()
                    + " chicken=" + chicken.getWidth() + "x" + chicken.getHeight()
                    + " cow=" + cow.getWidth() + "x" + cow.getHeight());

            BufferedImage featheredSheep = featherSkin(sheep, rgb(255, 252, 240), rgb(238, 229, 208), rgb(206, 193, 168), false);
            BufferedImage maneSheep = maneSkin(sheep);
            BufferedImage dairyChicken = spottedChicken(chicken, false);
            BufferedImage prismChicken = spottedChicken(chicken, true);
            BufferedImage plumedCow = featherSkin(cow, rgb(255, 252, 240), rgb(236, 228, 210), rgb(200, 186, 160), false);
            BufferedImage mutantSheep = mutantSheepSkin(sheep);

            Object[][] defs = {
                    {"feathered_sheep", "quadruped", featheredSheep},
                    {"swift_mane_sheep", "quadruped", maneSheep},
                    {"dairy_chicken", "chicken", dairyChicken},
                    {"prism_chicken", "chicken", prismChicken},
                    {"plumed_cow", "quadruped", plumedCow},
                    {"mutant_sheep", "quadruped", mutantSheep}};
            for (Object[] d : defs) {
                String name = (String) d[0];
                BufferedImage tex = (BufferedImage) d[2];
                ImageIO.write(tex, "png", entityDir.resolve(name + ".png").toFile());
                sheet(previewDir.resolve("creatures").resolve(name + ".png"), (String) d[1], pal(name), tex);
                System.out.println("creature: " + name + " -> " + tex.getWidth() + "x" + tex.getHeight());
            }
        }
    }
}
