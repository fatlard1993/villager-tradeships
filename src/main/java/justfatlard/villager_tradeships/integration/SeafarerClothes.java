package justfatlard.villager_tradeships.integration;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.ship.Crew;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;

import java.util.Map;

/**
 * Sea clothes for the company aboard, when Pandorical is installed: a texture drawn over the villager's
 * own, so it is still a vanilla villager underneath and a client without Pandorical sees exactly that.
 *
 * <p>The captain wears the peaked cap and the reefer jacket. Every other villager is dressed for the place
 * its profession fills aboard: the armorer as the master-at-arms, the butcher as the cook, the
 * cartographer as the navigator, and so on, one sheet to a profession, named for it. A profession with
 * no sheet, another mod's, goes as a plain sailor. The wandering traders aboard go in a sea trader's
 * coat and a broad hat. A villager's clothes are drawn
 * over its profession's robe, all but the badge on its belly, which still shows its level. The sheets
 * are drawn by {@code generate_seafarer_textures.py}.
 *
 * <p>Only reached behind an {@code isModLoaded} check: naming a Pandorical type anywhere else would
 * load it whether or not Pandorical is there.
 */
public final class SeafarerClothes {

	private SeafarerClothes() {}

	private static final Identifier CAPTAIN = texture("captain");
	private static final Identifier SAILOR = texture("sailor");
	private static final Identifier TRADER = texture("sea_trader");

	/** Every profession that signs on, with the sheet its hands wear. */
	private static final Map<ResourceKey<VillagerProfession>, Identifier> TRADES = Map.ofEntries(
		dressed(VillagerProfession.ARMORER),
		dressed(VillagerProfession.BUTCHER),
		dressed(VillagerProfession.CARTOGRAPHER),
		dressed(VillagerProfession.CLERIC),
		dressed(VillagerProfession.FARMER),
		dressed(VillagerProfession.FISHERMAN),
		dressed(VillagerProfession.FLETCHER),
		dressed(VillagerProfession.LEATHERWORKER),
		dressed(VillagerProfession.LIBRARIAN),
		dressed(VillagerProfession.MASON),
		dressed(VillagerProfession.SHEPHERD),
		dressed(VillagerProfession.TOOLSMITH),
		dressed(VillagerProfession.WEAPONSMITH));

	public static void register() {
		// The client has to be handed the sheets, or there is nothing for it to draw.
		PandoricalApi.content().registerModAssets(VillagerTradeships.MOD_ID);

		// Pandorical keeps an overlay in memory and drops it when the entity unloads, so every load
		// says it again.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!Crew.isCrew(entity)) return;
			if (entity instanceof Villager villager) {
				dress(entity, Crew.isCaptain(entity) ? CAPTAIN : clothes(villager));
			} else if (entity instanceof WanderingTrader) {
				dress(entity, TRADER);
			}
		});
	}

	private static void dress(Entity entity, Identifier clothes) {
		PandoricalApi.entityOverlays().set(entity, clothes);
	}

	private static Identifier clothes(Villager villager) {
		return villager.getVillagerData().profession().unwrapKey().map(SeafarerClothes::sheet).orElse(SAILOR);
	}

	/** The sheet a hand of this profession wears: its own, or a plain sailor's for one with none. */
	public static Identifier sheet(ResourceKey<VillagerProfession> profession) {
		return TRADES.getOrDefault(profession, SAILOR);
	}

	public static boolean ownClothes(ResourceKey<VillagerProfession> profession) {
		return TRADES.containsKey(profession);
	}

	private static Map.Entry<ResourceKey<VillagerProfession>, Identifier> dressed(ResourceKey<VillagerProfession> profession) {
		return Map.entry(profession, texture(profession.identifier().getPath()));
	}

	private static Identifier texture(String name) {
		return Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "textures/entity/crew/" + name + ".png");
	}
}
