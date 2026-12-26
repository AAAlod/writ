package ke.writ;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.*;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

/** Filtered Writ resources in pack order (lowest first). No pack handles escape the reload. */
final class WritResources {
    private static final FileToIdConverter FILES = FileToIdConverter.json("writs");
    private static final Gson GSON = new Gson();

    record Origin(ResourceLocation file, String pack, int layer, String error) { }
    // Confined to one reload. A hidden file is opened only if resolution reaches it.
    static final class Layer {
        private final Resource resource;
        private Origin origin;
        private JsonElement json;

        Layer(ResourceLocation file, Resource resource, int index) {
            this.resource = resource;
            origin = new Origin(file, resource.sourcePackId(), index, null);
        }

        Origin origin() { return origin; }

        JsonElement read() {
            if (json != null || origin.error() != null) return json;
            try (var reader = resource.openAsReader()) {
                json = GsonHelper.fromJson(GSON, reader, JsonElement.class);
                if (json == null) throw new JsonParseException("Empty JSON");
            } catch (IOException | JsonParseException | IllegalArgumentException e) {
                origin = new Origin(origin.file(), origin.pack(), origin.layer(), e.toString());
                json = null;
            }
            return json;
        }
    }

    record Prepared(Map<ResourceLocation, List<Layer>> stacks) {
        // Preserve the 1.3.1 winner, including when the winning file cannot be read.
        Map<ResourceLocation, JsonElement> winners() {
            var result = new HashMap<ResourceLocation, JsonElement>();
            stacks.forEach((id, stack) -> {
                var top = stack.get(stack.size() - 1);
                var json = top.read();
                if (json != null) result.put(id, json);
                else Writ.LOG.error("Cannot read Writ resource {}: {}", id, top.origin());
            });
            return result;
        }

        Map<ResourceLocation, List<Origin>> origins() {
            var result = new HashMap<ResourceLocation, List<Origin>>();
            stacks.forEach((id, stack) -> result.put(id, stack.stream().map(Layer::origin).toList()));
            return Map.copyOf(result);
        }
    }

    static Prepared prepare(ResourceManager manager) {
        var stacks = new TreeMap<ResourceLocation, List<Layer>>();
        FILES.listMatchingResourceStacks(manager).forEach((file, resources) -> {
            if (resources.isEmpty()) return;
            var id = FILES.fileToId(file);
            String path = id.getPath();
            boolean layered = path.startsWith("presets/") || path.startsWith("loot/pools/")
                    || path.startsWith("loot/sources/") || path.startsWith("loot/bosses/")
                    || path.startsWith("hero_gifts/");
            var layers = new ArrayList<Layer>();
            for (int i = layered ? 0 : resources.size() - 1; i < resources.size(); i++)
                layers.add(new Layer(file, resources.get(i), i + 1));
            layers.get(layers.size() - 1).read();
            stacks.put(id, List.copyOf(layers));
        });
        return new Prepared(Collections.unmodifiableMap(stacks));
    }
}
