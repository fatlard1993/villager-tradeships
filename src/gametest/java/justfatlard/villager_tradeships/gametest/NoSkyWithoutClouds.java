package justfatlard.villager_tradeships.gametest;

import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.worldgen.CloudLayer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

import java.util.Set;
import java.util.TreeSet;

/**
 * Without Cloud Kingdoms the world is the one this mod always made: the four ships at sea, their one
 * structure set, and the sea trader's stock, with nothing of a skyship registered to generate or sell.
 *
 * <p>Runs where Cloud Kingdoms is not loaded, which is this mod's own run; {@link SkyshipAloft} is the
 * other half, and runs where it is.
 */
public final class NoSkyWithoutClouds implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;
		if (FabricLoader.getInstance().isModLoaded("cloud-kingdoms-justfatlard")) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runOnServer(s -> {
				same("structures", Set.of("sloop", "cog", "caravel", "carrack"), ours(s, Registries.STRUCTURE));
				same("structure sets", Set.of("tradeships"), ours(s, Registries.STRUCTURE_SET));
				same("trade sets", Set.of("sea_trader/buying", "sea_trader/goods", "sea_trader/rare"), ours(s, Registries.TRADE_SET));
				Set<String> sky = ours(s, Registries.VILLAGER_TRADE);
				sky.removeIf(trade -> !trade.startsWith("sky_trader/"));
				same("sky trades", Set.of(), sky);
				if (CloudLayer.cloud() != null) throw new AssertionError("there is cloud to lie in with no Cloud Kingdoms");
			});
		}
		context.waitTicks(10);
	}

	private static <T> Set<String> ours(MinecraftServer server, ResourceKey<? extends Registry<T>> registry) {
		Set<String> ours = new TreeSet<>();
		server.registryAccess().lookupOrThrow(registry).listElementIds()
			.filter(key -> key.identifier().getNamespace().equals(VillagerTradeships.MOD_ID))
			.forEach(key -> ours.add(key.identifier().getPath()));
		return ours;
	}

	private static void same(String what, Set<String> wanted, Set<String> found) {
		if (!wanted.equals(found)) throw new AssertionError("without Cloud Kingdoms the " + what + " are " + found + ", not " + wanted);
	}
}
