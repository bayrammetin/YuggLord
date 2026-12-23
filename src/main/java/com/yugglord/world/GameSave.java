package com.yugglord.world;

import java.io.*;
import java.nio.file.*;

/**
 * Tek koloninin dosyaya yazılması ve okunması.
 * Biçim v3: "YUGG" + sürüm (int) + CRC32 (long) + Java serileştirme verisi. v2'de CRC yoktur; v1 başlıksızdır.
 */
public final class GameSave {
    public static final int FORMAT_VERSION_LEGACY = 1;
    static final int FORMAT_VERSION_CHECKSUM = 3;
    public static final int CURRENT_FORMAT_VERSION = 3;
    private static final byte[] MAGIC = {'Y', 'U', 'G', 'G'};
    private static final long MAX_FILE_BYTES = 67108864L;
    private static final String OBJECT_FILTER =
            "maxdepth=24;maxrefs=100000;maxarray=1000000;maxbytes=67108864;com.yugglord.world.*;java.util.Random;java.lang.String;!*";

    private GameSave() {}

    public static void write(Game game, Path file) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream(1 << 18);
        try (ObjectOutputStream out = new ObjectOutputStream(body)) {
            out.writeObject(game);
        }
        byte[] payload = body.toByteArray();
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            out.write(MAGIC);
            out.writeInt(CURRENT_FORMAT_VERSION);
            out.writeLong(checksum(payload));
            out.write(payload);
        }
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static int readFormatVersion(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            return readVersion(in);
        }
    }

    /** Okunamayan veya bozuk her dosya için IOException fırlatır; çağıran başka hata türü beklemek zorunda değildir. */
    public static Game read(Path file) throws IOException {
        if (Files.size(file) > MAX_FILE_BYTES) throw new IOException("Kayıt dosyası çok büyük");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(file)))) {
            int version = readVersion(in);
            if (version < FORMAT_VERSION_LEGACY || version > CURRENT_FORMAT_VERSION) {
                throw new IOException("Desteklenmeyen kayıt sürümü: v" + version);
            }
            long expected = version >= FORMAT_VERSION_CHECKSUM ? in.readLong() : 0L;
            byte[] payload = in.readAllBytes();
            if (version >= FORMAT_VERSION_CHECKSUM && checksum(payload) != expected) {
                throw new IOException("Kayıt dosyası bozuk");
            }
            try (ObjectInputStream objects = new ObjectInputStream(new ByteArrayInputStream(payload))) {
                objects.setObjectInputFilter(ObjectInputFilter.Config.createFilter(OBJECT_FILTER));
                if (objects.readObject() instanceof Game game) {
                    game.migrateAfterLoad(version);
                    return game;
                }
                throw new IOException("Geçersiz kayıt");
            }
        } catch (ClassNotFoundException | RuntimeException ex) {
            throw new IOException("Kayıt dosyası bozuk", ex);
        }
    }

    /** Sürümü okur; başlıksız v1 dosyasında akışı başa sarar. */
    private static int readVersion(DataInputStream in) throws IOException {
        in.mark(8);
        byte[] head = in.readNBytes(4);
        if (java.util.Arrays.equals(head, MAGIC)) return in.readInt();
        if (head.length >= 2 && (head[0] & 0xFF) == 0xAC && (head[1] & 0xFF) == 0xED) {
            in.reset();
            return FORMAT_VERSION_LEGACY;
        }
        throw new IOException("Geçersiz kayıt dosyası biçimi");
    }

    private static long checksum(byte[] data) {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(data);
        return crc.getValue();
    }
}
