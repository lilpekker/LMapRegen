package org.lilpekker.lmapregen.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.lilpekker.lmapregen.LMapRegen;
import org.lilpekker.lmapregen.capture.CaptureService;
import org.lilpekker.lmapregen.config.PluginSettings;
import org.lilpekker.lmapregen.debug.DebugLogger;
import org.lilpekker.lmapregen.regen.RegenerationService;
import org.lilpekker.lmapregen.schematic.SchematicMetadata;
import org.lilpekker.lmapregen.schematic.SchematicRepository;
import org.lilpekker.lmapregen.selection.Selection;
import org.lilpekker.lmapregen.selection.SelectionManager;
import org.lilpekker.lmapregen.selection.SelectionToolService;
import org.lilpekker.lmapregen.util.Buttons;
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;
import org.lilpekker.lmapregen.util.SchedulerUtil;
import org.lilpekker.lmapregen.util.SchematicNames;
import org.lilpekker.lmapregen.util.Send;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletionException;


public final class MapregenCommand implements TabExecutor {

    public static final String PERMISSION = "lmapregen.admin";
    private static final List<String> SUBCOMMANDS = List.of("alet", "olustur", "sifirla", "sil", "list", "yenile");
    private static final String OVERWRITE_CONFIRM_WORD = "onayla";

    private final LMapRegen plugin;
    private final SchematicRepository repository;
    private final SelectionManager selectionManager;
    private final SelectionToolService toolService;
    private final CaptureService captureService;
    private final RegenerationService regenerationService;
    private final DeleteConfirmationService deleteConfirmationService;
    private final DebugLogger debug;

    public MapregenCommand(LMapRegen plugin, SchematicRepository repository, SelectionManager selectionManager,
                           SelectionToolService toolService, CaptureService captureService,
                           RegenerationService regenerationService, DeleteConfirmationService deleteConfirmationService,
                           DebugLogger debug) {
        this.plugin = plugin;
        this.repository = repository;
        this.selectionManager = selectionManager;
        this.toolService = toolService;
        this.captureService = captureService;
        this.regenerationService = regenerationService;
        this.deleteConfirmationService = deleteConfirmationService;
        this.debug = debug;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(Messages.error("command.no-permission"));
            debug.usage("Yetkisiz komut denemesi: " + sender.getName());
            return true;
        }
        if (args.length == 0) {
            sendUsage(sender, label);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        debug.usage("Komut: /" + label + " " + describeArguments(sub, rest) + " | gönderen=" + sender.getName());
        switch (sub) {
            case "alet" -> handleTool(sender, label, rest);
            case "olustur" -> handleCreate(sender, label, rest);
            case "sifirla" -> handleRegenerate(sender, label, rest);
            case "sil" -> handleDelete(sender, label, rest);
            case "list" -> handleList(sender, label, rest);
            case "yenile" -> handleReload(sender, label, rest);
            default -> {
                debug.error("Bilinmeyen alt komut: /" + label + " " + sub + " | gönderen=" + sender.getName());
                sendUsage(sender, label);
            }
        }
        return true;
    }

