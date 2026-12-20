package org.lilpekker.lmapregen.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.lilpekker.lmapregen.schematic.SchematicMetadata;
import org.lilpekker.lmapregen.util.Buttons;
import org.lilpekker.lmapregen.util.FormatUtil;
import org.lilpekker.lmapregen.util.Messages;

import java.util.List;

public final class SchematicListRenderer {

    private SchematicListRenderer() {
    }

    public static void send(CommandSender sender, List<SchematicMetadata> all, int pageSize, int requestedPage) {
        if (all.isEmpty()) {
            sender.sendMessage(Messages.info("list.empty"));
            return;
        }
        int safePageSize = Math.max(1, pageSize);
        int pageCount = (all.size() + safePageSize - 1) / safePageSize;
        int page = Math.max(1, Math.min(requestedPage, pageCount));
        if (requestedPage > pageCount) {
            sender.sendMessage(Messages.warning("list.page-out-of-range",
                    "page", requestedPage,
                    "pageCount", pageCount));
        }
        sender.sendMessage(Messages.title("list.header",
                "page", page,
                "pageCount", pageCount,
                "total", FormatUtil.number(all.size())));

        int from = (page - 1) * safePageSize;
        int to = Math.min(from + safePageSize, all.size());
        for (int i = from; i < to; i++) {
            SchematicMetadata metadata = all.get(i);
            sender.sendMessage(Messages.text("list.entry",
                    "index", i + 1,
                    "name", metadata.name(),
                    "dimensions", FormatUtil.dimensions(metadata.width(), metadata.height(), metadata.length()),
                    "blocks", FormatUtil.number(metadata.totalBlocksSaturated()),
                    "size", FormatUtil.bytes(metadata.fileSize())));
            sender.sendMessage(Messages.text("list.entry-detail",
                    "world", metadata.world(),
                    "minX", metadata.minX(),
                    "minY", metadata.minY(),
                    "minZ", metadata.minZ(),
                    "maxX", metadata.maxX(),
                    "maxY", metadata.maxY(),
                    "maxZ", metadata.maxZ()));
        }

        if (pageCount > 1) {
            Component previous;
            if (page > 1) {
                previous = Buttons.command(Messages.raw("button.list-prev.label"), NamedTextColor.GREEN,
                        "/mapregen list " + (page - 1), Messages.raw("button.list-prev.hover"));
            } else {
                previous = Messages.muted(Messages.raw("button.list-prev.label"));
            }
            Component next;
            if (page < pageCount) {
                next = Buttons.command(Messages.raw("button.list-next.label"), NamedTextColor.GREEN,
                        "/mapregen list " + (page + 1), Messages.raw("button.list-next.hover"));
            } else {
                next = Messages.muted(Messages.raw("button.list-next.label"));
            }
            sender.sendMessage(Messages.detail(previous, next));
        }
    }
}
