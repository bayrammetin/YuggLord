package com.yugglord.world;

import java.io.*;
import java.nio.file.*;

public final class GameSave {
    public static final int FORMAT_VERSION_LEGACY = 1;
    public static final int CURRENT_FORMAT_VERSION = 2;
    private static final byte[] MAGIC = {'Y', 'U', 'G', 'G'};
    private static final String OBJECT_FILTER =
            "maxdepth=24;maxrefs=100000;maxarray=1000000;maxbytes=67108864;com.yugglord.world.*;java.util.Random;java.lang.String;!*";

    private GameSave() {}

    public static void write(Game game, Path file) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (BufferedOutputStream bos = new BufferedOutputStream(Files.newOutputStream(tmp));
             DataOutputStream header = new DataOutputStream(bos)) {
            header.write(MAGIC);
            header.writeInt(CURRENT_FORMAT_VERSION);
            header.flush();
            try (ObjectOutputStream out = new ObjectOutputStream(bos)) {
                out.writeObject(game);
            }
        }
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static int readFormatVersion(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] head = new byte[8];
            int n = in.readNBytes(head, 0, 8);
            if (n >= 8 && isMagic(head)) {
                return ((head[4] & 0xFF) << 24)
                        | ((head[5] & 0xFF) << 16)
                        | ((head[6] & 0xFF) << 8)
                        | (head[7] & 0xFF);
            }
            if (n >= 2 && (head[0] & 0xFF) == 0xAC && (head[1] & 0xFF) == 0xED) {
                return FORMAT_VERSION_LEGACY;
            }
            throw new IOException("Geçersiz kayıt dosyası biçimi");
        }
    }

    public static Game read(Path file) throws IOException {
        try (BufferedInputStream bis = new BufferedInputStream(Files.newInputStream(file))) {
            bis.mark(8);
            byte[] head = new byte[4];
            int n = bis.readNBytes(head, 0, 4);
            int version;
            if (n == 4 && isMagic(head)) {
                byte[] verBytes = new byte[4];
                if (bis.readNBytes(verBytes, 0, 4) != 4) {
                    throw new IOException("Geçersiz kayıt dosyası biçimi");
                }
                version = ((verBytes[0] & 0xFF) << 24)
                        | ((verBytes[1] & 0xFF) << 16)
                        | ((verBytes[2] & 0xFF) << 8)
                        | (verBytes[3] & 0xFF);
                if (version < FORMAT_VERSION_LEGACY || version > CURRENT_FORMAT_VERSION) {
                    throw new IOException("Desteklenmeyen kayıt sürümü: v" + version);
                }
            } else if (n >= 2 && (head[0] & 0xFF) == 0xAC && (head[1] & 0xFF) == 0xED) {
                bis.reset();
                version = FORMAT_VERSION_LEGACY;
            } else {
                throw new IOException("Geçersiz kayıt dosyası biçimi");
            }
            try (ObjectInputStream in = new ObjectInputStream(bis)) {
                in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(OBJECT_FILTER));
                if (in.readObject() instanceof Game game) {
                    game.migrateAfterLoad(version);
                    return game;
                }
                throw new IOException("Geçersiz kayıt");
            }
        } catch (ClassNotFoundException ex) {
            throw new IOException(ex);
        }
    }

    private static boolean isMagic(byte[] b) {
        return b[0] == MAGIC[0] && b[1] == MAGIC[1] && b[2] == MAGIC[2] && b[3] == MAGIC[3];
    }
}
