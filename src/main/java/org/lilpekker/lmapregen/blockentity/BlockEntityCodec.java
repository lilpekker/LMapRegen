package org.lilpekker.lmapregen.blockentity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.block.Banner;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrewingStand;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.Furnace;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Lectern;
import org.bukkit.block.Sign;
import org.bukkit.block.Skull;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


public final class BlockEntityCodec {

    private static final int FORMAT_VERSION = 1;
    private static final int SECTION_COUNT = 9;

    private static final int INVENTORY = 0;
    private static final int SIGN = 1;
    private static final int BANNER = 2;
    private static final int SPAWNER = 3;
    private static final int JUKEBOX = 4;
    private static final int LECTERN_PAGE = 5;
    private static final int FURNACE_STATE = 6;
    private static final int BREWING_STATE = 7;
    private static final int SKULL = 8;

    private BlockEntityCodec() {
    }

    public record Captured(String id, byte[] data) {
    }

    @FunctionalInterface
    private interface SectionWriter {
        void write(DataOutputStream output) throws IOException;
    }

    public static Captured capture(BlockState state) throws IOException {
        byte[][] sections = new byte[SECTION_COUNT][];
        int flags = 0;

        if (state instanceof InventoryHolder holder) {
            Inventory inventory = holder.getInventory();
            if (inventory != null) {
                sections[INVENTORY] = section(output -> writeItems(output, inventory.getContents()));
                flags |= 1 << INVENTORY;
            }
        }
        if (state instanceof Sign sign) {
            sections[SIGN] = section(output -> writeSign(output, sign));
            flags |= 1 << SIGN;
        }
        if (state instanceof Banner banner) {
            sections[BANNER] = section(output -> writeBanner(output, banner));
            flags |= 1 << BANNER;
        }
        if (state instanceof CreatureSpawner spawner) {
            sections[SPAWNER] = section(output -> writeSpawner(output, spawner));
            flags |= 1 << SPAWNER;
        }
        if (state instanceof Jukebox jukebox) {
            sections[JUKEBOX] = section(output -> writeItems(output, new ItemStack[]{jukebox.getRecord()}));
            flags |= 1 << JUKEBOX;
        }
        if (state instanceof Lectern lectern) {
            sections[LECTERN_PAGE] = section(output -> output.writeInt(lectern.getPage()));
            flags |= 1 << LECTERN_PAGE;
        }
        if (state instanceof Furnace furnace) {
            sections[FURNACE_STATE] = section(output -> {
                output.writeShort(furnace.getBurnTime());
                output.writeShort(furnace.getCookTime());
                output.writeInt(furnace.getCookTimeTotal());
            });
            flags |= 1 << FURNACE_STATE;
        }
        if (state instanceof BrewingStand brewingStand) {
            sections[BREWING_STATE] = section(output -> {
                output.writeInt(brewingStand.getBrewingTime());
                output.writeInt(brewingStand.getFuelLevel());
            });
            flags |= 1 << BREWING_STATE;
        }
        if (state instanceof Skull skull) {
            PlayerProfile profile = skull.getOwnerProfile();
            if (profile != null) {
                sections[SKULL] = section(output -> writeSkull(output, profile));
                flags |= 1 << SKULL;
            }
        }

        if (flags == 0) {
            return null;
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(buffer)) {
            output.writeByte(FORMAT_VERSION);
            output.writeInt(flags);
            for (int i = 0; i < SECTION_COUNT; i++) {
                if (sections[i] != null) {
                    output.writeInt(sections[i].length);
                    output.write(sections[i]);
                }
            }
        }
        return new Captured(blockEntityId(state.getType()), buffer.toByteArray());
    }


