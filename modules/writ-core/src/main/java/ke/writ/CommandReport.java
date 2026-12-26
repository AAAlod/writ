package ke.writ;

import com.mojang.brigadier.context.CommandContext;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import static net.minecraft.ChatFormatting.*;

/** All interaction targets come from validated IDs or the parsed read-only command. */
class CommandReport {
    final Presets.Snapshot s = Presets.INSTANCE.currentSnapshot();
    private final CommandSourceStack source;
    private final String command;
    private final List<Component> lines = new ArrayList<>();
    private final long first;
    private int size;
    private static final int PAGE = 10;

    CommandReport(CommandContext<CommandSourceStack> context) {
        source = context.getSource();
        boolean paged = context.getNodes().stream().anyMatch(node -> node.getNode().getName().equals("number"));
        first = paged ? (context.getArgument("number", Integer.class) - 1L) * PAGE : 0L;
        String input = context.getRange().get(context.getInput()).strip();
        command = "/" + input.replaceFirst("\\s+page\\s+\\d+$", "");
    }

    static MutableComponent tr(String key, Object... args) {
        return Component.translatable("writ.command." + key, args);
    }

    static String display(String value) {
        String text = value.replaceAll("[\\p{Cntrl}§]", " ");
        return text.length() > 512 ? text.substring(0, 512) + "…" : text;
    }

    static String safe(String value) {
        // Exception text and pack names may include a host filename.
        String text = display(value);
        if (text.matches(".*(?:[a-zA-Z]:[\\\\/]|\\\\\\\\|(?:^|[\\s=(])/(?![/\\s])).*")) return "[…]";
        return text;
    }

    static MutableComponent action(String text, ClickEvent.Action kind, String value) {
        return Component.literal(text).withStyle(style -> style.withClickEvent(new ClickEvent(kind, value))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(value))));
    }

    static MutableComponent copy(Object id) {
        return action(id.toString(), ClickEvent.Action.COPY_TO_CLIPBOARD, id.toString());
    }

    static MutableComponent link(String kind, Object id) {
        String sub = kind.equals("preset") ? "" : kind + " ";
        return copy(id).append(action(" [↗]", ClickEvent.Action.RUN_COMMAND, "/writ inspect " + sub + id).withStyle(AQUA));
    }

    static MutableComponent flag(boolean ok) {
        return tr(ok ? "yes" : "no").withStyle(ok ? GREEN : GOLD);
    }

    static MutableComponent line(Object... parts) {
        var out = Component.empty();
        for (var part : parts) {
            if (!out.getSiblings().isEmpty()) out.append(" ");
            out.append(part instanceof Component c ? c : Component.literal(String.valueOf(part)));
        }
        return out;
    }

    private boolean visible() { return size >= first && size < first + PAGE; }
    void add(Object... parts) {
        if (visible()) lines.add(line(parts));
        size++;
    }
    void lazy(java.util.function.Supplier<Component> row) {
        if (visible()) lines.add(row.get());
        size++;
    }
    void error(Object... parts) { add(line(parts).withStyle(RED)); }
    int fail(Component reason) { source.sendFailure(reason); return 0; }

    int unknown(Object id, Stream<String> values) {
        String path = id.toString().substring(id.toString().indexOf(':') + 1);
        String hint = values.filter(x -> x.contains(path.substring(0, Math.min(3, path.length()))))
                .distinct().sorted().limit(3).toList().toString();
        return fail(tr("unknown", id.toString(), hint));
    }

    private void send(Component line) { source.sendSuccess(() -> line, false); }

    int show(int page) {
        int total = Math.max(1, (size + PAGE - 1) / PAGE);
        if (page > total) return fail(tr("range", total));
        if (lines.isEmpty()) send(tr("empty").withStyle(GRAY));
        lines.forEach(this::send);
        if (total > 1) {
            var nav = Component.literal(command + "  " + page + "/" + total).withStyle(GRAY);
            if (page > 1) nav.append(action(" [◀]", ClickEvent.Action.RUN_COMMAND, command + " page " + (page - 1)).withStyle(AQUA));
            if (page < total) nav.append(action(" [▶]", ClickEvent.Action.RUN_COMMAND, command + " page " + (page + 1)).withStyle(AQUA));
            send(nav);
        }
        return 1;
    }

    static String location(WritResources.Origin o) {
        return safe(o.pack()) + " #" + o.layer() + " data/" + o.file().getNamespace() + "/" + o.file().getPath();
    }

    static ResourceLocation file(String kind, ResourceLocation id) {
        return id.withPath(AdminCommands.PREFIX.get(kind) + id.getPath());
    }

    void origin(ResourceLocation file) {
        var def = s.layers().definitions().get(file);
        var stack = s.origins().getOrDefault(file, List.of());
        if (def != null) add(tr("definition"), location(def));
        else if (!stack.isEmpty()) add(tr("resource"), location(stack.get(stack.size() - 1)));
    }
}
