package com.pablo.tenseicraft.court;

import com.pablo.tenseicraft.entities.NpcSpellCasterHelper;
import com.pablo.tenseicraft.items.SpiritualSwordItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Estado de Erika compartido por todo el mundo (o servidor): hay una sola Erika, con un solo elemento, y su rango
 * avanza con el jugador más avanzado de la historia. Los demás protagonistas la encuentran tal como está.
 */
public class ErikaWorldData extends SavedData {

    private static final String KEY = "tenseicraft_erika";

    /** Caballera Mágica Inferior (amenaza C). */
    public static final int STAGE_INFERIOR = 0;
    /** Caballera Mágica Intermedia (amenaza A): tras su primer duelo de ascenso. */
    public static final int STAGE_INTERMEDIATE = 1;
    /** Etapa más alta que existe hoy. Si algún día la supera, sus primeros duelos los tomará otro caballero. */
    public static final int MAX_STAGE = STAGE_INTERMEDIATE;

    private String elementId = "";
    private int stage = STAGE_INFERIOR;

    public static ErikaWorldData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ErikaWorldData::new, ErikaWorldData::load), KEY);
    }

    public static ErikaWorldData load(CompoundTag tag, HolderLookup.Provider provider) {
        ErikaWorldData data = new ErikaWorldData();
        data.elementId = tag.getString("Element");
        data.stage = Math.max(STAGE_INFERIOR, Math.min(MAX_STAGE, tag.getInt("Stage")));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putString("Element", elementId);
        tag.putInt("Stage", stage);
        return tag;
    }

    /** Elemento de Erika: se sortea una vez por mundo y queda fijo para todos. */
    public SpiritualSwordItem.BladeElement getElement(ServerLevel level) {
        SpiritualSwordItem.BladeElement parsed = SpiritualSwordItem.BladeElement.byId(elementId);
        if (parsed == null || parsed == SpiritualSwordItem.BladeElement.NONE) {
            parsed = NpcSpellCasterHelper.pickRandomElement(level.getRandom());
            elementId = parsed.getId();
            setDirty();
        }
        return parsed;
    }

    public void setElement(SpiritualSwordItem.BladeElement element) {
        if (element == null || element == SpiritualSwordItem.BladeElement.NONE) return;
        elementId = element.getId();
        setDirty();
    }

    public int getStage() {
        return stage;
    }

    /** Solo avanza: la etapa la marca el protagonista más avanzado. */
    public boolean raiseStage(int newStage) {
        int clamped = Math.min(MAX_STAGE, newStage);
        if (clamped <= stage) return false;
        stage = clamped;
        setDirty();
        return true;
    }

    /** Solo para pruebas. */
    public void forceStage(int newStage) {
        stage = Math.max(STAGE_INFERIOR, Math.min(MAX_STAGE, newStage));
        setDirty();
    }
}
