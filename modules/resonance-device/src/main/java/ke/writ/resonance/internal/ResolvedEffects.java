package ke.writ.resonance.internal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.ForgeRegistries;

/** Resolves every entry before the caller applies or displays any configured effect. */
record ResolvedEffects(List<Entry> entries, String error) {
    record Entry(EffectSpec spec, MobEffect effect) {
    }

    static ResolvedEffects resolve(List<EffectSpec> specs) {
        List<Entry> entries = new ArrayList<>(specs.size());
        for (EffectSpec spec : specs) {
            MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(spec.id());
            if (effect == null) {
                return new ResolvedEffects(List.of(), "unregistered effect id: " + spec.id());
            }
            entries.add(new Entry(spec, effect));
        }
        return new ResolvedEffects(List.copyOf(entries), null);
    }
}
