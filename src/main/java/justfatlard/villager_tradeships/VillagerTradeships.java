package justfatlard.villager_tradeships;

import justfatlard.villager_tradeships.worldgen.ShipStructureRegistration;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VillagerTradeships implements ModInitializer {

	public static final String MOD_ID = "villager-tradeships-justfatlard";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ShipStructureRegistration.register();
		// Optional: the crew's sea clothes and the ship's creaks need Pandorical, on the server and on
		// the client. Without it the crew are plain villagers, and nothing else changes.
		if (FabricLoader.getInstance().isModLoaded("pandorical")) {
			justfatlard.villager_tradeships.integration.SeafarerClothes.register();
			justfatlard.villager_tradeships.integration.ShipSounds.register();
		}
		// Optional: with Village Quests a ship's bell is a ship's company rather than a village, with
		// its own name and work, and its captain has things to say. One from before it knew about
		// ships has none of that to offer, and the ships sail on as villages there.
		if (FabricLoader.getInstance().isModLoaded("village-quests-justfatlard")) {
			try {
				justfatlard.villager_tradeships.integration.ShipsCompany.register();
			} catch (LinkageError e) {
				LOGGER.warn("Village Quests is too old to know a ship from a village; update it for the ship's company: {}", e.toString());
			}
		}
		// Optional: with Block Cannon newly made ships have guns, and their crews defend them.
		if (FabricLoader.getInstance().isModLoaded("block-cannon-justfatlard")) {
			TradeshipRules.register();
			justfatlard.villager_tradeships.integration.ShipGuns.register();
		}
		LOGGER.info("Villager Tradeships loaded");
	}
}
