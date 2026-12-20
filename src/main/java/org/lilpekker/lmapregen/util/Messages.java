package org.lilpekker.lmapregen.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class Messages {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Map<String, String> TEMPLATES = new HashMap<>();
    private static String prefixTemplate = "<dark_aqua><bold>LMapRegen</bold></dark_aqua><dark_gray> ❯ </dark_gray>";
    private static Component prefix = MINI.deserialize(prefixTemplate);

    public static final Component SEPARATOR = plain(" • ", NamedTextColor.DARK_GRAY);

    public static final Component DIVIDER = plain(" │ ", NamedTextColor.DARK_GRAY);

    public static final Component POINTER = plain(" › ", NamedTextColor.DARK_GRAY);

    public static final Component ARROW = plain(" → ", NamedTextColor.DARK_GRAY);

    private Messages() {
    }

    public static void load(Plugin plugin) {
        YamlConfiguration defaults = new YamlConfiguration();
        try (InputStream in = plugin.getResource("message.yml")) {
            if (in != null) {
                defaults.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("message.yml varsayilan degerleri okunamadi: " + exception.getMessage());
        }

        File file = new File(plugin.getDataFolder(), "message.yml");
        if (!file.exists()) {
            plugin.saveResource("message.yml", false);
        }
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(file);
        } catch (Exception exception) {
            plugin.getLogger().warning("message.yml okunamadi, varsayilan mesajlar kullanilacak: "
                    + exception.getMessage());
        }

        Map<String, String> loaded = new HashMap<>();
        for (String key : defaults.getKeys(true)) {
            if (defaults.isString(key)) {
                loaded.put(key, defaults.getString(key));
            }
        }
        for (String key : config.getKeys(true)) {
            if (config.isString(key)) {
                loaded.put(key, config.getString(key));
            }
        }

        TEMPLATES.clear();
        TEMPLATES.putAll(loaded);
        String configuredPrefix = TEMPLATES.get("prefix");
        if (configuredPrefix != null) {
            prefixTemplate = configuredPrefix;
        }
        prefix = MINI.deserialize(prefixTemplate);
    }

    public static Component prefix() {
        return prefix;
    }

    public static Component text(String key, Object... placeholders) {
        String template = TEMPLATES.getOrDefault(key, key);
        return MINI.deserialize(apply(template, true, placeholders));
    }

    public static String raw(String key, Object... placeholders) {
        String template = TEMPLATES.getOrDefault(key, key);
        return apply(template, false, placeholders);
    }

    public static Component info(String key, Object... placeholders) {
        return prefix().append(base(text(key, placeholders), NamedTextColor.GRAY));
    }

    public static Component success(String key, Object... placeholders) {
        return prefix().append(base(text(key, placeholders), NamedTextColor.GREEN));
    }

    public static Component warning(String key, Object... placeholders) {
        return prefix().append(base(text(key, placeholders), NamedTextColor.YELLOW));
    }

    public static Component error(String key, Object... placeholders) {
        return prefix().append(base(text(key, placeholders), NamedTextColor.RED));
    }

    public static Component title(String key, Object... placeholders) {
        return prefix().append(base(text(key, placeholders), NamedTextColor.WHITE));
    }

    public static Component accent(String text) {
        return plain(text, NamedTextColor.AQUA);
    }

    public static Component value(String text) {
        return plain(text, NamedTextColor.WHITE);
    }

    public static Component muted(String text) {
        return plain(text, NamedTextColor.DARK_GRAY);
    }

    public static Component label(String text) {
        return plain(text, NamedTextColor.GRAY);
    }

    public static Component command(String text) {
        return plain(text, NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true);
    }

    public static Component highlight(String text) {
        return plain(text, NamedTextColor.YELLOW);
    }

    public static Component field(String label, String value) {
        return field(label, value, NamedTextColor.WHITE);
    }

    public static Component field(String label, String value, TextColor valueColor) {
        return plain(label + ": ", NamedTextColor.GRAY).append(plain(value, valueColor));
    }

    public static Component detail(Component... parts) {
        Component line = plain("  ", NamedTextColor.DARK_GRAY);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                line = line.append(SEPARATOR);
            }
            line = line.append(parts[i]);
        }
        return line;
    }

    public static Component usage(String command, String description) {
        return plain("  ", NamedTextColor.DARK_GRAY)
                .append(command(command))
                .append(POINTER)
                .append(plain(description, NamedTextColor.GRAY));
    }

    private static String apply(String template, boolean escape, Object... placeholders) {
        String result = template;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            String name = String.valueOf(placeholders[i]);
            String value = String.valueOf(placeholders[i + 1]);
            if (escape) {
                value = MINI.escapeTags(value);
            }
            result = result.replace("{" + name + "}", value);
        }
        return result;
    }

    private static Component base(Component parsed, TextColor color) {
        return Component.empty()
                .color(color)
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false)
                .append(parsed);
    }

    private static Component plain(String text, TextColor color) {
        return Component.text(text, color)
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false);
    }
}