    private void handleTool(CommandSender sender, String label, String[] rest) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.error("command.player-only"));
            return;
        }
        if (rest.length != 0) {
            sender.sendMessage(Messages.error("command.usage.tool", "label", label));
            return;
        }
        if (!toolService.give(player)) {
            sender.sendMessage(Messages.error("tool.inventory-full"));
            return;
        }
        player.sendMessage(Messages.success("tool.given"));
    }

    private void handleCreate(CommandSender sender, String label, String[] rest) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.error("command.player-only"));
            return;
        }
        if (rest.length < 1 || rest.length > 2) {
            sender.sendMessage(Messages.error("command.usage.create", "label", label));
            sender.sendMessage(Messages.text("command.usage.line.create-confirm", "label", label));
            return;
        }
        Optional<String> normalized = SchematicNames.normalize(rest[0]);
        if (normalized.isEmpty()) {
            sendInvalidName(sender);
            debug.error("Geçersiz schematic adı girildi: '" + rest[0] + "' | gönderen=" + sender.getName());
            return;
        }
        String name = normalized.get();
        boolean confirmed = false;
        if (rest.length == 2) {
            if (!rest[1].equalsIgnoreCase(OVERWRITE_CONFIRM_WORD)) {
                sender.sendMessage(Messages.error("command.usage.create-confirm", "label", label));
                return;
            }
            confirmed = true;
        }

        if (repository.exists(name) && !confirmed) {
            sendOverwritePrompt(player, label, name);
            return;
        }

        CaptureService.StartResult result = captureService.start(player, name, confirmed);
        switch (result) {
            case STARTED -> {

            }
            case ALREADY_EXISTS -> sendOverwritePrompt(player, label, name);
            case PLAYER_BUSY -> player.sendMessage(Messages.warning("create.player-busy"));
            case NAME_BUSY -> player.sendMessage(Messages.warning("create.name-busy", "name", name));
            case NO_SELECTION -> player.sendMessage(Messages.warning("create.no-selection", "label", label));
            case INCOMPLETE_SELECTION -> player.sendMessage(Messages.warning("create.incomplete-selection"));
            case WORLD_MISSING -> player.sendMessage(Messages.error("create.world-missing"));
            case INVALID_COORDINATES -> player.sendMessage(Messages.error("create.invalid-coordinates"));
            case OUTSIDE_WORLD_HEIGHT -> player.sendMessage(Messages.error("create.outside-world-height"));
            case TOO_WIDE -> {
                PluginSettings settings = plugin.settings();
                player.sendMessage(Messages.error("create.too-wide",
                        "max", FormatUtil.number(settings.maxDimension())));
            }
            case TOO_LARGE -> {
                PluginSettings settings = plugin.settings();
                player.sendMessage(Messages.error("create.too-large",
                        "max", FormatUtil.number(settings.maxBlocks())));
            }
            case DISABLED -> player.sendMessage(Messages.error("command.disabled"));
            case FAILED -> player.sendMessage(Messages.error("create.failed"));
        }
    }

    private void sendOverwritePrompt(Player player, String label, String name) {
        SchematicMetadata existing = repository.get(name);
        Component confirm = Buttons.command(Messages.raw("button.overwrite.label"), NamedTextColor.GREEN,
                "/" + label + " olustur " + name + " " + OVERWRITE_CONFIRM_WORD,
                Messages.raw("button.overwrite.hover"));
        Component prompt;
        if (existing != null) {
            prompt = Messages.warning("overwrite.prompt-details",
                    "name", name,
                    "dimensions", FormatUtil.dimensions(existing.width(), existing.height(), existing.length()),
                    "blocks", FormatUtil.number(existing.totalBlocksSaturated()),
                    "size", FormatUtil.bytes(existing.fileSize()));
        } else {
            prompt = Messages.warning("overwrite.prompt", "name", name);
        }
        prompt = prompt.append(Component.newline())
                .append(Messages.text("overwrite.hint"))
                .append(confirm);
        player.sendMessage(prompt);
        debug.usage("Üzerine yazma onayı beklendi: " + name + " | oyuncu=" + player.getName());
    }

    private void handleRegenerate(CommandSender sender, String label, String[] rest) {
        if (rest.length != 1) {
            sender.sendMessage(Messages.error("command.usage.regenerate", "label", label));
            return;
        }
        Optional<String> normalized = SchematicNames.normalize(rest[0]);
        if (normalized.isEmpty()) {
            sendInvalidName(sender);
            return;
        }
        String name = normalized.get();
        RegenerationService.StartResult result = regenerationService.start(sender, name);
        switch (result) {
            case STARTED -> {
            }
            case NOT_FOUND -> sender.sendMessage(Messages.error("regenerate.not-found", "name", name));
            case NAME_BUSY -> sender.sendMessage(Messages.warning("regenerate.name-busy", "name", name));
            case INVALID_METADATA -> sender.sendMessage(Messages.error("regenerate.invalid-metadata", "name", name));
            case WORLD_MISSING -> {
                SchematicMetadata metadata = repository.get(name);
                sender.sendMessage(Messages.error("regenerate.world-missing",
                        "world", metadata == null ? Messages.raw("common.unknown-world") : metadata.world()));
            }
            case INVALID_COORDINATES -> sender.sendMessage(Messages.error("regenerate.invalid-coordinates",
                    "name", name));
            case OUTSIDE_WORLD_HEIGHT -> sender.sendMessage(Messages.error("regenerate.outside-world-height",
                    "name", name));
            case TOO_LARGE -> sender.sendMessage(Messages.error("regenerate.too-large", "name", name));
            case DISABLED -> sender.sendMessage(Messages.error("command.disabled"));
            case FAILED -> sender.sendMessage(Messages.error("regenerate.failed"));
        }
    }

    private void handleDelete(CommandSender sender, String label, String[] rest) {
        if (rest.length < 1) {
            sender.sendMessage(Messages.error("command.usage.delete", "label", label));
            return;
        }
        Optional<String> normalized = SchematicNames.normalize(rest[0]);
        if (normalized.isEmpty()) {
            sendInvalidName(sender);
            return;
        }
        String name = normalized.get();

        if (rest.length == 1) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Messages.error("delete.console-confirm"));
                return;
            }
            SchematicMetadata current = repository.get(name);
            if (current == null) {
                sender.sendMessage(Messages.error("delete.not-found", "name", name));
                return;
            }
            if (plugin.guard().isBusy(name)) {
                sender.sendMessage(Messages.warning("delete.busy", "name", name));
                return;
            }
            DeleteConfirmationService.PendingDelete pending = deleteConfirmationService.request(
                    player.getUniqueId(), name, current.createdAtEpochMillis());
            String confirmCommand = "/" + label + " sil " + name + " onayla " + pending.token();
            String cancelCommand = "/" + label + " sil " + name + " iptal " + pending.token();
            Component confirm = Buttons.command(Messages.raw("button.delete-confirm.label"), NamedTextColor.GREEN,
                    confirmCommand, Messages.raw("button.delete-confirm.hover"));
            Component cancel = Buttons.command(Messages.raw("button.delete-cancel.label"), NamedTextColor.RED,
                    cancelCommand, Messages.raw("button.delete-cancel.hover"));
            player.sendMessage(Messages.warning("delete.prompt",
                    "name", name,
                    "size", FormatUtil.bytes(current.fileSize())));
            player.sendMessage(Messages.detail(confirm, cancel));
            debug.usage("Silme onayı istendi: " + name + " | oyuncu=" + player.getName());
            return;
        }

        if (rest.length != 3) {
            sender.sendMessage(Messages.error("command.usage.delete", "label", label));
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Messages.error("delete.player-only"));
            return;
        }
        String action = rest[1].toLowerCase(Locale.ROOT);
        String token = rest[2];
        if (action.equals(OVERWRITE_CONFIRM_WORD)) {
            SchematicMetadata current = repository.get(name);
            long currentCreatedAt = current == null ? Long.MIN_VALUE : current.createdAtEpochMillis();
            DeleteConfirmationService.ConfirmResult result = deleteConfirmationService.confirm(
                    player.getUniqueId(), name, token, currentCreatedAt);
            switch (result) {
                case CONFIRMED -> performDelete(player, label, name);
                case NOT_OWNER -> player.sendMessage(Messages.error("delete.not-owner"));
                case INVALID -> player.sendMessage(Messages.error("delete.invalid"));
                case STALE -> player.sendMessage(Messages.error("delete.stale", "label", label, "name", name));
                case EXPIRED, CANCELLED -> player.sendMessage(Messages.error("delete.expired",
                        "label", label, "name", name));
            }
        } else if (action.equals("iptal")) {
            DeleteConfirmationService.ConfirmResult result =
                    deleteConfirmationService.cancel(player.getUniqueId(), name, token);
            switch (result) {
                case CANCELLED -> player.sendMessage(Messages.info("delete.cancel-done", "name", name));
                case NOT_OWNER -> player.sendMessage(Messages.error("delete.cancel-not-owner"));
                case INVALID -> player.sendMessage(Messages.error("delete.cancel-invalid"));
                case EXPIRED, CONFIRMED, STALE -> player.sendMessage(Messages.error("delete.cancel-expired"));
            }
        } else {
            player.sendMessage(Messages.error("command.usage.delete", "label", label));
        }
    }

    private void performDelete(Player requester, String label, String name) {
        if (!repository.exists(name)) {
            requester.sendMessage(Messages.error("delete.not-found-gone", "name", name));
            return;
        }
        if (!plugin.guard().tryStartMutation(name)) {
            requester.sendMessage(Messages.warning("delete.busy-failed", "name", name));
            return;
        }
        SchematicMetadata metadata = repository.get(name);
        long fileSize = metadata == null ? 0L : metadata.fileSize();
        requester.sendMessage(Messages.info("delete.deleting", "name", name));
        repository.deleteAsync(name).whenComplete((result, error) -> SchedulerUtil.runSync(plugin, () -> {
            plugin.guard().finishMutation(name);
            if (error != null) {
                Throwable cause = unwrap(error);
                debug.error("Schematic silinemedi: " + name + " (" + messageOf(cause) + ")", cause);
                Send.to(requester, Messages.error("delete.failed", "name", name, "error", messageOf(cause)));
                return;
            }
            if (!result.removed()) {
                Send.to(requester, Messages.warning("delete.already-gone", "name", name));
                return;
            }
            String detail = result.fileExisted()
                    ? Messages.raw("delete.detail-with-file")
                    : Messages.raw("delete.detail-record-only");
            Send.to(requester, Messages.success("delete.success",
                    "name", name,
                    "size", FormatUtil.bytes(fileSize),
                    "detail", detail,
                    "label", label));
            debug.usage("Schematic silindi: " + name + ", dosya=" + fileSize + " bayt, isteyen="
                    + requester.getName());
        }));
    }

    private void handleList(CommandSender sender, String label, String[] rest) {
        if (rest.length > 1) {
            sender.sendMessage(Messages.error("command.usage.list", "label", label));
            return;
        }
        int page = 1;
        if (rest.length == 1) {
            try {
                page = Integer.parseInt(rest[0]);
            } catch (NumberFormatException exception) {
                sender.sendMessage(Messages.error("list.invalid-page", "page", rest[0]));
                return;
            }
            if (page < 1) {
                sender.sendMessage(Messages.error("list.min-page"));
                return;
            }
        }
        SchematicListRenderer.send(sender, repository.list(), plugin.settings().listPageSize(), page);
    }

    private void handleReload(CommandSender sender, String label, String[] rest) {
        if (rest.length != 0) {
            sender.sendMessage(Messages.error("command.usage.reload", "label", label));
            return;
        }
        LMapRegen.ReloadOutcome outcome = plugin.reloadPlugin();
        sender.sendMessage(Messages.success("reload.success"));
        String scheduler = outcome.settings().schedulerEnabled()
                ? Messages.raw("reload.scheduler-enabled", "count", outcome.settings().scheduledRefreshes().size())
                : Messages.raw("reload.scheduler-disabled");
        sender.sendMessage(Messages.text("reload.details",
                "scheduler", scheduler,
                "debug", outcome.settings().debugMode().name()));
        if (outcome.warnings().isEmpty()) {
            sender.sendMessage(Messages.success("reload.all-valid"));
        } else {
            sender.sendMessage(Messages.warning("reload.warnings", "count", outcome.warnings().size()));
            for (String warning : outcome.warnings()) {
                sender.sendMessage(Messages.text("reload.warning-line", "warning", warning));
            }
        }
        sender.sendMessage(Messages.info("reload.info"));
    }

    private static void sendInvalidName(CommandSender sender) {
        sender.sendMessage(Messages.error("command.invalid-name", "max", SchematicNames.MAX_LENGTH));
    }

    private static void sendUsage(CommandSender sender, String label) {
        sender.sendMessage(Messages.title("command.title"));
        sender.sendMessage(Messages.text("command.usage.line.tool", "label", label));
        sender.sendMessage(Messages.text("command.usage.line.create", "label", label));
        sender.sendMessage(Messages.text("command.usage.line.regenerate", "label", label));
        sender.sendMessage(Messages.text("command.usage.line.delete", "label", label));
        sender.sendMessage(Messages.text("command.usage.line.list", "label", label));
        sender.sendMessage(Messages.text("command.usage.line.reload", "label", label));
    }

    private static String describeArguments(String sub, String[] rest) {
        if (sub.equals("sil") && rest.length >= 2) {
            return sub + " " + rest[0] + " " + rest[1] + " <token>";
        }
        return rest.length == 0 ? sub : sub + " " + String.join(" ", rest);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String prefix = args[1];
            return switch (sub) {
                case "sifirla", "sil" -> filter(repository.list().stream().map(SchematicMetadata::name).toList(),
                        prefix);
                case "list" -> {
                    int pageSize = Math.max(1, plugin.settings().listPageSize());
                    int count = repository.list().size();
                    int pageCount = Math.max(1, (count + pageSize - 1) / pageSize);
                    List<String> pages = new ArrayList<>(pageCount);
                    for (int page = 1; page <= pageCount; page++) {
                        pages.add(Integer.toString(page));
                    }
                    yield filter(pages, prefix);
                }
                default -> List.of();
            };
        }
        if (args.length == 3) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("olustur") && sender instanceof Player player) {
                Optional<String> normalized = SchematicNames.normalize(args[1]);
                if (normalized.isPresent() && repository.exists(normalized.get())) {
                    Selection selection = selectionManager.get(player.getUniqueId());
                    if (selection != null && selection.isComplete()
                            && OVERWRITE_CONFIRM_WORD.startsWith(args[2].toLowerCase(Locale.ROOT))) {
                        return List.of(OVERWRITE_CONFIRM_WORD);
                    }
                }
            }
            return List.of();
        }
        return List.of();
    }

    private static List<String> filter(List<String> options, String rawPrefix) {
        String prefix = rawPrefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(prefix)) {
                result.add(option);
            }
        }
        return result;
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String messageOf(Throwable throwable) {
        if (throwable == null) {
            return Messages.raw("common.unknown-error");
        }
        String message = throwable.getMessage();
        return message == null || message.isBlank() ? throwable.getClass().getSimpleName() : message;
    }
}
