package com.pablo.tenseicraft.client.gui;

import com.pablo.tenseicraft.entities.ShadowCloneEntity;
import com.pablo.tenseicraft.entities.ShadowSummonEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Recolecta en cliente las mascotas e invocaciones activas (invocaciones sombrías,
 * animales domesticados, clones y espíritus de espada) agrupadas por dueño para
 * mostrarlas al estilo WoW/MMORPG en el HUD y el submenú de la Party.
 */
public final class ClientPartyPets {

    public record PetInfo(
            UUID entityUuid,
            UUID ownerUuid,
            String name,
            float health,
            float maxHealth,
            int remainingTicks,
            int maxDurationTicks,
            boolean shadowSummon
    ) {
        public float healthRatio() {
            return maxHealth > 0.0F ? Math.max(0.0F, Math.min(1.0F, health / maxHealth)) : 0.0F;
        }

        public boolean isTimed() {
            return maxDurationTicks > 0 && remainingTicks > 0;
        }

        public float durationRatio() {
            return maxDurationTicks > 0 ? Math.max(0.0F, Math.min(1.0F, (float) remainingTicks / (float) maxDurationTicks)) : 0.0F;
        }

        public int remainingSeconds() {
            return Math.max(1, (remainingTicks + 19) / 20);
        }
    }

    private ClientPartyPets() {}

    public static Map<UUID, List<PetInfo>> collectByOwners(Minecraft mc, Set<UUID> ownerUuids) {
        Map<UUID, List<PetInfo>> map = new LinkedHashMap<>();
        if (mc == null || mc.level == null || ownerUuids == null || ownerUuids.isEmpty()) {
            return map;
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !living.isAlive()) continue;

            UUID owner = null;
            int remTicks = 0;
            int maxTicks = 0;
            boolean shadow = false;

            if (living instanceof ShadowSummonEntity sum) {
                if (sum.isHostileShadow()) continue;
                owner = sum.getOwnerUUID();
                remTicks = sum.getRemainingTicks();
                maxTicks = sum.getMaxDurationTicks();
                shadow = true;
            } else if (living instanceof TamableAnimal tame && tame.isTame()) {
                owner = tame.getOwnerUUID();
            } else if (living instanceof ShadowCloneEntity clone) {
                owner = clone.getOwnerUuid();
                shadow = true;
            }

            if (owner != null && ownerUuids.contains(owner)) {
                map.computeIfAbsent(owner, k -> new ArrayList<>()).add(new PetInfo(
                        living.getUUID(),
                        owner,
                        living.getDisplayName().getString(),
                        living.getHealth(),
                        living.getMaxHealth(),
                        remTicks,
                        maxTicks,
                        shadow
                ));
            }
        }
        return map;
    }
}
