import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Original pixel-art generator for the GeneCore mod.
 * Usage: java TextureGen.java <resourcesDir> <previewDir>
 */
public class TextureGen {
    // ------------------------------------------------------------------ palette
    static final int INK = 0xFF1E2227, FRAME_DARK = 0xFF2E343C, FRAME_MID = 0xFF3D454F, FRAME_LIGHT = 0xFF4E5863,
            FRAME_HI = 0xFF66717D, STEEL_D = 0xFF7B8792, STEEL = 0xFFA8B3BC, STEEL_L = 0xFFCBD4DA, STEEL_HI = 0xFFE4EAEE,
            SCREEN_D = 0xFF0E141B, SCREEN_M = 0xFF16212B, SCREEN_BLUE = 0xFF12283A, GEL = 0xFF16283C,
            CYAN_D = 0xFF1E7F8C, CYAN = 0xFF35C6D6, CYAN_L = 0xFF7FE9F2,
            GREEN_D = 0xFF1D6B55, GREEN = 0xFF38B88A, GREEN_L = 0xFF7DF0BE,
            BLUE = 0xFF3E63D8, BLUE_L = 0xFF7C9BF2, RED = 0xFFE0523E, RED_D = 0xFF8A2C22,
            AMBER = 0xFFFFB648, AMBER_D = 0xFFA86A1E, PURPLE = 0xFF8C5CF0, PURPLE_D = 0xFF4A2F7A,
            WHITE = 0xFFF2F6F8, CREAM = 0xFFF0E6D2, CREAM_D = 0xFFD3C3A6, GLASS_HI = 0xFFD8F2F2, GLASS = 0xFFA8DEDE,
            GLASS_D = 0xFF6FB9BE, GLASS_SH = 0xFF4E9AA3, WOOD = 0xFF8A6238;

