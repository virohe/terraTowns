package com.terraTowns.integration;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.starter.StarterHandler;
import com.cobblemon.mod.common.api.storage.player.GeneralPlayerData;
import com.cobblemon.mod.common.api.storage.player.PlayerInstancedDataStoreTypes;
import com.cobblemon.mod.common.config.starter.StarterCategory;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The first Pokemon comes from the Professor in play, not from Cobblemon's choose-your-starter
 * screen (user, 2026-12-06: "it should be a gameplay event rather than a selectable menu"). Wraps
 * Cobblemon's starter handler: every player's choice is locked as they join, so the screen and its
 * "press M" hint never show, and asking for the screen says where the starter comes from instead.
 * Right-clicking the Professor opens Cobblemon's starter screen ({@link #offer}), so the player
 * still chooses, but only once they've met the Professor. {@code /terraTowns claim-starter} gives
 * one without the Professor, for testing: random from the lists, or a named species.
 *
 * <p>Only touched when Cobblemon's starter API is there ({@link Integrations#COBBLEMON_STARTERS}).</p>
 */
public final class ProfessorStarter implements StarterHandler {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** A starter that isn't on Cobblemon's starter lists arrives at the lists' usual level. */
    private static final int LEVEL = 5;

    private final StarterHandler inner;

    private ProfessorStarter(StarterHandler inner) {
        this.inner = inner;
    }

    /** Puts the gate in front of whatever starter handler Cobblemon has (once per server start). */
    public static void install() {
        StarterHandler current = Cobblemon.INSTANCE.getStarterHandler();
        if (current instanceof ProfessorStarter) return;
        Cobblemon.INSTANCE.setStarterHandler(new ProfessorStarter(current));
        LOGGER.info("[starter] starters come from the Professor: Cobblemon's starter screen is off");
    }

    @Override
    public List<StarterCategory> getStarterList(ServerPlayer player) {
        return inner.getStarterList(player);
    }

    @Override
    public void handleJoin(ServerPlayer player) {
        inner.handleJoin(player);
        lock(player);
    }

    @Override
    public void requestStarterChoice(ServerPlayer player) {
        GeneralPlayerData d = data(player);
        if (d.getStarterSelected() || !d.getStarterLocked()) {
            inner.requestStarterChoice(player); // "already chosen", or the Professor has opened the choice
            return;
        }
        player.sendSystemMessage(Component.literal("Your first Pokémon comes from the Professor.")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void chooseStarter(ServerPlayer player, String categoryName, int index) {
        inner.chooseStarter(player, categoryName, index); // refused while locked, as Cobblemon does
    }

    /**
     * The Professor's offer: unlocks the player's starter choice and opens Cobblemon's own starter
     * screen. Returns false if they already have a starter. Closing the screen without choosing
     * leaves the choice open (M reopens it) until they next join, when it locks again.
     */
    public static boolean offer(ServerPlayer player) {
        GeneralPlayerData d = data(player);
        if (d.getStarterSelected()) return false;
        d.setStarterLocked(false);
        save(d);
        d.sendToPlayer(player);
        Cobblemon.INSTANCE.getStarterHandler().requestStarterChoice(player);
        return true;
    }

    /** Locks the starter choice of a player who has none, and tells their client. */
    public static void lock(ServerPlayer player) {
        GeneralPlayerData d = data(player);
        if (d.getStarterSelected() || (d.getStarterLocked() && d.getStarterPrompted())) return;
        d.setStarterLocked(true);
        d.setStarterPrompted(true);
        save(d);
        d.sendToPlayer(player);
    }

    /**
     * Gives the player their starter: {@code random} picks from Cobblemon's starter lists; a name
     * picks that species, from the lists if it's there (with its list's settings), else at level 5.
     * Returns null on success, else why not.
     */
    @Nullable
    public static String claim(ServerPlayer player, String which) {
        GeneralPlayerData d = data(player);
        if (d.getStarterSelected()) return player.getGameProfile().getName() + " already has a starter";
        StarterHandler handler = Cobblemon.INSTANCE.getStarterHandler();
        List<StarterCategory> lists = handler.getStarterList(player);
        String category = null;
        int index = -1;
        if (which.equalsIgnoreCase("random")) {
            List<int[]> all = new ArrayList<>();
            for (int c = 0; c < lists.size(); c++) {
                for (int i = 0; i < lists.get(c).getPokemon().size(); i++) all.add(new int[]{c, i});
            }
            if (all.isEmpty()) return "Cobblemon has no starter lists to pick from";
            int[] pick = all.get(player.getRandom().nextInt(all.size()));
            category = lists.get(pick[0]).getName();
            index = pick[1];
        } else {
            String want = bare(which);
            for (StarterCategory c : lists) {
                List<PokemonProperties> mons = c.getPokemon();
                for (int i = 0; i < mons.size() && category == null; i++) {
                    if (want.equals(bare(mons.get(i).getSpecies()))) {
                        category = c.getName();
                        index = i;
                    }
                }
            }
        }
        if (category != null) {
            d.setStarterLocked(false);
            handler.chooseStarter(player, category, index);
            if (!d.getStarterSelected()) {
                lock(player);
                return "Cobblemon refused the starter";
            }
            return null;
        }
        if (PokemonSpecies.getByName(bare(which)) == null) return "No Pokémon called " + which;
        Pokemon mon = PokemonProperties.Companion.parse(bare(which)).create(player);
        mon.setLevel(LEVEL);
        if (!Cobblemon.INSTANCE.getStorage().getParty(player).add(mon)) return "Couldn't add it to the party";
        d.setStarterSelected(true);
        d.setStarterLocked(true);
        d.setStarterUUID(mon.getUuid());
        save(d);
        d.sendToPlayer(player);
        return null;
    }

    /** Species names to suggest: Cobblemon's starter lists. */
    public static List<String> starterNames(ServerPlayer player) {
        List<String> out = new ArrayList<>();
        for (StarterCategory c : Cobblemon.INSTANCE.getStarterHandler().getStarterList(player)) {
            for (PokemonProperties p : c.getPokemon()) {
                String s = p.getSpecies();
                if (s != null && !out.contains(bare(s))) out.add(bare(s));
            }
        }
        return out;
    }

    private static String bare(String species) {
        String s = species == null ? "" : species.toLowerCase(Locale.ROOT).trim();
        return s.substring(s.indexOf(':') + 1);
    }

    private static GeneralPlayerData data(ServerPlayer player) {
        return Cobblemon.INSTANCE.getPlayerDataManager().getGenericData(player);
    }

    private static void save(GeneralPlayerData d) {
        Cobblemon.INSTANCE.getPlayerDataManager().saveSingle(d, PlayerInstancedDataStoreTypes.INSTANCE.getGENERAL());
    }
}
