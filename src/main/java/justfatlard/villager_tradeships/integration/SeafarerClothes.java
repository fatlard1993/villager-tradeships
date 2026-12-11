package justfatlard.villager_tradeships.integration;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.ship.Crew;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

import java.util.UUID;

/**
 * Sea clothes for the company aboard, when Pandorical is installed: a texture drawn over the villager's
 * own, so it is still a vanilla villager underneath and a client without Pandorical sees exactly that.
 *
 * <p>The captain wears the peaked cap and the reefer jacket; every other villager is dressed as one of
 * the sailors, picked from its UUID so the same hand wears the same thing every time it loads. The
 * wandering traders aboard go in a sea trader's coat and a broad hat. A villager's clothes are drawn
 * over its profession's robe, all but the badge on its belly, which still shows its level. The sheets
 * are drawn by {@code generate_seafarer_textures.py}.
 *
 * <p>Only reached behind an {@code isModLoaded} check: naming a Pandorical type anywhere else would
 * load it whether or not Pandorical is there.
 */
public final class SeafarerClothes {

	private SeafarerClothes() {}

	private static final Identifier CAPTAIN = texture("captain");
	private static final Identifier[] SAILORS = {
		texture("sailor_stripes"),
		texture("sailor_oilskin"),
		texture("sailor_knit"),
	};
	private static final Identifier TRADER = texture("sea_trader");

	public static void register() {
		// The client has to be handed the sheets, or there is nothing for it to draw.
		PandoricalApi.content().registerModAssets(VillagerTradeships.MOD_ID);

		// Pandorical keeps an overlay in memory and drops it when the entity unloads, so every load
		// says it again.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!Crew.isCrew(entity)) return;
			if (entity instanceof Villager) {
				dress(entity, Crew.isCaptain(entity) ? CAPTAIN : pick(SAILORS, entity.getUUID()));
			} else if (entity instanceof WanderingTrader) {
				dress(entity, TRADER);
			}
		});
	}

	private static void dress(Entity entity, Identifier clothes) {
		PandoricalApi.entityOverlays().set(entity, clothes);
	}

	private static Identifier pick(Identifier[] outfits, UUID uuid) {
		long bits = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
		return outfits[(int) Math.floorMod(bits ^ (bits >>> 32), (long) outfits.length)];
	}

	private static Identifier texture(String name) {
		return Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "textures/entity/crew/" + name + ".png");
	}
}