    static int shade(int c, double f) {
        int a = (c >>> 24) & 255;
        int r = (int) Math.min(255, Math.round(((c >> 16) & 255) * f));
        int g = (int) Math.min(255, Math.round(((c >> 8) & 255) * f));
        int b = (int) Math.min(255, Math.round((c & 255) * f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static int mix(int c1, int c2, double t) {
        int a = (int) Math.round(((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
        int r = (int) Math.round(((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) Math.round(((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) Math.round((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ pixel canvas
    static final class Tex {
        final int w, h;
        final int[] p;

        Tex(int w, int h) {
            this.w = w;
            this.h = h;
            this.p = new int[w * h];
        }

        void set(int x, int y, int c) {
            if (x >= 0 && y >= 0 && x < this.w && y < this.h) {
                this.p[y * this.w + x] = c;
            }
        }

        int get(int x, int y) {
            if (x < 0 || y < 0 || x >= this.w || y >= this.h) {
                return 0;
            }
            return this.p[y * this.w + x];
        }

        void fill(int x, int y, int ww, int hh, int c) {
            for (int yy = y; yy < y + hh; yy++) {
                for (int xx = x; xx < x + ww; xx++) {
                    this.set(xx, yy, c);
                }
            }
        }

        void rect(int x, int y, int ww, int hh, int c) {
            this.hline(x, y, ww, c);
            this.hline(x, y + hh - 1, ww, c);
            this.vline(x, y, hh, c);
            this.vline(x + ww - 1, y, hh, c);
        }

        void hline(int x, int y, int ww, int c) {
            for (int i = 0; i < ww; i++) {
                this.set(x + i, y, c);
            }
        }

        void vline(int x, int y, int hh, int c) {
            for (int i = 0; i < hh; i++) {
                this.set(x, y + i, c);
            }
        }

        void disc(double cx, double cy, double rMin, double rMax, int c) {
            for (int y = 0; y < this.h; y++) {
                for (int x = 0; x < this.w; x++) {
                    double d = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
                    if (d >= rMin && d < rMax) {
                        this.set(x, y, c);
                    }
                }
            }
        }

        BufferedImage image(int scale) {
            BufferedImage img = new BufferedImage(this.w * scale, this.h * scale, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < this.h; y++) {
                for (int x = 0; x < this.w; x++) {
                    int c = this.p[y * this.w + x];
                    for (int dy = 0; dy < scale; dy++) {
                        for (int dx = 0; dx < scale; dx++) {
                            img.setRGB(x * scale + dx, y * scale + dy, c);
                        }
                    }
                }
            }
            return img;
        }

        void save(Path path) throws IOException {
            Files.createDirectories(path.getParent());
            ImageIO.write(this.image(1), "png", path.toFile());
        }
    }

    // ------------------------------------------------------------------ shared block bits
    static void casing(Tex t) {
        t.fill(0, 0, 16, 16, FRAME_MID);
        t.rect(0, 0, 16, 16, INK);
        t.hline(1, 1, 14, FRAME_LIGHT);
        t.vline(1, 1, 14, FRAME_LIGHT);
        t.hline(1, 14, 14, FRAME_DARK);
        t.vline(14, 1, 14, FRAME_DARK);
        t.set(2, 2, FRAME_HI);
        t.set(13, 2, FRAME_HI);
        t.set(2, 13, FRAME_HI);
        t.set(13, 13, FRAME_HI);
        t.set(4, 3, FRAME_LIGHT);
        t.set(11, 12, FRAME_LIGHT);
        t.set(3, 12, FRAME_DARK);
        t.set(12, 3, FRAME_DARK);
    }

    static void steelPlate(Tex t, int x, int y, int w, int h) {
        t.fill(x, y, w, h, STEEL);
        t.rect(x, y, w, h, STEEL_D);
        t.hline(x + 1, y + 1, w - 2, STEEL_L);
        t.vline(x + 1, y + 1, h - 2, STEEL_L);
        t.hline(x + 1, y + h - 2, w - 2, STEEL_D);
        t.vline(x + w - 2, y + 1, h - 2, STEEL_D);
    }

    record MachineTex(String id, Tex top, Tex side, Tex front, Tex active) {
    }

    static MachineTex geneExtractor() {
        Tex top = new Tex(16, 16);
        casing(top);
        steelPlate(top, 4, 4, 8, 8);
        top.fill(5, 5, 6, 6, SCREEN_D);
        top.set(6, 6, GREEN);
        top.set(9, 6, CYAN);
        top.set(6, 9, CYAN);
        top.set(9, 9, GREEN);
        top.set(7, 7, FRAME_MID);
        top.set(8, 8, FRAME_MID);

        Tex side = new Tex(16, 16);
        casing(side);
        steelPlate(side, 3, 3, 10, 9);
        for (int y = 8; y <= 10; y++) {
            side.hline(5, y, 6, FRAME_DARK);
        }
        side.vline(7, 4, 3, GREEN);
        side.set(8, 4, GREEN_L);
        side.set(8, 5, GREEN);
        side.set(8, 6, GREEN_D);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawExtractor(front, false);
        drawExtractor(active, true);
        return new MachineTex("gene_extractor", top, side, front, active);
    }

    static void drawExtractor(Tex t, boolean a) {
        steelPlate(t, 3, 2, 10, 11);
        t.fill(5, 3, 6, 7, SCREEN_D);
        if (a) {
            t.rect(5, 3, 6, 7, CYAN_D);
        }
        int[] s1 = {6, 5, 5, 6, 7, 8};
        int[] s2 = {8, 9, 9, 8, 7, 6};
        int cA = a ? CYAN_L : shade(CYAN, 0.45);
        int cB = a ? GREEN_L : shade(GREEN, 0.45);
        int cR = a ? GREEN_D : FRAME_DARK;
        for (int i = 0; i < 6; i++) {
            int y = 3 + i;
            t.set(s1[i], y, cA);
            t.set(s2[i], y, cB);
            if (i % 2 == 0) {
                for (int x = Math.min(s1[i], s2[i]) + 1; x < Math.max(s1[i], s2[i]); x++) {
                    t.set(x, y, cR);
                }
            }
        }
        t.fill(6, 10, 4, 2, a ? GREEN : GREEN_D);
        t.set(7, 10, a ? GREEN_L : GREEN);
        t.set(4, 12, a ? GREEN_L : GREEN);
        t.set(6, 12, a ? AMBER : AMBER_D);
        t.set(8, 12, a ? CYAN : FRAME_DARK);
        if (a) {
            t.set(11, 3, CYAN_L);
            t.set(10, 4, CYAN_D);
            t.set(11, 11, GREEN_L);
        }
    }

    static MachineTex pcrCycler() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(8, 8, 3.0, 5.2, STEEL_D);
        top.disc(8, 8, 2.9, 4.7, STEEL);
        top.disc(8, 8, 0, 2.9, SCREEN_D);
        top.set(8, 6, STEEL_L);
        top.set(8, 9, STEEL_D);
        top.set(6, 8, STEEL_D);
        top.set(9, 8, STEEL_L);
        top.set(7, 7, FRAME_LIGHT);
        top.set(8, 8, FRAME_HI);

        Tex side = new Tex(16, 16);
        casing(side);
        for (int x = 3; x <= 11; x += 2) {
            side.vline(x, 4, 8, FRAME_DARK);
            side.vline(x + 1, 4, 8, STEEL_D);
        }
        side.hline(4, 12, 8, AMBER_D);
        side.set(4, 12, AMBER);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawPcr(front, false);
        drawPcr(active, true);
        return new MachineTex("pcr_cycler", top, side, front, active);
    }

    static void drawPcr(Tex t, boolean a) {
        t.fill(3, 2, 10, 6, SCREEN_D);
        t.rect(3, 2, 10, 6, FRAME_DARK);
        int[] bx = {4, 6, 8, 10};
        int[] bh = {2, 4, 3, 4};
        int[] bc = {BLUE, AMBER, RED, CYAN};
        for (int i = 0; i < 4; i++) {
            int col = a ? bc[i] : shade(bc[i], 0.4);
            for (int k = 0; k < bh[i]; k++) {
                t.set(bx[i], 6 - k, col);
            }
        }
        steelPlate(t, 3, 9, 10, 4);
        for (int wx : new int[]{4, 7, 10}) {
            t.fill(wx, 10, 2, 2, SCREEN_D);
            if (a) {
                t.set(wx, 10, AMBER);
                t.set(wx + 1, 11, AMBER_D);
            }
        }
        t.set(12, 12, a ? AMBER : AMBER_D);
        if (a) {
            t.hline(4, 13, 8, AMBER_D);
            t.set(3, 7, CYAN_D);
            t.set(12, 7, CYAN_D);
        }
    }

    static MachineTex reverseTranscription() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(5, 8, 2.0, 3.3, STEEL);
        top.disc(5, 8, 0, 2.0, SCREEN_D);
        top.set(5, 8, CYAN);
        top.disc(11, 8, 2.0, 3.3, STEEL);
        top.disc(11, 8, 0, 2.0, SCREEN_D);
        top.set(10, 8, BLUE);
        top.set(12, 8, BLUE);
        top.set(8, 8, STEEL_L);
        top.set(8, 7, STEEL_D);

        Tex side = new Tex(16, 16);
        casing(side);
        side.hline(2, 5, 12, STEEL_D);
        side.hline(2, 4, 12, STEEL_L);
        side.fill(4, 3, 2, 4, FRAME_DARK);
        side.fill(11, 3, 2, 4, FRAME_DARK);
        side.hline(4, 10, 8, STEEL_D);
        side.hline(4, 9, 8, FRAME_LIGHT);
        side.set(8, 7, GREEN);
        side.set(8, 8, GREEN_D);
        side.set(7, 12, CYAN_D);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawRT(front, false);
        drawRT(active, true);
        return new MachineTex("reverse_transcription_machine", top, side, front, active);
    }

    static void drawRT(Tex t, boolean a) {
        t.fill(3, 2, 10, 6, SCREEN_D);
        t.rect(3, 2, 10, 6, FRAME_DARK);
        int rna = a ? AMBER : shade(AMBER, 0.45);
        int dna1 = a ? CYAN_L : shade(CYAN, 0.45);
        int dna2 = a ? BLUE_L : shade(BLUE, 0.45);
        t.set(4, 3, rna);
        t.set(4, 4, rna);
        t.set(5, 4, rna);
        t.set(5, 5, rna);
        t.set(4, 6, rna);
        t.fill(6, 4, 2, 2, a ? AMBER : AMBER_D);
        if (a) {
            t.set(6, 4, WHITE);
        }
        t.vline(9, 3, 4, dna1);
        t.vline(11, 3, 4, dna2);
        t.set(10, 3, a ? CYAN_D : FRAME_DARK);
        t.set(10, 5, a ? BLUE : FRAME_DARK);
        steelPlate(t, 3, 9, 10, 4);
        t.hline(5, 10, 6, FRAME_DARK);
        t.hline(5, 11, 6, FRAME_DARK);
        t.set(4, 12, a ? CYAN : CYAN_D);
        t.set(11, 12, a ? GREEN : GREEN_D);
    }

    static MachineTex electrophoresis() {
        Tex top = new Tex(16, 16);
        casing(top);
        steelPlate(top, 3, 3, 10, 10);
        top.fill(4, 4, 8, 8, GEL);
        top.set(5, 5, RED);
        top.set(10, 5, FRAME_LIGHT);
        top.hline(5, 8, 3, CYAN);
        top.hline(6, 10, 4, AMBER);

        Tex side = new Tex(16, 16);
        casing(side);
        side.vline(5, 2, 12, FRAME_DARK);
        side.vline(6, 2, 12, SCREEN_D);
        side.vline(7, 2, 12, RED_D);
        side.vline(8, 2, 12, SCREEN_BLUE);
        side.vline(9, 2, 12, FRAME_DARK);
        side.hline(4, 5, 7, FRAME_MID);
        side.hline(4, 10, 7, FRAME_MID);
        side.set(4, 5, STEEL_D);
        side.set(10, 5, STEEL_D);
        side.set(4, 10, STEEL_D);
        side.set(10, 10, STEEL_D);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawGel(front, false);
        drawGel(active, true);
        return new MachineTex("electrophoresis_unit", top, side, front, active);
    }

    static void drawGel(Tex t, boolean a) {
        steelPlate(t, 2, 2, 12, 10);
        t.fill(3, 3, 10, 8, GEL);
        t.set(4, 3, a ? RED : RED_D);
        t.set(11, 3, FRAME_HI);
        // ladder lane
        for (int y : new int[]{4, 6, 8, 10}) {
            t.set(4, y, a ? STEEL_L : STEEL_D);
        }
        // sample lanes
        int alpha = a ? 1 : 0;
        if (alpha == 1) {
            t.hline(6, 7, 3, CYAN_L);
            t.set(7, 7, WHITE);
            t.hline(6, 4, 3, AMBER);
            t.hline(9, 5, 2, BLUE_L);
            t.hline(9, 9, 2, GREEN_L);
            t.set(5, 6, CYAN_D);
            t.set(10, 3, CYAN_D);
            t.hline(3, 11, 10, CYAN_D);
        } else {
            t.hline(6, 7, 3, shade(CYAN, 0.45));
            t.hline(6, 4, 3, shade(AMBER, 0.45));
            t.hline(9, 5, 2, shade(BLUE, 0.45));
            t.hline(9, 9, 2, shade(GREEN, 0.45));
        }
        t.set(4, 13, a ? GREEN : GREEN_D);
        t.set(6, 13, a ? CYAN : CYAN_D);
    }

    static MachineTex vectorAssembly() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(8, 8, 3.6, 5.2, STEEL_D);
        top.disc(8, 8, 3.4, 4.8, STEEL);
        top.disc(8, 8, 0, 3.4, SCREEN_D);
        top.set(8, 8, STEEL_L);
        top.set(8, 5, CYAN_D);
        top.set(11, 8, CYAN_D);
        top.set(8, 11, CYAN_D);
        top.set(5, 8, CYAN_D);

        Tex side = new Tex(16, 16);
        casing(side);
        side.hline(2, 5, 12, FRAME_DARK);
        side.hline(2, 6, 12, STEEL_D);
        side.hline(2, 10, 12, FRAME_DARK);
        side.hline(2, 11, 12, STEEL_D);
        side.set(4, 5, FRAME_HI);
        side.set(11, 10, FRAME_HI);
        side.set(13, 3, GREEN);
        side.set(3, 8, STEEL_L);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawVector(front, false);
        drawVector(active, true);
        return new MachineTex("vector_assembly_bench", top, side, front, active);
    }

    static void drawVector(Tex t, boolean a) {
        steelPlate(t, 3, 2, 10, 8);
        t.fill(4, 3, 8, 6, SCREEN_D);
        int ring = a ? CYAN_L : shade(CYAN, 0.45);
        int ins = a ? AMBER : shade(AMBER, 0.45);
        for (int y = 3; y <= 8; y++) {
            for (int x = 4; x <= 11; x++) {
                double d = Math.hypot(x + 0.5 - 7.5, y + 0.5 - 5.5);
                if (d >= 2.0 && d < 3.0 && !(x >= 9 && (y == 5 || y == 6))) {
                    t.set(x, y, ring);
                }
            }
        }
        t.fill(9, 5, 2, 1, ins);
        t.set(10, 6, ins);
        if (a) {
            t.set(7, 4, WHITE);
            t.set(5, 7, GREEN_L);
        }
        // robotic arm
        t.set(11, 3, STEEL_L);
        t.set(11, 4, a ? AMBER : AMBER_D);
        t.set(10, 4, STEEL);
        steelPlate(t, 3, 11, 10, 3);
        t.set(4, 12, a ? GREEN : GREEN_D);
        t.set(6, 12, a ? CYAN : CYAN_D);
        t.hline(8, 12, 4, FRAME_DARK);
    }

    static MachineTex geneScanner() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(8, 8, 4.2, 5.8, STEEL_D);
        top.disc(8, 8, 3.5, 4.9, STEEL);
        top.disc(8, 8, 0, 3.5, SCREEN_D);
        top.disc(8, 8, 0, 1.5, CYAN_D);
        top.set(8, 8, CYAN_L);
        top.set(8, 4, CYAN_D);
        top.set(11, 8, CYAN_D);
        top.set(8, 11, CYAN_D);
        top.set(4, 8, CYAN_D);

        Tex side = new Tex(16, 16);
        casing(side);
        side.hline(3, 4, 10, GREEN);
        side.set(7, 4, GREEN_L);
        side.set(8, 4, GREEN_L);
        int[] heights = {2, 5, 3, 4};
        int[] cols = {4, 6, 8, 10};
        for (int i = 0; i < 4; i++) {
            side.vline(cols[i], 8 - heights[i], heights[i], i % 2 == 0 ? GREEN_D : FRAME_LIGHT);
        }
        side.vline(12, 6, 6, FRAME_DARK);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawScanner(front, false);
        drawScanner(active, true);
        return new MachineTex("gene_scanner", top, side, front, active);
    }

    static void drawScanner(Tex t, boolean a) {
        t.disc(8, 7, 4.6, 6.0, STEEL_D);
        t.disc(8, 7, 3.9, 5.0, STEEL);
        t.disc(8, 7, 0, 3.9, SCREEN_D);
        t.disc(8, 7, 1.4, 2.6, a ? CYAN : shade(CYAN, 0.4));
        t.disc(8, 7, 0, 1.2, SCREEN_M);
        if (a) {
            t.disc(8, 7, 2.6, 3.3, CYAN_D);
            t.set(7, 6, WHITE);
            t.set(9, 8, CYAN_L);
        } else {
            t.set(7, 6, CYAN_D);
        }
        t.set(3, 3, a ? CYAN : FRAME_HI);
        t.set(12, 3, a ? GREEN : FRAME_HI);
        t.set(3, 12, a ? GREEN : FRAME_HI);
        t.set(12, 12, FRAME_HI);
        steelPlate(t, 5, 13, 6, 2);
        t.set(6, 13, a ? GREEN : GREEN_D);
        t.set(9, 13, a ? AMBER : AMBER_D);
    }

    static MachineTex embryoCulture() {
        Tex top = new Tex(16, 16);
        casing(top);
        steelPlate(top, 3, 3, 10, 10);
        top.fill(5, 5, 6, 6, GLASS_D);
        top.fill(6, 6, 4, 4, GLASS);
        top.set(6, 6, GLASS_HI);
        top.set(7, 7, GREEN);
        top.set(8, 8, GREEN_L);
        top.rect(5, 5, 6, 6, GLASS_SH);

        Tex side = new Tex(16, 16);
        casing(side);
        steelPlate(side, 2, 2, 12, 12);
        side.fill(3, 3, 10, 10, GLASS);
        side.fill(3, 3, 10, 3, GLASS_HI);
        side.hline(3, 6, 10, GLASS_D);
        side.fill(3, 8, 10, 5, GREEN_D);
        side.hline(3, 8, 10, mix(GLASS_D, GREEN, 0.5));
        side.fill(3, 11, 10, 2, GREEN);
        side.set(4, 4, WHITE);
        side.set(5, 5, GLASS_HI);
        side.set(10, 9, GREEN_L);
        side.set(7, 11, GREEN_L);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawEmbryo(front, false);
        drawEmbryo(active, true);
        return new MachineTex("embryo_culture_chamber", top, side, front, active);
    }

    static void drawEmbryo(Tex t, boolean a) {
        steelPlate(t, 2, 2, 12, 12);
        t.fill(3, 3, 10, 10, a ? GLASS : GLASS_D);
        t.fill(3, 3, 10, 2, a ? STEEL_HI : GLASS_HI);
        t.hline(3, 5, 10, GLASS_D);
        t.fill(3, 8, 10, 5, a ? GREEN : GREEN_D);
        t.hline(3, 8, 10, mix(GLASS_D, GREEN, 0.6));
        // embryo
        int body = a ? 0xFF4A2E5C : 0xFF352342;
        t.fill(7, 8, 2, 1, body);
        t.fill(7, 9, 2, 1, body);
        t.set(7, 8, a ? 0xFF8E6BB0 : 0xFF56406A);
        t.set(6, 9, body);
        t.set(9, 9, body);
        t.set(8, 10, body);
        // bubbles + sheen
        t.set(5, 4, WHITE);
        t.set(6, 5, GLASS_HI);
        if (a) {
            t.set(5, 10, GREEN_L);
            t.set(10, 7, GREEN_L);
            t.set(9, 11, GREEN_L);
            t.set(6, 7, GREEN);
            t.disc(7.5, 9.4, 2.2, 2.9, GREEN_D);
        } else {
            t.set(5, 11, GREEN);
        }
        t.set(4, 13, a ? GREEN_L : GREEN);
        t.set(11, 13, a ? CYAN : CYAN_D);
    }

    static MachineTex incubator() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(8, 8, 3.4, 5.4, STEEL_D);
        top.disc(8, 8, 2.8, 4.6, STEEL);
        top.disc(8, 8, 0, 2.8, AMBER_D);
        top.set(8, 8, AMBER);
        top.set(7, 7, AMBER);
        top.set(8, 5, FRAME_DARK);
        top.set(4, 8, FRAME_DARK);
        top.set(11, 9, FRAME_DARK);

        Tex side = new Tex(16, 16);
        casing(side);
        steelPlate(side, 3, 3, 10, 4);
        side.set(11, 4, AMBER);
        for (int y : new int[]{9, 11, 13}) {
            side.hline(3, y, 10, FRAME_DARK);
            if (y < 13) {
                side.hline(3, y + 1, 10, AMBER_D);
            }
        }
        side.set(6, 10, AMBER);
        side.set(10, 12, AMBER);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawIncubator(front, false);
        drawIncubator(active, true);
        return new MachineTex("incubator", top, side, front, active);
    }

    static void drawIncubator(Tex t, boolean a) {
        steelPlate(t, 2, 2, 12, 12);
        t.fill(3, 3, 10, 10, a ? 0xFF3A2016 : 0xFF231712);
        // heat pad
        for (int x : new int[]{4, 6, 8, 10}) {
            t.fill(x, 10, 2, 2, a ? AMBER : AMBER_D);
            if (a) {
                t.set(x, 11, RED);
            } else {
                t.set(x, 11, shade(AMBER, 0.35));
            }
        }
        // egg
        int egg = CREAM;
        int eggSh = CREAM_D;
        t.fill(7, 4, 2, 1, egg);
        for (int y = 5; y <= 8; y++) {
            t.fill(6, y, 4, 1, egg);
            t.set(9, y, eggSh);
        }
        t.fill(7, 9, 2, 1, egg);
        t.set(7, 5, WHITE);
        t.set(6, 8, eggSh);
        if (a) {
            t.set(7, 7, 0xFF6B5B4B);
            t.set(8, 8, 0xFF6B5B4B);
            t.set(9, 7, 0xFF6B5B4B);
            t.set(8, 6, 0xFF8A7862);
            t.set(5, 6, AMBER_D);
            t.set(10, 5, AMBER_D);
            t.hline(4, 12, 8, AMBER_D);
        } else {
            t.set(7, 7, eggSh);
        }
        t.set(4, 13, a ? GREEN : GREEN_D);
        t.set(11, 13, a ? AMBER : AMBER_D);
    }

    static MachineTex bioGenerator() {
        Tex top = new Tex(16, 16);
        casing(top);
        top.disc(8, 8, 3.0, 5.2, STEEL_D);
        top.disc(8, 8, 2.9, 4.7, STEEL);
        top.disc(8, 8, 0, 2.9, SCREEN_D);
        top.disc(8, 8, 0, 1.2, GREEN_D);
        top.set(8, 8, GREEN_L);
        top.set(8, 6, GREEN);
        top.set(9, 8, GREEN);
        top.set(7, 9, GREEN);

        Tex side = new Tex(16, 16);
        casing(side);
        for (int y = 6; y <= 10; y += 2) {
            side.hline(3, y, 8, FRAME_DARK);
            side.hline(3, y + 1, 8, STEEL_D);
        }
        side.vline(12, 3, 10, FRAME_DARK);
        side.vline(13, 3, 10, STEEL_D);
        side.set(12, 8, GREEN_L);
        side.set(12, 9, GREEN);
        side.set(6, 4, GREEN);

        Tex front = new Tex(16, 16);
        Tex active = new Tex(16, 16);
        casing(front);
        casing(active);
        drawBioGen(front, false);
        drawBioGen(active, true);
        return new MachineTex("bio_generator", top, side, front, active);
    }

    static void drawBioGen(Tex t, boolean a) {
        steelPlate(t, 3, 3, 10, 10);
        t.fill(4, 4, 8, 8, SCREEN_D);
        int g1 = a ? GREEN : GREEN_D;
        int g2 = a ? GREEN_L : shade(GREEN, 0.5);
        t.hline(5, 11, 6, g1);
        t.fill(6, 10, 4, 1, g1);
        t.fill(7, 9, 2, 1, g1);
        t.set(7, 8, g2);
        t.set(8, 8, g1);
        t.set(7, 7, g2);
        if (a) {
            t.set(5, 11, AMBER);
            t.set(10, 11, AMBER);
            t.set(8, 9, GREEN_L);
            t.set(6, 6, GREEN_D);
            t.set(9, 6, GREEN_D);
        }
        steelPlate(t, 3, 13, 10, 2);
        t.set(4, 13, a ? GREEN_L : GREEN);
        t.set(11, 13, a ? AMBER : AMBER_D);
    }

    // ------------------------------------------------------------------ isometric preview
    static void drawFace(Graphics2D g, Tex tex, double ox, double oy, double exx, double exy, double eyx, double eyy, double light) {
        for (int v = 0; v < 16; v++) {
            for (int u = 0; u < 16; u++) {
                int c = tex.get(u, v);
                if (((c >>> 24) & 255) < 8) {
                    continue;
                }
                Polygon poly = new Polygon();
                double[][] corners = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
                for (double[] d : corners) {
                    double px = ox + (u + d[0]) * exx + (v + d[1]) * eyx;
                    double py = oy + (u + d[0]) * exy + (v + d[1]) * eyy;
                    poly.addPoint((int) Math.round(px), (int) Math.round(py));
                }
                g.setColor(new Color(shade(c, light), true));
                g.fillPolygon(poly);
                g.setStroke(new BasicStroke(1.0f));
                g.drawPolygon(poly);
            }
        }
    }

    static void drawIsoCube(Graphics2D g, Tex top, Tex left, Tex right, int cx, int topY, int P) {
        double w2 = 16 * 0.8660254 * P;
        double h4 = 16 * 0.5 * P;
        double ax = cx, ay = topY;
        double bx = cx + w2, by = topY + h4;
        double ccx = cx, ccy = topY + 2 * h4;
        double dx = cx - w2, dy = topY + h4;
        double sh = 16.0 * P;
        // top face
        drawFace(g, top, ax, ay, (bx - ax) / 16.0, (by - ay) / 16.0, (dx - ax) / 16.0, (dy - ay) / 16.0, 1.06);
        // left face (front)
        drawFace(g, left, dx, dy, (ccx - dx) / 16.0, (ccy - dy) / 16.0, 0, P, 1.0);
        // right face (side)
        drawFace(g, right, ccx, ccy, (bx - ccx) / 16.0, (by - ccy) / 16.0, 0, P, 0.80);
        // silhouette edges
        g.setColor(new Color(INK));
        g.setStroke(new BasicStroke(1.6f));
        g.drawLine((int) ax, (int) ay, (int) bx, (int) by);
        g.drawLine((int) bx, (int) by, (int) ccx, (int) ccy);
        g.drawLine((int) ccx, (int) ccy, (int) dx, (int) dy);
        g.drawLine((int) dx, (int) dy, (int) ax, (int) ay);
        g.drawLine((int) dx, (int) dy, (int) dx, (int) (dy + sh));
        g.drawLine((int) bx, (int) by, (int) bx, (int) (by + sh));
        g.drawLine((int) ccx, (int) ccy, (int) ccx, (int) (ccy + sh));
        g.drawLine((int) dx, (int) (dy + sh), (int) ccx, (int) (ccy + sh));
        g.drawLine((int) ccx, (int) (ccy + sh), (int) bx, (int) (by + sh));
    }

    static void preview(MachineTex m, Path out) throws IOException {
        int cell = 212;
        int P = 6;
        BufferedImage img = new BufferedImage(cell * 4, 246, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(new Color(0x1B2027));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(new Color(0x2A323B));
        g.fillRect(0, 0, img.getWidth(), 1);
        g.fillRect(0, img.getHeight() - 1, img.getWidth(), 1);
        // 1) front view
        drawIsoCube(g, m.top(), m.front(), m.side(), cell / 2, 22, P);
        // 2) side view
        drawIsoCube(g, m.top(), m.side(), m.side(), cell + cell / 2, 22, P);
        // 3) top view (flat)
        BufferedImage topImg = m.top().image(8);
        g.drawImage(topImg, cell * 2 + (cell - 128) / 2, 42, null);
        // 4) active view
        drawIsoCube(g, m.top(), m.active(), m.side(), cell * 3 + cell / 2, 22, P);
        g.dispose();
        Files.createDirectories(out.getParent());
        ImageIO.write(img, "png", out.toFile());
    }

    // ------------------------------------------------------------------ GUI backgrounds
    record Layout(String id, int[] sx, int[] sy, int barX, int barY, int barW, int barH, boolean vertical,
                  int winX, int winY, int winW, int winH, int statusX, int statusY) {
    }

    static final int GUI_PANEL = 0xFF2A3038, GUI_DARK = 0xFF12161A, GUI_EDGE_L = 0xFF3F4852, GUI_EDGE_D = 0xFF1C2127,
            GUI_INSET = 0xFF171C22, GUI_SLOT = 0xFF3B444E, GUI_SLOT_SH = 0xFF232A31, GUI_SLOT_HI = 0xFF525E6B,
            GUI_FRAME = 0xFF0D1014, GUI_ACCENT = 0xFF35C6D6;

    static final Layout[] LAYOUTS = {
            new Layout("gene_extractor", new int[]{24, 124, 124, 124}, new int[]{34, 16, 38, 60}, 52, 34, 34, 14, false, -1, -1, 0, 0, 34, 73),
            new Layout("pcr_cycler", new int[]{22, 22, 44, 44, 134}, new int[]{18, 42, 18, 42, 30}, 72, 22, 56, 12, false, 72, 38, 56, 28, 34, 73),
            new Layout("reverse_transcription_machine", new int[]{22, 22, 44, 134}, new int[]{20, 44, 20, 30}, 72, 22, 56, 12, false, 72, 38, 56, 28, 34, 73),
            new Layout("electrophoresis_unit", new int[]{20, 20, 134}, new int[]{18, 46, 40}, 62, 58, 56, 12, false, 62, 10, 56, 44, 34, 73),
            new Layout("vector_assembly_bench", new int[]{22, 44, 22, 134}, new int[]{18, 18, 44, 30}, 72, 54, 56, 12, false, 72, 14, 56, 36, 34, 73),
            new Layout("gene_scanner", new int[]{20, 134}, new int[]{30, 30}, 56, 58, 56, 12, false, 56, 12, 56, 42, 34, 73),
            new Layout("embryo_culture_chamber", new int[]{20, 40, 40, 40, 20, 134}, new int[]{16, 16, 36, 56, 48, 30}, 68, 58, 58, 12, false, 68, 12, 58, 42, 60, 73),
            new Layout("incubator", new int[]{20, 20}, new int[]{26, 50}, 112, 16, 14, 48, true, 58, 12, 50, 44, 34, 73),
            new Layout("bio_generator", new int[]{24}, new int[]{38}, 92, 16, 14, 48, true, 58, 22, 28, 28, 34, 73)};

    static void drawSlotFrame(Tex t, int x, int y) {
        t.fill(x - 1, y - 1, 18, 18, GUI_FRAME);
        t.fill(x, y, 16, 16, GUI_SLOT);
        t.hline(x, y, 16, GUI_SLOT_SH);
        t.vline(x, y, 16, GUI_SLOT_SH);
        t.hline(x + 1, y + 15, 15, GUI_SLOT_HI);
        t.vline(x + 15, y + 1, 15, GUI_SLOT_HI);
    }

    static void drawBolt(Tex t, int x, int y) {
        int hi = 0xFFF6D06A, mid = 0xFFE0A93C, lo = 0xFFA87424;
        t.set(x + 2, y, hi);
        t.set(x + 3, y, hi);
        t.set(x + 1, y + 1, hi);
        t.set(x + 2, y + 1, mid);
        t.set(x, y + 2, hi);
        t.set(x + 1, y + 2, hi);
        t.set(x + 2, y + 2, hi);
        t.set(x + 3, y + 2, mid);
        t.set(x + 2, y + 3, mid);
        t.set(x + 2, y + 4, lo);
        t.set(x + 1, y + 4, mid);
        t.set(x + 1, y + 5, lo);
    }

    static void drawGuiPanel(Tex t) {
        t.fill(0, 0, 176, 166, GUI_PANEL);
        t.rect(0, 0, 176, 166, GUI_DARK);
        t.hline(1, 1, 174, GUI_EDGE_L);
        t.vline(1, 1, 164, GUI_EDGE_L);
        t.hline(1, 164, 174, GUI_EDGE_D);
        t.vline(174, 1, 164, GUI_EDGE_D);
        // title band
        t.hline(4, 15, 168, GUI_EDGE_D);
        t.hline(4, 16, 168, 0xFF333B45);
        // teal corner accents (title band)
        t.set(3, 3, GUI_ACCENT);
        t.set(4, 3, 0xFF2A8C9A);
        t.set(3, 4, 0xFF2A8C9A);
        t.set(172, 3, GUI_ACCENT);
        t.set(171, 3, 0xFF2A8C9A);
        t.set(172, 4, 0xFF2A8C9A);
        // energy icon (lightning bolt) in the title band
        drawBolt(t, 162, 5);
        t.set(159, 7, 0xFF2A8C9A);
        t.set(159, 9, 0xFF2A8C9A);
        t.set(159, 11, 0xFF2A8C9A);
    }

    static void drawGui(Tex t, Layout l) {
        drawGuiPanel(t);
        // status display strip (status text is drawn by the screen at statusX/statusY)
        int stripX = l.statusX() - 3;
        int stripW = 170 - stripX;
        t.fill(stripX, l.statusY() - 2, stripW, 11, 0xFF1A2027);
        t.hline(stripX, l.statusY() - 2, stripW, 0xFF0E1218);
        t.hline(stripX, l.statusY() + 8, stripW, 0xFF343D47);
        t.set(stripX, l.statusY() - 2, GUI_ACCENT);
        t.set(stripX, l.statusY() + 8, GUI_ACCENT);
        // energy bar frame
        t.fill(7, 15, 12, 56, GUI_FRAME);
        t.fill(9, 17, 8, 52, GUI_INSET);
        // progress bar
        if (l.barW() > 0) {
            t.fill(l.barX(), l.barY(), l.barW(), l.barH(), GUI_FRAME);
            t.fill(l.barX() + 2, l.barY() + 2, l.barW() - 4, l.barH() - 4, GUI_INSET);
        }
        // visual window
        if (l.winW() > 0) {
            t.fill(l.winX(), l.winY(), l.winW(), l.winH(), GUI_FRAME);
            t.fill(l.winX() + 2, l.winY() + 2, l.winW() - 4, l.winH() - 4, 0xFF10161C);
        }
        for (int i = 0; i < l.sx().length; i++) {
            drawSlotFrame(t, l.sx()[i], l.sy()[i]);
        }
        // player inventory + hotbar
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotFrame(t, 8 + col * 18, 84 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotFrame(t, 8 + col * 18, 142);
        }
        // subtle accent pixels
        t.set(171, 5, GUI_ACCENT);
        t.set(171, 6, 0xFF1E7F8C);
    }

    static Tex codexGui() {
        Tex t = new Tex(256, 220);
        t.fill(0, 0, 256, 220, GUI_PANEL);
        t.rect(0, 0, 256, 220, GUI_DARK);
        t.hline(1, 1, 254, GUI_EDGE_L);
        t.vline(1, 1, 218, GUI_EDGE_L);
        t.hline(1, 218, 254, GUI_EDGE_D);
        t.vline(254, 1, 218, GUI_EDGE_D);
        t.hline(4, 17, 248, GUI_EDGE_D);
        // left list panel
        t.fill(7, 35, 110, 162, GUI_FRAME);
        t.fill(9, 37, 106, 158, 0xFF1B2129);
        // right detail panel
        t.fill(121, 35, 129, 178, GUI_FRAME);
        t.fill(123, 37, 125, 174, 0xFF1E242C);
        // accent corners
        t.set(250, 5, GUI_ACCENT);
        t.set(250, 6, 0xFF1E7F8C);
        return t;
    }

    // ------------------------------------------------------------------ item textures
    static void helix(Tex t, int c1, int c2, int rung) {
        for (int i = 0; i < 12; i++) {
            double phase = i / 12.0 * Math.PI * 2.0;
            int xa = (int) Math.round(7.5 + 3.4 * Math.sin(phase));
            int xb = (int) Math.round(7.5 - 3.4 * Math.sin(phase));
            int y = 2 + i;
            t.set(xa, y, c1);
            t.set(xb, y, c2);
            if (i % 2 == 1 && rung != 0) {
                int lo = Math.min(xa, xb);
                int hi = Math.max(xa, xb);
                for (int x = lo + 1; x < hi; x++) {
                    t.set(x, y, rung);
                }
            }
        }
    }

    static void strand(Tex t, int c, int xoff) {
        for (int i = 0; i < 12; i++) {
            double phase = i / 12.0 * Math.PI * 2.0;
            int x = (int) Math.round(7.5 + xoff + 2.6 * Math.sin(phase));
            t.set(x, 2 + i, c);
        }
    }

    static void vial(Tex t, int fluid, int cap) {
        t.fill(5, 4, 6, 10, 0xFF9FB6C4);
        t.fill(6, 5, 4, 8, 0x33FFFFFF);
        t.fill(6, 9, 4, 4, fluid);
        t.hline(6, 9, 4, mix(fluid, WHITE, 0.45));
        t.fill(5, 2, 6, 2, cap);
        t.hline(5, 2, 6, mix(cap, WHITE, 0.35));
        t.set(6, 6, 0xCCFFFFFF);
        t.set(9, 7, 0x66FFFFFF);
        t.set(6, 12, mix(fluid, 0xFF000000, 0.3));
    }

    static void embryoCell(Tex t, int tint, boolean glow) {
        t.disc(8, 8, 3.6, 5.6, tint);
        t.disc(8, 8, 2.4, 4.4, mix(tint, WHITE, 0.35));
        t.disc(8, 8, 0, 2.3, mix(tint, 0xFF000000, 0.45));
        t.set(6, 6, mix(tint, WHITE, 0.7));
        t.set(7, 6, mix(tint, WHITE, 0.55));
        t.set(10, 10, mix(tint, 0xFF000000, 0.35));
        if (glow) {
            t.set(3, 8, GREEN_L);
            t.set(12, 7, GREEN_L);
            t.set(8, 2, CYAN_L);
            t.set(8, 13, CYAN_L);
        }
    }

    static void bottle(Tex t, int fluid, int cap) {
        t.fill(6, 1, 4, 3, cap);
        t.fill(5, 4, 6, 11, 0xFFB9C8D2);
        t.fill(6, 5, 4, 9, 0x33FFFFFF);
        t.fill(6, 8, 4, 6, fluid);
        t.hline(6, 8, 4, mix(fluid, WHITE, 0.5));
        t.set(6, 5, 0xCCFFFFFF);
        t.set(9, 10, mix(fluid, WHITE, 0.3));
    }

    static void enzyme(Tex t, int c1, int c2) {
        t.disc(8, 8, 0, 5.8, c1);
        t.disc(7, 7, 0, 3.0, mix(c1, WHITE, 0.3));
        t.set(6, 6, mix(c1, WHITE, 0.75));
        t.set(10, 10, c2);
        t.set(11, 9, c2);
        t.set(5, 9, c2);
        t.set(9, 4, c2);
    }

    static void paper(Tex t, int paper, int line, boolean check) {
        t.fill(4, 2, 8, 12, paper);
        t.rect(4, 2, 8, 12, mix(paper, 0xFF000000, 0.35));
        for (int y = 4; y <= 8; y += 2) {
            t.hline(5, y, 6, line);
        }
        if (check) {
            t.set(6, 10, GREEN);
            t.set(7, 11, GREEN);
            t.set(8, 10, GREEN);
            t.set(9, 9, GREEN);
        } else {
            t.hline(5, 10, 6, line);
            t.hline(5, 12, 4, line);
        }
    }

    static void saveItem(Path res, String name, Tex t) throws IOException {
        t.save(res.resolve("assets/genecore/textures/item/" + name + ".png"));
    }

    static void generateItems(Path res) throws IOException {
        // sample tube
        Tex tube = new Tex(16, 16);
        vial(tube, 0x00000000, STEEL_L);
        tube.fill(6, 9, 4, 4, 0x00000000);
        tube.fill(5, 4, 6, 10, 0x00000000);
        tube.set(5, 4, 0xFF9FB6C4);
        tube.set(10, 4, 0xFF9FB6C4);
        tube.vline(5, 4, 10, 0xFF9FB6C4);
        tube.vline(10, 4, 10, 0xFF9FB6C4);
        tube.hline(5, 13, 6, 0xFF9FB6C4);
        tube.set(6, 8, 0xCCFFFFFF);
        tube.fill(5, 2, 6, 2, STEEL_L);
        tube.hline(5, 2, 6, STEEL_HI);
        saveItem(res, "sample_tube", tube);
        // samples
        String[] ids = {"chicken", "cow", "sheep", "horse", "villager"};
        int[] cols = {0xFFF2E3A0, 0xFFC98A5A, 0xFFECECEC, 0xFF9C5B32, 0xFF8FCB7A};
        for (int i = 0; i < ids.length; i++) {
            Tex s = new Tex(16, 16);
            vial(s, cols[i], ids[i].equals("villager") ? GREEN : STEEL_L);
            saveItem(res, ids[i] + "_sample", s);
        }
        // dna / cdna / rna
        Tex dna = new Tex(16, 16);
        helix(dna, BLUE_L, CYAN, BLUE);
        saveItem(res, "dna", dna);
        Tex cdna = new Tex(16, 16);
        helix(cdna, GREEN_L, CYAN, GREEN);
        saveItem(res, "cdna", cdna);
        Tex rna = new Tex(16, 16);
        strand(rna, AMBER, 0);
        for (int i = 2; i <= 10; i += 3) {
            rna.set(7, i, mix(AMBER, WHITE, 0.4));
            rna.set(8, i + 1, AMBER_D);
        }
        saveItem(res, "rna", rna);
        // dna_fragment: helix with cut ends
        Tex frag = new Tex(16, 16);
        helix(frag, CYAN, BLUE_L, BLUE);
        frag.hline(2, 2, 12, 0x00000000);
        frag.hline(2, 13, 12, 0x00000000);
        for (int x = 0; x < 16; x++) {
            frag.set(x, 2, 0);
            frag.set(x, 13, 0);
        }
        frag.set(3, 5, STEEL_L);
        frag.set(12, 10, STEEL_L);
        saveItem(res, "dna_fragment", frag);
        // sequenced dna: fragment + gold check
        Tex seq = new Tex(16, 16);
        helix(seq, CYAN_L, BLUE_L, CYAN_D);
        for (int x = 0; x < 16; x++) {
            seq.set(x, 2, 0);
            seq.set(x, 13, 0);
        }
        seq.hline(4, 14, 8, 0xB0000000);
        seq.set(9, 11, AMBER);
        seq.set(10, 12, AMBER);
        seq.set(11, 11, AMBER);
        seq.set(12, 10, AMBER);
        seq.set(10, 13, WHITE);
        saveItem(res, "sequenced_dna", seq);
        // gene_vector: plasmid ring + insert
        Tex vec = new Tex(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double d = Math.hypot(x + 0.5 - 8, y + 0.5 - 8);
                if (d >= 4.3 && d < 6.0 && !(x >= 10 && y >= 7 && y <= 8)) {
                    vec.set(x, y, CYAN);
                    if (d < 4.9) vec.set(x, y, CYAN_L);
                }
            }
        }
        vec.fill(10, 7, 3, 2, AMBER);
        vec.set(11, 7, WHITE);
        vec.set(8, 2, GREEN_L);
        vec.set(8, 3, GREEN);
        vec.set(4, 6, GREEN);
        saveItem(res, "gene_vector", vec);
        // vector backbone: empty grey ring with gap
        Tex bb = new Tex(16, 16);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double d = Math.hypot(x + 0.5 - 8, y + 0.5 - 8);
                if (d >= 4.3 && d < 6.0 && !(x >= 10 && y >= 7 && y <= 8)) {
                    bb.set(x, y, STEEL);
                }
            }
        }
        bb.fill(10, 7, 3, 2, FRAME_DARK);
        bb.set(6, 3, STEEL_HI);
        saveItem(res, "vector_backbone", bb);
        // pcr_primer: short chevron primer
        Tex primer = new Tex(16, 16);
        for (int i = 0; i < 6; i++) {
            primer.set(4 + i, 5 + i, PURPLE);
            primer.set(4 + i, 11 - i, PURPLE);
            primer.set(5 + i, 5 + i, PURPLE_D);
            primer.set(5 + i, 11 - i, PURPLE_D);
        }
        primer.set(10, 5, PURPLE_D);
        primer.set(10, 11, PURPLE_D);
        primer.set(3, 8, 0xFFB79CFF);
        saveItem(res, "pcr_primer", primer);
        // polymerase (enzyme)
        Tex poly = new Tex(16, 16);
        enzyme(poly, AMBER, AMBER_D);
        poly.set(7, 5, WHITE);
        poly.set(9, 10, 0xFF7A4A12);
        saveItem(res, "polymerase", poly);
        // buffer
        Tex buf = new Tex(16, 16);
        bottle(buf, BLUE, STEEL_L);
        saveItem(res, "buffer", buf);
        // reverse transcriptase
        Tex rt = new Tex(16, 16);
        enzyme(rt, 0xFFB48CF2, PURPLE_D);
        strand(rt, AMBER, 0);
        rt.disc(8, 8, 0, 3.4, 0);
        rt.disc(8, 8, 2.2, 4.6, 0xFFB48CF2);
        rt.set(6, 5, 0xFFE4D6FF);
        rt.set(8, 8, PURPLE_D);
        saveItem(res, "reverse_transcriptase", rt);
        // dna ligase
        Tex lig = new Tex(16, 16);
        enzyme(lig, GREEN, GREEN_D);
        lig.set(6, 6, GREEN_L);
        lig.fill(8, 8, 2, 2, FRAME_DARK);
        lig.set(9, 9, STEEL_L);
        saveItem(res, "dna_ligase", lig);
        // protein
        Tex prot = new Tex(16, 16);
        prot.disc(6, 6, 0, 3.2, RED);
        prot.disc(10, 8, 0, 3.4, AMBER);
        prot.disc(7, 11, 0, 2.8, GREEN);
        prot.disc(11, 12, 0, 2.0, BLUE);
        prot.set(5, 5, 0xFFFF9A8A);
        prot.set(9, 7, 0xFFFFE0A8);
        prot.set(6, 10, GREEN_L);
        prot.set(10, 12, BLUE_L);
        saveItem(res, "protein", prot);
        // culture medium
        Tex cm = new Tex(16, 16);
        bottle(cm, GREEN, STEEL_L);
        cm.set(7, 9, GREEN_L);
        saveItem(res, "culture_medium", cm);
        // base embryos
        int[] embryoCols = {0xFFF2E3A0, 0xFFB9794A, 0xFFECECEC, 0xFF9C5B32, 0xFF8FCB7A};
        for (int i = 0; i < ids.length; i++) {
            Tex e = new Tex(16, 16);
            embryoCell(e, embryoCols[i], false);
            saveItem(res, ids[i] + "_embryo", e);
        }
        Tex ce = new Tex(16, 16);
        embryoCell(ce, 0xFFB48CF2, true);
        saveItem(res, "cultured_embryo", ce);
        // scan report
        Tex rep = new Tex(16, 16);
        paper(rep, 0xFFF2F0E6, STEEL_D, true);
        saveItem(res, "scan_report", rep);
        // sampler
        Tex sampler = new Tex(16, 16);
        sampler.vline(12, 2, 6, STEEL_L);
        sampler.vline(11, 2, 6, STEEL);
        sampler.fill(10, 8, 4, 3, FRAME_MID);
        sampler.fill(11, 11, 2, 3, 0xFF9FB6C4);
        sampler.set(11, 12, CYAN);
        sampler.set(8, 3, FRAME_HI);
        sampler.set(9, 4, FRAME_LIGHT);
        sampler.set(10, 5, FRAME_LIGHT);
        saveItem(res, "sampler", sampler);
        // portable scanner
        Tex scanner = new Tex(16, 16);
        scanner.fill(3, 4, 10, 9, FRAME_MID);
        scanner.rect(3, 4, 10, 9, INK);
        scanner.hline(4, 5, 8, FRAME_LIGHT);
        scanner.disc(8, 8, 0, 3.2, SCREEN_D);
        scanner.disc(8, 8, 0, 1.8, CYAN);
        scanner.set(7, 7, CYAN_L);
        scanner.set(5, 11, GREEN);
        scanner.set(10, 11, RED);
        scanAntenna(scanner);
        saveItem(res, "portable_scanner", scanner);
        // gene codex
        Tex codex = new Tex(16, 16);
        codex.fill(3, 2, 10, 12, 0xFF2E5B4A);
        codex.rect(3, 2, 10, 12, 0xFF17352B);
        codex.vline(4, 3, 10, 0xFF3E7A63);
        codex.hline(6, 3, 6, 0xFFD8C48A);
        codex.hline(6, 12, 6, 0xFFD8C48A);
        codex.vline(11, 3, 10, 0xFFD8C48A);
        double[] hx = new double[12];
        for (int i = 0; i < 8; i++) {
            double ph = i / 8.0 * Math.PI * 2;
            codex.set((int) Math.round(7.5 + 2.0 * Math.sin(ph)), 4 + i, CYAN_L);
            codex.set((int) Math.round(7.5 - 2.0 * Math.sin(ph)), 4 + i, GREEN_L);
        }
        saveItem(res, "gene_codex", codex);
    }

    static void scanAntenna(Tex t) {
        t.set(4, 3, FRAME_HI);
        t.set(4, 2, STEEL);
        t.set(5, 3, FRAME_HI);
    }

    // ------------------------------------------------------------------ entity overlays + logo
    static void generateOverlays(Path res) throws IOException {
        // feather coat overlay (semi-transparent feather pattern)
        Tex feather = new Tex(64, 64);
        Random r = new Random(1234);
        for (int i = 0; i < 150; i++) {
            int x = r.nextInt(64);
            int y = r.nextInt(64);
            boolean down = r.nextBoolean();
            int len = 3 + r.nextInt(3);
            int col = r.nextInt(3) == 0 ? 0x96FFF6E0 : (r.nextInt(2) == 0 ? 0x8FE8DCC0 : 0x7CD6C8AC);
            for (int k = 0; k < len; k++) {
                feather.set((x + k) % 64, (y + (down ? k : -k) + 64) % 64, col);
            }
            feather.set(x % 64, y % 64, 0xB8FFFFFF);
            feather.set((x + len - 1) % 64, (y + (down ? len - 1 : -(len - 1)) + 64) % 64, 0x88B8A888);
        }
        feather.save(res.resolve("assets/genecore/textures/entity/feather_overlay.png"));
        // bioluminescence glow overlay
        Tex glow = new Tex(64, 64);
        r = new Random(4321);
        for (int i = 0; i < 120; i++) {
            int x = r.nextInt(64);
            int y = r.nextInt(64);
            int col = r.nextBoolean() ? 0x784FE3C1 : 0x607FFFC8;
            glow.set(x, y, col);
            if (r.nextBoolean()) glow.set((x + 1) % 64, y, 0x504FE3C1);
            if (r.nextInt(4) == 0) glow.set(x, (y + 1) % 64, 0x405FF2D0);
        }
        glow.save(res.resolve("assets/genecore/textures/entity/glow_overlay.png"));
        // mod logo (32x32 art upscaled x4 -> 128x128)
        Tex logo = new Tex(32, 32);
        logo.disc(16, 16, 0, 16, FRAME_MID);
        logo.disc(16, 16, 12.5, 15.5, FRAME_DARK);
        logo.disc(16, 16, 11.0, 13.0, CYAN_D);
        logo.disc(16, 16, 0, 11.0, SCREEN_D);
        for (int i = 0; i < 24; i++) {
            double ph = i / 24.0 * Math.PI * 4.0;
            int xa = (int) Math.round(16 + 5.5 * Math.sin(ph));
            int xb = (int) Math.round(16 - 5.5 * Math.sin(ph));
            int y = 5 + i * 22 / 24;
            logo.fill(xa, y, 2, 1, GREEN_L);
            logo.fill(xb, y, 2, 1, CYAN_L);
            if (i % 3 == 1) {
                for (int x = Math.min(xa, xb) + 2; x < Math.max(xa, xb); x++) {
                    logo.set(x, y, GREEN_D);
                }
            }
        }
        logo.set(7, 5, WHITE);
        logo.set(24, 26, CYAN);
        logo.image(4).toString();
        Files.createDirectories(res.getParent());
        ImageIO.write(logo.image(4), "png", res.resolve("logo.png").toFile());
    }

    // ------------------------------------------------------------------ main
    public static void main(String[] args) throws Exception {
        Path res = Path.of(args[0]);
        Path previewDir = Path.of(args[1]);
        Files.createDirectories(res.resolve("assets/genecore/textures/block"));
        Files.createDirectories(res.resolve("assets/genecore/textures/gui"));

        List<MachineTex> machines = new ArrayList<>();
        machines.add(geneExtractor());
        machines.add(pcrCycler());
        machines.add(reverseTranscription());
        machines.add(electrophoresis());
        machines.add(vectorAssembly());
        machines.add(geneScanner());
        machines.add(embryoCulture());
        machines.add(incubator());
        machines.add(bioGenerator());

        for (MachineTex m : machines) {
            m.top().save(res.resolve("assets/genecore/textures/block/" + m.id() + "_top.png"));
            m.side().save(res.resolve("assets/genecore/textures/block/" + m.id() + "_side.png"));
            m.front().save(res.resolve("assets/genecore/textures/block/" + m.id() + "_front.png"));
            m.active().save(res.resolve("assets/genecore/textures/block/" + m.id() + "_front_active.png"));
            preview(m, previewDir.resolve(m.id() + ".png"));
            System.out.println("machine: " + m.id());
        }
        for (Layout l : LAYOUTS) {
            Tex gui = new Tex(176, 166);
            drawGui(gui, l);
            gui.save(res.resolve("assets/genecore/textures/gui/" + l.id() + ".png"));
        }
        codexGui().save(res.resolve("assets/genecore/textures/gui/codex.png"));
        generateItems(res);
        generateOverlays(res);
        System.out.println("TextureGen done: " + machines.size() + " machines, " + LAYOUTS.length + " GUIs");
    }
}
