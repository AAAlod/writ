package ke.writ;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import net.minecraftforge.common.ForgeConfigSpec;

/** Loads one standalone config; never passes a file-backed config to Forge. */
final class ConfigFile {
    enum Status { CREATED, LOADED, UPGRADED, CORRECTED, SAVE_FAILED, BACKUP_FAILED, RECOVERED, INVALID_GIFTS, INCOMPATIBLE, FAILED }
    record LoadResult(CommentedConfig config, Status status, String message) { }

    @FunctionalInterface
    interface AtomicMove {
        void move(Path source, Path target) throws IOException;
    }

    private static final AtomicMove MOVE = (source, target) -> Files.move(source, target,
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);

    static LoadResult load(ForgeConfigSpec spec, Path path, int currentSchemaVersion) {
        return load(spec, path, currentSchemaVersion, MOVE);
    }

    // The move seam allows tests to exercise failures at the two distinct commit points.
    static LoadResult load(ForgeConfigSpec spec, Path path, int currentSchemaVersion, AtomicMove move) {
        Path target = path.toAbsolutePath();
        Path backup = target.resolveSibling(target.getFileName() + ".bak");
        Path staging = target.resolveSibling(target.getFileName() + ".bak.tmp");
        try {
            if (currentSchemaVersion < 0 || !spec.getSpec().contains("schema_version"))
                return new LoadResult(null, Status.FAILED, "Spec must define schema_version and version must be nonnegative");
            Input primary = read(spec, target, currentSchemaVersion);
            Input saved = read(spec, backup, currentSchemaVersion);
            Input pending = read(spec, staging, currentSchemaVersion);
            if (primary.kind() != Kind.USABLE && primary.kind() != Kind.INVALID_GIFTS)
                return recover(spec, currentSchemaVersion, primary, saved, pending, move);

            CommentedConfig config = primary.config();
            byte[] original = primary.bytes();
            int version = version(config);
            boolean schemaUpgrade = version < currentSchemaVersion;
            AtomicInteger valueCorrections = new AtomicInteger();
            // A comment-only difference is not a reason to rewrite the file or rotate its backup.
            spec.correct(config,
                    (action, path1, incorrectValue, correctedValue) -> valueCorrections.incrementAndGet(),
                    (action, path1, incorrectValue, correctedValue) -> { });
            config.set("schema_version", currentSchemaVersion);
            spec.setConfig(config);
            if (!spec.isCorrect(config) || version(config) != currentSchemaVersion)
                return new LoadResult(config, Status.FAILED, "Spec does not accept current schema_version");
            if (primary.kind() == Kind.INVALID_GIFTS)
                return new LoadResult(config, Status.INVALID_GIFTS, primary.reason() + " in " + target + ". File left unchanged.");

            Path isolatedStaging = null;
            if (pending.kind() == Kind.USABLE) {
                try {
                    boolean usable = saved.kind() == Kind.USABLE;
                    boolean backupExists = Files.exists(backup, LinkOption.NOFOLLOW_LINKS);
                    if (usable && Files.mismatch(staging, backup) == -1) {
                        Files.delete(staging);
                    } else if (usable) {
                        isolatedStaging = quarantine(staging);
                    } else if (backupExists) {
                        return new LoadResult(config, Status.BACKUP_FAILED,
                                "Backup exists but is not usable; preserving staging " + staging);
                    } else {
                        move.move(staging, backup);
                    }
                } catch (Exception e) {
                    return new LoadResult(config, Status.BACKUP_FAILED, "Could not resolve staging: " + e);
                }
            }
            boolean shouldSave = schemaUpgrade || valueCorrections.get() > 0;
            if (!shouldSave) return isolatedStaging == null
                    ? new LoadResult(config, Status.LOADED, "Loaded without changes")
                    : new LoadResult(config, Status.BACKUP_FAILED,
                            "Unverified staging isolated at " + isolatedStaging + "; .bak unchanged.");
            // Never overwrite an unresolved staging file from an earlier interrupted save.
            if (Files.exists(staging, LinkOption.NOFOLLOW_LINKS))
                return new LoadResult(config, Status.SAVE_FAILED, "Unresolved staging file exists: " + staging);
            Path temporary = null;
            boolean stagedHere = false;
            boolean committed = false;
            boolean backupNeeded = schemaUpgrade;
            if (backupNeeded && (saved.protectedFile() || saved.kind() == Kind.INVALID_GIFTS))
                return new LoadResult(config, Status.BACKUP_FAILED, "Preserving " + backup + ": " + saved.reason());
            try {
                Files.createDirectories(target.getParent());
                temporary = verifiedTemporary(spec, target, config, currentSchemaVersion);
                if (backupNeeded) {
                    writeForced(staging, original, true);
                    stagedHere = true;
                }
                move.move(temporary, target);
                committed = true;
                if (backupNeeded) {
                    try {
                        move.move(staging, backup);
                        stagedHere = false;
                    } catch (Exception e) {
                        return new LoadResult(config, Status.BACKUP_FAILED, "Config saved; previous config remains in staging: " + e
                                + (isolatedStaging == null ? "" : "; unverified staging isolated at " + isolatedStaging));
                    }
                }
                if (isolatedStaging != null) return new LoadResult(config, Status.BACKUP_FAILED,
                        schemaUpgrade
                                ? "Config saved and schema upgraded; unverified staging isolated at " + isolatedStaging
                                        + "; the isolated staging did not replace .bak; the normal upgrade updated .bak."
                                : "Saved config; unverified staging isolated at " + isolatedStaging + "; .bak unchanged.");
                return new LoadResult(config, schemaUpgrade ? Status.UPGRADED : Status.CORRECTED, "Saved config");
            } catch (Exception e) {
                return new LoadResult(config, Status.SAVE_FAILED, "Could not save config: " + e);
            } finally {
                if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
                if (stagedHere && !committed) try { Files.deleteIfExists(staging); } catch (IOException ignored) { }
            }
        } catch (Exception e) {
            return defaults(spec, "Cannot load " + target + ": " + e);
        }
    }

