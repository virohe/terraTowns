package com.terraTowns.npc;

import com.terraTowns.TerraTowns;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The Professor NPC that lives in the starting hamlet.
 *
 * <p>On first interaction the Professor gives the player their first Pokeball and the
 * starter exposition. There is exactly one "first" Professor (the one in the spawn
 * hamlet); additional Professors may exist in other hamlets as flavour.</p>
 *
 * <p>Like {@link com.terraTowns.gym.GymLeaderEntity} this extends {@link Villager} to
 * inherit settlement/AI behaviour. The starter-gift logic is one-shot per player and
 * is tracked via player data (TODO 0.1), not on the entity, so it survives the entity
 * being killed/replaced.</p>
 */
public class ProfessorEntity extends Villager {

    /** Persistent-data key (on the <em>player</em>) marking the one-shot starter gift. */
    private static final String GIFT_TAG = "terra_towns.receivedStarterGift";

    public ProfessorEntity(EntityType<? extends Villager> entityType, Level level) {
        super(entityType, level);
    }

    /**
     * The Professor's starter gift. With Cobblemon, this opens Cobblemon's starter screen so the
     * player chooses (Cobblemon's own data says whether they already have one, so closing the
     * screen and coming back works). Without it, a one-shot flag on the player's persistent data,
     * which survives the Professor being killed or replaced.
     *
     * @return true if the gift was offered this call; false if the player already has it.
     */
    public boolean tryGiveStarterGift(Player player) {
        if (com.terraTowns.integration.Integrations.COBBLEMON_STARTERS
                && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            return com.terraTowns.integration.ProfessorStarter.offer(sp);
        }
        var data = player.getPersistentData();
        if (data.getBoolean(GIFT_TAG)) {
            return false;
        }
        data.putBoolean(GIFT_TAG, true);
        return true;
    }
}
