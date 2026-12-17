package com.yugglord.world;

import java.io.*;
import java.nio.file.*;

public final class GameSave {
    private GameSave() {}

    public static void write(Game game, Path file) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName()+".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            out.writeObject(game);
        }
        try {
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static Game read(Path file) throws IOException {
        try (ObjectInputStream in = new ObjectInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "maxdepth=24;maxrefs=100000;maxarray=1000000;maxbytes=67108864;com.yugglord.world.*;java.util.Random;!*"));
            if (in.readObject() instanceof Game game) return game;
            throw new IOException("Geçersiz kayıt");
        } catch (ClassNotFoundException ex) {
            throw new IOException(ex);
        }
    }
}
