import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

/** Writes the GameTest platform structure (9x7x9, stone floor at y=0, air above) as gzip NBT. */
public class TestStructureGen {
    static DataOutputStream out;

    static void intTag(String name, int value) throws IOException {
        out.writeByte(3);
        out.writeUTF(name);
        out.writeInt(value);
    }

    public static void main(String[] args) throws Exception {
        Path target = Path.of(args[0]);
        Files.createDirectories(target.getParent());
        int sx = 9, sy = 7, sz = 9;
        try (DataOutputStream o = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(target)))) {
            out = o;
            o.writeByte(10);
            o.writeUTF("");
            intTag("DataVersion", 3955);
            // size
            o.writeByte(9);
            o.writeUTF("size");
            o.writeByte(3);
            o.writeInt(3);
            o.writeInt(sx);
            o.writeInt(sy);
            o.writeInt(sz);
            // palette: air + stone
            o.writeByte(9);
            o.writeUTF("palette");
            o.writeByte(10);
            o.writeInt(2);
            o.writeByte(8);
            o.writeUTF("Name");
            o.writeUTF("minecraft:air");
            o.writeByte(0);
            o.writeByte(8);
            o.writeUTF("Name");
            o.writeUTF("minecraft:stone");
            o.writeByte(0);
            // blocks: stone floor at y=0
            o.writeByte(9);
            o.writeUTF("blocks");
            o.writeByte(10);
            o.writeInt(sx * sz);
            for (int x = 0; x < sx; x++) {
                for (int z = 0; z < sz; z++) {
                    o.writeByte(9);
                    o.writeUTF("pos");
                    o.writeByte(3);
                    o.writeInt(3);
                    o.writeInt(x);
                    o.writeInt(0);
                    o.writeInt(z);
                    intTag("state", 1);
                    o.writeByte(0);
                }
            }
            // entities
            o.writeByte(9);
            o.writeUTF("entities");
            o.writeByte(10);
            o.writeInt(0);
            o.writeByte(0);
        }
        System.out.println("structure written: " + target + " (" + Files.size(target) + " bytes)");
    }
}