    @SuppressWarnings("deprecation")
    public static boolean apply(BlockState state, byte[] payload) throws IOException {
        if (payload == null || payload.length == 0) {
            return false;
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            int version = input.readUnsignedByte();
            if (version != FORMAT_VERSION) {
                throw new IOException("Desteklenmeyen block entity veri surumu: " + version);
            }
            int flags = input.readInt();
            byte[][] sections = new byte[SECTION_COUNT][];
            for (int i = 0; i < SECTION_COUNT; i++) {
                if ((flags & (1 << i)) != 0) {
                    int length = input.readInt();
                    if (length < 0 || length > 64 * 1024 * 1024) {
                        throw new IOException("Gecersiz block entity veri uzunlugu: " + length);
                    }
                    byte[] data = input.readNBytes(length);
                    if (data.length != length) {
                        throw new IOException("Block entity verisi kesilmis.");
                    }
                    sections[i] = data;
                }
            }

            boolean applied = false;
            if (sections[INVENTORY] != null && state instanceof InventoryHolder holder) {
                Inventory inventory = holder.getInventory();
                if (inventory != null) {
                    applyItems(inventory, readItems(sections[INVENTORY]));
                    applied = true;
                }
            }
            if (sections[SIGN] != null && state instanceof Sign sign) {
                applySign(sign, sections[SIGN]);
                applied = true;
            }
            if (sections[BANNER] != null && state instanceof Banner banner) {
                applyBanner(banner, sections[BANNER]);
                applied = true;
            }
            if (sections[SPAWNER] != null && state instanceof CreatureSpawner spawner) {
                applySpawner(spawner, sections[SPAWNER]);
                applied = true;
            }
            if (sections[JUKEBOX] != null && state instanceof Jukebox jukebox) {
                ItemStack[] items = readItems(sections[JUKEBOX]);
                ItemStack record = items.length == 0 ? null : items[0];
                if (record == null || record.getType().isAir()) {
                    jukebox.setRecord(null);
                } else {
                    jukebox.setRecord(record);
                }
                applied = true;
            }
            if (sections[LECTERN_PAGE] != null && state instanceof Lectern lectern) {
                try (DataInputStream section = new DataInputStream(new ByteArrayInputStream(sections[LECTERN_PAGE]))) {
                    lectern.setPage(Math.max(0, section.readInt()));
                }
                applied = true;
            }
            if (sections[FURNACE_STATE] != null && state instanceof Furnace furnace) {
                try (DataInputStream section = new DataInputStream(new ByteArrayInputStream(sections[FURNACE_STATE]))) {
                    furnace.setBurnTime(section.readShort());
                    furnace.setCookTime(section.readShort());
                    furnace.setCookTimeTotal(section.readInt());
                }
                applied = true;
            }
            if (sections[BREWING_STATE] != null && state instanceof BrewingStand brewingStand) {
                try (DataInputStream section = new DataInputStream(new ByteArrayInputStream(sections[BREWING_STATE]))) {
                    brewingStand.setBrewingTime(section.readInt());
                    brewingStand.setFuelLevel(section.readInt());
                }
                applied = true;
            }
            if (sections[SKULL] != null && state instanceof Skull skull) {
                applySkull(skull, sections[SKULL]);
                applied = true;
            }
            return applied;
        }
    }

    public static String blockEntityId(Material material) {
        String name = material.name();
        if (name.endsWith("_SIGN")) {
            return "minecraft:sign";
        }
        if (name.endsWith("_BANNER")) {
            return "minecraft:banner";
        }
        if (name.endsWith("_SHULKER_BOX")) {
            return "minecraft:shulker_box";
        }
        if (name.endsWith("_HEAD") || name.endsWith("_SKULL")) {
            return "minecraft:skull";
        }
        return switch (name) {
            case "CHEST", "TRAPPED_CHEST" -> "minecraft:chest";
            case "ENDER_CHEST" -> "minecraft:ender_chest";
            case "SPAWNER" -> "minecraft:mob_spawner";
            default -> material.getKey().toString();
        };
    }

