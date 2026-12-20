package org.lilpekker.lmapregen.nbt;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class NbtIO {

    private NbtIO() {
    }

    public static NbtTag.CompoundTag readGzip(Path path, long maxCompressedBytes, long maxDecodedBytes)
            throws IOException {
        long fileSize = Files.size(path);
        if (fileSize > maxCompressedBytes) {
            throw new NbtFormatException("Schematic dosyasi izin verilen boyut sinirini asiyor ("
                    + fileSize + " > " + maxCompressedBytes + " bayt).");
        }
        try (InputStream file = Files.newInputStream(path);
             GZIPInputStream gzip = new GZIPInputStream(new BufferedInputStream(file), 8192);
             InputStream limited = new LimitedInputStream(gzip, maxDecodedBytes);
             DataInputStream input = new DataInputStream(limited)) {
            return NbtReader.readRoot(input);
        } catch (NbtFormatException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new NbtFormatException("Schematic dosyasi okunamadi veya bozuk: " + exception.getMessage(), exception);
        }
    }

    public static void writeGzip(Path path, NbtTag.CompoundTag root) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(
                new GZIPOutputStream(Files.newOutputStream(path,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE),
                        8192)))) {
            NbtWriter.writeRoot(output, root);
        }
    }

    private static final class LimitedInputStream extends FilterInputStream {

        private final long limit;
        private long count;

        private LimitedInputStream(InputStream input, long limit) {
            super(input);
            this.limit = limit;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) {
                add(1);
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) {
                add(read);
            }
            return read;
        }

        private void add(int amount) throws IOException {
            count += amount;
            if (count > limit) {
                throw new NbtFormatException("Acilmis NBT verisi izin verilen boyut sinirini asiyor.");
            }
        }
    }
}