    private static String giftError(ForgeConfigSpec spec, CommentedConfig config) {
        Object section = config.get("hero_gifts");
        if (section == null) return null;
        if (!(section instanceof UnmodifiableConfig gifts))
            return "hero_gifts must be a table";
        if (gifts.contains("enabled") && !(gifts.get("enabled") instanceof Boolean))
            return "hero_gifts.enabled must be boolean";
        int total = 0;
        for (String key : new String[]{"random_percent", "chaos_percent"}) {
            Object value = gifts.get(key);
            if (value == null && spec.getSpec().get("hero_gifts." + key) instanceof ForgeConfigSpec.ValueSpec field)
                value = field.getDefault();
            if (value == null) continue;
            if (!(value instanceof Integer || value instanceof Long) || ((Number) value).longValue() < 0
                    || ((Number) value).longValue() > 100)
                return "hero_gifts." + key + " must be an integer from 0 to 100";
            total += ((Number) value).intValue();
        }
        return total > 100 ? "hero_gifts.random_percent + hero_gifts.chaos_percent must not exceed 100" : null;
    }

    private static Path quarantine(Path staging) throws IOException {
        Path base = staging.resolveSibling(staging.getFileName() + ".orphan");
        for (int n = 0; ; n++) {
            Path candidate = n == 0 ? base : base.resolveSibling(base.getFileName() + "." + n);
            try {
                return Files.move(staging, candidate);
            } catch (java.nio.file.FileAlreadyExistsException ignored) { }
        }
    }

    private static void writeForced(Path path, byte[] bytes, boolean createNew) throws IOException {
        FileChannel channel = createNew
                ? FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
                : FileChannel.open(path, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        try (FileChannel out = channel) {
            ByteBuffer data = ByteBuffer.wrap(bytes);
            while (data.hasRemaining()) out.write(data);
            out.force(true);
        } catch (IOException e) {
            if (createNew) try { Files.deleteIfExists(path); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }

    private enum Kind { MISSING, DAMAGED, UNREADABLE, INCOMPATIBLE, INVALID_GIFTS, USABLE }

    private record Input(Path path, Kind kind, byte[] bytes, CommentedConfig config, String reason) {
        boolean protectedFile() {
            return kind == Kind.UNREADABLE || kind == Kind.INCOMPATIBLE;
        }
    }

    private static Input read(ForgeConfigSpec spec, Path path, int current) {
        byte[] bytes;
        try {
            if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS))
                return new Input(path, Kind.MISSING, null, null, "missing");
            bytes = Files.readAllBytes(path);
        } catch (Exception e) {
            return new Input(path, Kind.UNREADABLE, null, null, e.toString());
        }
        CommentedConfig config;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            if (text.lines().allMatch(line -> line.isBlank() || line.stripLeading().startsWith("#")))
                return new Input(path, Kind.DAMAGED, bytes, null, "empty config");
            // NightConfig requires a final newline after a table header, even for a valid empty table.
            config = new TomlParser().parse(text + "\n");
        } catch (Exception e) {
            return new Input(path, Kind.DAMAGED, bytes, null, e.toString());
        }
        try {
            if (version(config) > current)
                return new Input(path, Kind.INCOMPATIBLE, bytes, null, "newer schema_version");
            if (!hasSetting(spec.getSpec(), config))
                return new Input(path, Kind.INCOMPATIBLE, bytes, null, "no recognized Writ setting");
        } catch (IOException e) {
            return new Input(path, Kind.INCOMPATIBLE, bytes, null, e.getMessage());
        }
        // Classify all three files before Forge can silently clamp values or substitute defaults.
        String error = spec.getSpec().contains("hero_gifts") ? giftError(spec, config) : null;
        if (error != null) return new Input(path, Kind.INVALID_GIFTS, bytes, config, error);
        return new Input(path, Kind.USABLE, bytes, config, "recognized");
    }

