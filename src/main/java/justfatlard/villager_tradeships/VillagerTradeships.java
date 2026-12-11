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
		LOGGER.info("Villager Tradeships loaded");
	}
}