    private static byte[] section(SectionWriter writer) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(buffer)) {
            writer.write(output);
        }
        return buffer.toByteArray();
    }

    private static void writeItems(DataOutputStream output, ItemStack[] contents) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream objects = new BukkitObjectOutputStream(buffer)) {
            objects.writeInt(contents.length);
            for (ItemStack item : contents) {
                objects.writeObject(item);
            }
        }
        byte[] bytes = buffer.toByteArray();
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static ItemStack[] readItems(byte[] section) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(section))) {
            int length = input.readInt();
            if (length < 0 || length > 10_000) {
                throw new IOException("Gecersiz envanter boyutu: " + length);
            }
            byte[] bytes = input.readNBytes(length);
            if (bytes.length != length) {
                throw new IOException("Envanter verisi kesilmis.");
            }
            try (BukkitObjectInputStream objects = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
                int count = objects.readInt();
                if (count < 0 || count > 10_000) {
                    throw new IOException("Gecersiz esya sayisi: " + count);
                }
                ItemStack[] contents = new ItemStack[count];
                for (int i = 0; i < count; i++) {
                    Object value = objects.readObject();
                    contents[i] = value instanceof ItemStack item ? item : null;
                }
                return contents;
            } catch (ClassNotFoundException exception) {
                throw new IOException("Envanter esyasi cozulemedi.", exception);
            }
        }
    }

    private static void applyItems(Inventory inventory, ItemStack[] contents) {
        int limit = Math.min(inventory.getSize(), contents.length);
        for (int slot = 0; slot < limit; slot++) {
            inventory.setItem(slot, contents[slot]);
        }
    }

    private static void writeSign(DataOutputStream output, Sign sign) throws IOException {
        output.writeBoolean(sign.isWaxed());
        for (Side side : Side.values()) {
            SignSide signSide = sign.getSide(side);
            output.writeBoolean(signSide.isGlowingText());
            writeString(output, signSide.getColor().name());
            for (int line = 0; line < 4; line++) {
                Component component = signSide.line(line);
                writeString(output, GsonComponentSerializer.gson().serialize(component));
            }
        }
    }

    private static void applySign(Sign sign, byte[] section) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(section))) {
            sign.setWaxed(input.readBoolean());
            for (Side side : Side.values()) {
                boolean glowing = input.readBoolean();
                DyeColor color = DyeColor.valueOf(readString(input));
                SignSide signSide = sign.getSide(side);
                signSide.setColor(color);
                signSide.setGlowingText(glowing);
                for (int line = 0; line < 4; line++) {
                    String json = readString(input);
                    Component component;
                    try {
                        component = GsonComponentSerializer.gson().deserialize(json);
                    } catch (RuntimeException exception) {
                        component = Component.empty();
                    }
                    signSide.line(line, component);
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new IOException("Tabela verisi bozuk: " + exception.getMessage(), exception);
        }
    }

    @SuppressWarnings("removal")
    private static void writeBanner(DataOutputStream output, Banner banner) throws IOException {
        List<Pattern> patterns = banner.getPatterns();
        output.writeInt(patterns.size());
        for (Pattern pattern : patterns) {
            writeString(output, pattern.getColor().name());
            writeString(output, pattern.getPattern().getIdentifier());
        }
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static void applyBanner(Banner banner, byte[] section) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(section))) {
            int count = input.readInt();
            if (count < 0 || count > 64) {
                throw new IOException("Gecersiz banner desen sayisi: " + count);
            }
            List<Pattern> patterns = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                DyeColor color = DyeColor.valueOf(readString(input));
                String identifier = readString(input);
                PatternType type = PatternType.getByIdentifier(identifier);
                if (type == null) {
                    continue;
                }
                patterns.add(new Pattern(color, type));
            }
            banner.setPatterns(patterns);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Banner verisi bozuk: " + exception.getMessage(), exception);
        }
    }

    private static void writeSpawner(DataOutputStream output, CreatureSpawner spawner) throws IOException {
        EntityType type = spawner.getSpawnedType();
        writeString(output, type == null ? "" : type.name());
        output.writeInt(spawner.getDelay());
        output.writeInt(spawner.getMinSpawnDelay());
        output.writeInt(spawner.getMaxSpawnDelay());
        output.writeInt(spawner.getSpawnCount());
        output.writeInt(spawner.getMaxNearbyEntities());
        output.writeInt(spawner.getRequiredPlayerRange());
        output.writeInt(spawner.getSpawnRange());
    }

    private static void applySpawner(CreatureSpawner spawner, byte[] section) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(section))) {
            String typeName = readString(input);
            EntityType type = typeName.isEmpty() ? null : EntityType.valueOf(typeName);
            int delay = input.readInt();
            int minDelay = input.readInt();
            int maxDelay = input.readInt();
            int spawnCount = input.readInt();
            int maxNearby = input.readInt();
            int requiredRange = input.readInt();
            int spawnRange = input.readInt();
            spawner.setSpawnedType(type);
            spawner.setDelay(Math.max(0, delay));
            spawner.setMinSpawnDelay(Math.max(0, minDelay));
            spawner.setMaxSpawnDelay(Math.max(0, maxDelay));
            spawner.setSpawnCount(Math.max(1, spawnCount));
            spawner.setMaxNearbyEntities(Math.max(1, maxNearby));
            spawner.setRequiredPlayerRange(Math.max(1, requiredRange));
            spawner.setSpawnRange(Math.max(1, spawnRange));
        } catch (IllegalArgumentException exception) {
            throw new IOException("Spawner verisi bozuk: " + exception.getMessage(), exception);
        }
    }

    private static void writeSkull(DataOutputStream output, PlayerProfile profile) throws IOException {
        UUID uuid = profile.getUniqueId();
        writeString(output, uuid == null ? "" : uuid.toString());
        writeString(output, profile.getName() == null ? "" : profile.getName());
        URL skin = profile.getTextures().getSkin();
        writeString(output, skin == null ? "" : skin.toString());
    }

    private static void applySkull(Skull skull, byte[] section) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(section))) {
            String rawUuid = readString(input);
            String name = readString(input);
            String skinUrl = readString(input);
            UUID uuid;
            try {
                uuid = rawUuid.isEmpty() ? UUID.randomUUID() : UUID.fromString(rawUuid);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Kafa profil UUID'si gecersiz.", exception);
            }
            PlayerProfile profile = Bukkit.createPlayerProfile(uuid, name.isEmpty() ? null : name);
            if (!skinUrl.isEmpty()) {
                try {
                    PlayerTextures textures = profile.getTextures();
                    textures.setSkin(URI.create(skinUrl).toURL());
                    profile.setTextures(textures);
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Kafa profilindeki kaplama adresi gecersiz.", exception);
                }
            }
            skull.setOwnerProfile(profile);
        }
    }

    private static void writeString(DataOutputStream output, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readString(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > 1_000_000) {
            throw new IOException("Gecersiz metin uzunlugu: " + length);
        }
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) {
            throw new IOException("Metin verisi kesilmis.");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