    // A version key, an empty table or a known section with only foreign keys is not proof of ownership.
    private static boolean hasSetting(UnmodifiableConfig spec, UnmodifiableConfig config) {
        for (var entry : spec.entrySet()) {
            String key = entry.getKey();
            if (key.equals("schema_version") || !config.valueMap().containsKey(key)) continue;
            if (!(entry.getValue() instanceof UnmodifiableConfig table)) return true;
            if (config.valueMap().get(key) instanceof UnmodifiableConfig values && hasSetting(table, values)) return true;
        }
        return false;
    }

    static LoadResult defaults(ForgeConfigSpec spec, String reason) {
        var config = CommentedConfig.inMemory();
        spec.correct(config);
        spec.setConfig(config);
        return new LoadResult(config, Status.FAILED, reason + ". Using defaults in memory.");
    }

    private static LoadResult recover(ForgeConfigSpec spec, int current, Input primary, Input saved, Input pending, AtomicMove move) {
        // Prefer either complete backup over a partial one. Never merge settings from different saves.
        Input source = saved.kind() == Kind.USABLE ? saved : pending.kind() == Kind.USABLE ? pending
                : saved.kind() == Kind.INVALID_GIFTS ? saved : pending.kind() == Kind.INVALID_GIFTS ? pending : null;
        CommentedConfig config = source == null ? CommentedConfig.inMemory() : source.config();
        spec.correct(config);
        config.set("schema_version", current);
        spec.setConfig(config);
        Path target = primary.path();
        boolean first = primary.kind() == Kind.MISSING && saved.kind() == Kind.MISSING && pending.kind() == Kind.MISSING;
        String reason = target + " (" + primary.reason() + "), " + saved.path() + " (" + saved.reason() + "), "
                + pending.path() + " (" + pending.reason() + "). Using " + (source == null ? "defaults" : source.path());
        if (source != null && source.kind() == Kind.INVALID_GIFTS)
            return new LoadResult(config, Status.INVALID_GIFTS, reason + " in memory. Files left unchanged.");
        if (primary.protectedFile() || (source == null && (saved.protectedFile() || pending.protectedFile())))
            return new LoadResult(config, Status.INCOMPATIBLE, reason + " in memory. Files left unchanged.");

        // Recovery never rotates .bak or consumes .bak.tmp. Preserve the original before replacing it.
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = verifiedTemporary(spec, target, config, current);
            if (primary.kind() == Kind.DAMAGED) {
                Path broken = preserveBroken(target, primary.bytes());
                reason += ". Original preserved at " + broken;
                if (Files.mismatch(target, broken) != -1) throw new IOException("Primary changed during recovery");
            } else if (!Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Primary appeared during recovery");
            }
            move.move(temporary, target);
            return new LoadResult(config, first ? Status.CREATED : Status.RECOVERED, reason + ". Saved " + target);
        } catch (Exception e) {
            return new LoadResult(config, Status.SAVE_FAILED, reason + " in memory. Recovery failed: " + e);
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    private static Path preserveBroken(Path target, byte[] bytes) throws IOException {
        // Match numbered copies even if an earlier one was moved. Never rely on a link to the primary.
        var names = Pattern.compile(Pattern.quote(target.getFileName() + ".broken") + "(?:\\.[1-9][0-9]*)?");
        try (var entries = Files.newDirectoryStream(target.getParent())) {
            for (Path path : entries) {
                if (!names.matcher(path.getFileName().toString()).matches()) continue;
                try {
                    if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) == bytes.length
                            && !Files.isSameFile(path, target) && Arrays.equals(bytes, Files.readAllBytes(path)))
                        return path;
                } catch (IOException | SecurityException ignored) { } // Cannot verify this copy.
            }
        } catch (IOException | DirectoryIteratorException | SecurityException ignored) { }
        // If no independent copy can be verified, preserve the bytes with CREATE_NEW.
        for (int n = 0; ; n++) {
            Path path = target.resolveSibling(target.getFileName() + ".broken" + (n == 0 ? "" : "." + n));
            try {
                writeForced(path, bytes, true);
                return path;
            } catch (java.nio.file.FileAlreadyExistsException ignored) { }
        }
    }

    private static Path verifiedTemporary(ForgeConfigSpec spec, Path target, CommentedConfig config, int current) throws IOException {
        Path temp = Files.createTempFile(target.getParent(), target.getFileName() + ".", ".tmp");
        try {
            writeForced(temp, new TomlWriter().writeToString(config).getBytes(StandardCharsets.UTF_8), false);
            var checked = new TomlParser().parse(Files.readString(temp));
            if (version(checked) != current || !spec.isCorrect(checked)) throw new IOException("Written config failed validation");
            return temp;
        } catch (Exception e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }

    private static int version(CommentedConfig config) throws IOException {
        Object raw = config.get("schema_version");
        if (raw == null) return 0;
        if (!(raw instanceof Integer || raw instanceof Long)) throw new IOException("Invalid schema_version");
        long value = ((Number) raw).longValue();
        if (value < 0 || value > Integer.MAX_VALUE) throw new IOException("Invalid schema_version");
        return (int) value;
    }
}
