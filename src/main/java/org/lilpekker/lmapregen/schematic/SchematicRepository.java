package org.lilpekker.lmapregen.schematic;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.lilpekker.lmapregen.nbt.NbtFormatException;
import org.lilpekker.lmapregen.nbt.NbtIO;
import org.lilpekker.lmapregen.nbt.NbtTag;
import org.lilpekker.lmapregen.util.AtomicFiles;
import org.lilpekker.lmapregen.util.SchematicNames;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SchematicRepository {

    private static final String YAML_HEADER = "";
    private static final long MIN_DECODED_LIMIT = 64L * 1024L * 1024L;
    private static final long MAX_DECODED_LIMIT = 512L * 1024L * 1024L;

    private final Plugin plugin;
    private final Logger logger;
    private final ExecutorService ioExecutor;
    private final Path dataFolder;
    private final Path schematicDirectory;
    private final Path metadataFile;
    private final Map<String, SchematicMetadata> cache = new ConcurrentHashMap<>();
    private final Object ioLock = new Object();

    public SchematicRepository(Plugin plugin, ExecutorService ioExecutor) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.ioExecutor = ioExecutor;
        this.dataFolder = plugin.getDataFolder().toPath();
        this.schematicDirectory = dataFolder.resolve("schematic");
        this.metadataFile = dataFolder.resolve("schematics.yml");
    }

    public void initialize() {
        try {
            Files.createDirectories(schematicDirectory);
        } catch (IOException exception) {
            throw new IllegalStateException("Schematic klasoru olusturulamadi: " + schematicDirectory, exception);
        }
        if (!Files.isRegularFile(metadataFile)) {
            try {
                plugin.saveResource("schematics.yml", false);
            } catch (IllegalArgumentException exception) {
                try {
                    Files.writeString(metadataFile, "schematics: {}\n", StandardCharsets.UTF_8);
                } catch (IOException ioException) {
                    throw new IllegalStateException("schematics.yml olusturulamadi.", ioException);
                }
            }
        }
        cleanupStaleFiles();

        YamlConfiguration yaml = new YamlConfiguration();
        boolean dirty = false;
        try {
            yaml.load(metadataFile.toFile());
        } catch (Exception exception) {
            Path corrupt = dataFolder.resolve("schematics.yml.corrupt-" + System.currentTimeMillis());
            try {
                Files.move(metadataFile, corrupt);
                logger.log(Level.SEVERE, "schematics.yml okunamadi; bozuk dosya " + corrupt.getFileName()
                        + " olarak saklandi. Metadata bos kabul ediliyor.", exception);
                dirty = true;
            } catch (IOException moveException) {
                logger.log(Level.SEVERE, "schematics.yml okunamadi ve yedeklenemedi.", exception);
            }
            yaml = new YamlConfiguration();
        }

        ConfigurationSection root = yaml.getConfigurationSection("schematics");
        if (root != null) {
            for (String key : root.getKeys(false)) {
                Optional<String> normalized = SchematicNames.normalize(key);
                if (normalized.isEmpty()) {
                    logger.warning("schematics.yml icinde gecersiz schematic adi bulundu ve atlandi: " + key);
                    dirty = true;
                    continue;
                }
                String name = normalized.get();
                if (cache.containsKey(name)) {
                    logger.warning("schematics.yml icinde yinelenen schematic kaydi atlandi: " + key);
                    dirty = true;
                    continue;
                }
                ConfigurationSection section = root.getConfigurationSection(key);
                if (section == null) {
                    logger.warning("schematics.yml kaydi bozuk, atlandi: " + key);
                    dirty = true;
                    continue;
                }
                try {
                    SchematicMetadata metadata = readMetadata(section, name);
                    Path schematicFile = schematicPath(name);
                    if (!Files.isRegularFile(schematicFile)) {
                        logger.warning("Schematic dosyasi bulunamadi, kayit atlandi: " + name + ".schem");
                        dirty = true;
                        continue;
                    }
                    cache.put(name, metadata.withFileSize(Files.size(schematicFile)));
                } catch (IllegalArgumentException | IOException exception) {
                    logger.warning("Schematic kaydi gecersiz, atlandi (" + key + "): " + exception.getMessage());
                    dirty = true;
                }
            }
        }
        if (dirty) {
            submitMetadataCleanup();
        }
    }

    public boolean exists(String normalizedName) {
        return cache.containsKey(normalizedName);
    }

    public SchematicMetadata get(String normalizedName) {
        return cache.get(normalizedName);
    }

    public List<SchematicMetadata> list() {
        List<SchematicMetadata> result = new ArrayList<>(cache.values());
        result.sort(Comparator.comparing(SchematicMetadata::name));
        return List.copyOf(result);
    }

    public Path schematicPath(String normalizedName) {
        if (!SchematicNames.isValid(normalizedName)) {
            throw new IllegalArgumentException("Gecersiz schematic adi: " + normalizedName);
        }
        Path base = schematicDirectory.toAbsolutePath().normalize();
        Path resolved = base.resolve(normalizedName + ".schem").normalize();
        if (!resolved.startsWith(base) || !resolved.getFileName().toString().equals(normalizedName + ".schem")) {
            throw new IllegalArgumentException("Schematic yolu plugin klasoru disina cikamaz.");
        }
        return resolved;
    }

    public CompletableFuture<SchematicMetadata> createAsync(SchematicData data, SchematicMetadata baseMetadata) {
        CompletableFuture<SchematicMetadata> future = new CompletableFuture<>();
        try {
            ioExecutor.execute(() -> {
                try {
                    future.complete(createBlocking(data, baseMetadata));
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    public CompletableFuture<DeleteResult> deleteAsync(String normalizedName) {
        CompletableFuture<DeleteResult> future = new CompletableFuture<>();
        try {
            ioExecutor.execute(() -> {
                try {
                    future.complete(deleteBlocking(normalizedName));
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    public CompletableFuture<LoadedSchematic> loadAsync(String normalizedName, long maxCompressedBytes, int maxBlocks) {
        CompletableFuture<LoadedSchematic> future = new CompletableFuture<>();
        try {
            ioExecutor.execute(() -> {
                try {
                    future.complete(loadBlocking(normalizedName, maxCompressedBytes, maxBlocks));
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RejectedExecutionException exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    private SchematicMetadata createBlocking(SchematicData data, SchematicMetadata baseMetadata) throws IOException {
        String name = baseMetadata.name();
        String transactionId = UUID.randomUUID().toString();
        Path finalFile = schematicPath(name);
        Path temporaryFile = schematicDirectory.resolve("." + name + "-" + transactionId + ".schem.tmp");
        Path schematicBackup = schematicDirectory.resolve("." + name + "-" + transactionId + ".schem.bak");
        Path temporaryYaml = dataFolder.resolve(".schematics-" + transactionId + ".yml.tmp");
        Path yamlBackup = dataFolder.resolve(".schematics-" + transactionId + ".yml.bak");

        boolean finalExisted = Files.exists(finalFile);
        boolean schematicReplaced = false;
        boolean schematicBackupReady = false;
        boolean yamlBackupReady = false;
        boolean success = false;
        try {
            NbtIO.writeGzip(temporaryFile, SchematicFormat.toNbt(data));
            long actualSize = Files.size(temporaryFile);
            SchematicMetadata metadata = baseMetadata.withFileSize(actualSize);

            if (finalExisted) {
                AtomicFiles.copyReplace(finalFile, schematicBackup);
                schematicBackupReady = true;
            }
            AtomicFiles.replace(temporaryFile, finalFile);
            schematicReplaced = true;

            Map<String, SchematicMetadata> snapshot;
            synchronized (ioLock) {
                snapshot = new LinkedHashMap<>(cache);
                snapshot.put(name, metadata);
            }
            writeYamlTemporary(temporaryYaml, snapshot);
            if (Files.isRegularFile(metadataFile)) {
                AtomicFiles.copyReplace(metadataFile, yamlBackup);
                yamlBackupReady = true;
            }
            AtomicFiles.replace(temporaryYaml, metadataFile);

            synchronized (ioLock) {
                cache.put(name, metadata);
            }
            success = true;
            return metadata;
        } finally {
            boolean schematicSafeToClean = true;
            boolean yamlSafeToClean = true;
            if (!success) {
                if (schematicReplaced) {
                    try {
                        if (schematicBackupReady) {
                            AtomicFiles.copyReplace(schematicBackup, finalFile);
                        } else {
                            Files.deleteIfExists(finalFile);
                        }
                    } catch (IOException rollbackError) {
                        schematicSafeToClean = false;
                        logger.log(Level.SEVERE, "Schematic geri alma basarisiz: " + finalFile.getFileName()
                                + " (yedek: " + schematicBackup.getFileName() + ")", rollbackError);
                    }
                }
                if (yamlBackupReady) {
                    try {
                        AtomicFiles.copyReplace(yamlBackup, metadataFile);
                    } catch (IOException rollbackError) {
                        yamlSafeToClean = false;
                        logger.log(Level.SEVERE, "schematics.yml geri alma basarisiz (yedek: "
                                + yamlBackup.getFileName() + ")", rollbackError);
                    }
                }
            }
            deleteQuietly(temporaryFile);
            deleteQuietly(temporaryYaml);
            if (schematicSafeToClean) {
                deleteQuietly(schematicBackup);
            }
            if (yamlSafeToClean) {
                deleteQuietly(yamlBackup);
            }
        }
    }

    private DeleteResult deleteBlocking(String name) throws IOException {
        SchematicMetadata metadata = cache.get(name);
        if (metadata == null) {
            return new DeleteResult(false, false);
        }
        String transactionId = UUID.randomUUID().toString();
        Path finalFile = schematicPath(name);
        Path schematicBackup = schematicDirectory.resolve("." + name + "-" + transactionId + ".schem.bak");
        Path temporaryYaml = dataFolder.resolve(".schematics-" + transactionId + ".yml.tmp");
        Path yamlBackup = dataFolder.resolve(".schematics-" + transactionId + ".yml.bak");

        boolean fileExisted = Files.isRegularFile(finalFile);
        boolean fileMovedToBackup = false;
        boolean yamlBackupReady = false;
        boolean metadataReplaced = false;
        boolean success = false;
        try {
            if (fileExisted) {
                AtomicFiles.replace(finalFile, schematicBackup);
                fileMovedToBackup = true;
            }

            Map<String, SchematicMetadata> snapshot;
            synchronized (ioLock) {
                snapshot = new LinkedHashMap<>(cache);
                snapshot.remove(name);
            }
            writeYamlTemporary(temporaryYaml, snapshot);
            if (Files.isRegularFile(metadataFile)) {
                AtomicFiles.copyReplace(metadataFile, yamlBackup);
                yamlBackupReady = true;
            }
            AtomicFiles.replace(temporaryYaml, metadataFile);
            metadataReplaced = true;

            synchronized (ioLock) {
                cache.remove(name);
            }
            success = true;
            return new DeleteResult(true, fileExisted);
        } finally {
            boolean schematicSafeToClean = true;
            boolean yamlSafeToClean = true;
            if (!success) {
                if (fileMovedToBackup) {
                    try {
                        AtomicFiles.replace(schematicBackup, finalFile);
                    } catch (IOException rollbackError) {
                        schematicSafeToClean = false;
                        logger.log(Level.SEVERE, "Silme geri alma basarisiz; yedek korunuyor: "
                                + schematicBackup.getFileName(), rollbackError);
                    }
                }
                if (metadataReplaced) {
                    if (yamlBackupReady) {
                        try {
                            AtomicFiles.copyReplace(yamlBackup, metadataFile);
                        } catch (IOException rollbackError) {
                            yamlSafeToClean = false;
                            logger.log(Level.SEVERE, "schematics.yml silme geri alma basarisiz (yedek: "
                                    + yamlBackup.getFileName() + ")", rollbackError);
                        }
                    } else {
                        try {
                            Files.deleteIfExists(metadataFile);
                        } catch (IOException rollbackError) {
                            logger.log(Level.SEVERE, "schematics.yml silme geri alma basarisiz.", rollbackError);
                        }
                    }
                }
            }
            deleteQuietly(temporaryYaml);
            if (schematicSafeToClean) {
                deleteQuietly(schematicBackup);
            }
            if (yamlSafeToClean) {
                deleteQuietly(yamlBackup);
            }
        }
    }

    private LoadedSchematic loadBlocking(String name, long maxCompressedBytes, int maxBlocks) throws IOException {
        SchematicMetadata metadata = cache.get(name);
        if (metadata == null) {
            throw new NoSuchFileException(name + " adli kayitli bir schematic yok.");
        }
        if (!metadata.hasConsistentGeometry()) {
            throw new NbtFormatException("Schematic metadata kaydi tutarsiz: " + name);
        }
        Path file = schematicPath(name);
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(name + ".schem dosyasi bulunamadi.");
        }
        long decodedLimit = Math.min(MAX_DECODED_LIMIT,
                Math.max(MIN_DECODED_LIMIT, maxCompressedBytes * 32L));
        NbtTag.CompoundTag root = NbtIO.readGzip(file, maxCompressedBytes, decodedLimit);
        SchematicData data = SchematicFormat.fromNbt(root, maxBlocks);
        if (data.width() != metadata.width() || data.height() != metadata.height()
                || data.length() != metadata.length()) {
            throw new NbtFormatException("Schematic dosyasi ile schematics.yml boyutlari uyusmuyor.");
        }
        return new LoadedSchematic(metadata.withFileSize(Files.size(file)), data);
    }

    private SchematicMetadata readMetadata(ConfigurationSection section, String name) {
        String world = section.getString("world");
        if (world == null || world.isBlank()) {
            throw new IllegalArgumentException("world alani eksik.");
        }
        Integer minX = readInt(section, "pos1.x");
        Integer minY = readInt(section, "pos1.y");
        Integer minZ = readInt(section, "pos1.z");
        Integer maxX = readInt(section, "pos2.x");
        Integer maxY = readInt(section, "pos2.y");
        Integer maxZ = readInt(section, "pos2.z");
        Integer width = readInt(section, "size.x");
        Integer height = readInt(section, "size.y");
        Integer length = readInt(section, "size.z");
        if (minX == null || minY == null || minZ == null || maxX == null || maxY == null || maxZ == null
                || width == null || height == null || length == null) {
            throw new IllegalArgumentException("konum veya boyut alanlari eksik.");
        }
        SchematicMetadata metadata = new SchematicMetadata(name, world, minX, minY, minZ, maxX, maxY, maxZ,
                width, height, length, 0L, section.getLong("created-at", 0L),
                section.getString("author", ""));
        if (!metadata.hasConsistentGeometry()) {
            throw new IllegalArgumentException("konum ve boyut degerleri birbiriyle uyusmuyor.");
        }
        return metadata;
    }

    private static Integer readInt(ConfigurationSection section, String path) {
        if (!section.contains(path)) {
            return null;
        }
        Object raw = section.get(path);
        if (!(raw instanceof Number number)) {
            return null;
        }
        long value = number.longValue();
        if (number.doubleValue() != value || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            return null;
        }
        return (int) value;
    }

    private void writeYamlTemporary(Path target, Map<String, SchematicMetadata> snapshot) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        List<SchematicMetadata> sorted = new ArrayList<>(snapshot.values());
        sorted.sort(Comparator.comparing(SchematicMetadata::name));
        for (SchematicMetadata metadata : sorted) {
            String base = "schematics." + metadata.name() + ".";
            yaml.set(base + "world", metadata.world());
            yaml.set(base + "pos1.x", metadata.minX());
            yaml.set(base + "pos1.y", metadata.minY());
            yaml.set(base + "pos1.z", metadata.minZ());
            yaml.set(base + "pos2.x", metadata.maxX());
            yaml.set(base + "pos2.y", metadata.maxY());
            yaml.set(base + "pos2.z", metadata.maxZ());
            yaml.set(base + "size.x", metadata.width());
            yaml.set(base + "size.y", metadata.height());
            yaml.set(base + "size.z", metadata.length());
            yaml.set(base + "total-blocks", metadata.totalBlocks());
            yaml.set(base + "file-size", metadata.fileSize());
            yaml.set(base + "created-at", metadata.createdAtEpochMillis());
            yaml.set(base + "author", metadata.author());
        }
        if (snapshot.isEmpty()) {
            yaml.set("schematics", new LinkedHashMap<String, Object>());
        }
        Files.writeString(target, YAML_HEADER + yaml.saveToString(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
    }

    private void submitMetadataCleanup() {
        try {
            ioExecutor.execute(() -> {
                try {
                    synchronized (ioLock) {
                        Path temp = dataFolder.resolve(".schematics-cleanup-" + UUID.randomUUID() + ".yml.tmp");
                        writeYamlTemporary(temp, new LinkedHashMap<>(cache));
                        AtomicFiles.replace(temp, metadataFile);
                    }
                } catch (IOException exception) {
                    logger.log(Level.WARNING, "schematics.yml temizlenirken hata olustu.", exception);
                }
            });
        } catch (RejectedExecutionException ignored) {
        }
    }

    private void cleanupStaleFiles() {
        deleteStaleTemporaryFiles(schematicDirectory);
        deleteStaleTemporaryFiles(dataFolder);
    }

    private void deleteStaleTemporaryFiles(Path directory) {
        try (var stream = Files.list(directory)) {
            stream.filter(Files::isRegularFile).forEach(path -> {
                String fileName = path.getFileName().toString();
                if (fileName.startsWith(".") && (fileName.endsWith(".tmp") || fileName.endsWith(".bak"))) {
                    deleteQuietly(path);
                }
            });
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Gecici dosyalar temizlenemedi: " + directory, exception);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Gecici dosya silinemedi: " + path.getFileName(), exception);
        }
    }

    public record DeleteResult(boolean removed, boolean fileExisted) {
    }
}
