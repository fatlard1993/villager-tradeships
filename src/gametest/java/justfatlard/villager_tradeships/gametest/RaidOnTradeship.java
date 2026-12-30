package justfatlard.villager_tradeships.gametest;

import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * A pirate raid on a tradeship with every mod that has a part in one. Only at the level made for it,
 * {@code -Ptest.level=raid}, where a mod left out is a failure and not a reason to skip.
 */
public final class RaidOnTradeship implements FabricClientGameTest {
	private static final List<String> NEEDED = List.of("pandorical", "block-cannon-justfatlard", "pillager-pirates-justfatlard",
		"big-boats-justfatlard", "village-quests-justfatlard");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"raid".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;
		List<String> missing = NEEDED.stream().filter(id -> !FabricLoader.getInstance().isModLoaded(id)).toList();
		if (!missing.isEmpty()) throw new AssertionError("raid: not tried, without " + missing);
		System.out.println("RAID begins, with " + NEEDED.stream().map(id -> id + " "
			+ FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getVersion().getFriendlyString()).toList());
		List<String> failed;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			failed = new PirateRaid(context, world).run();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("raid: Pillager Pirates has no attack to call", e);
		}
		// Closing a world still coming out of a pause deadlocks the harness's own tick lock.
		context.waitTicks(10);
		if (!failed.isEmpty()) throw new AssertionError("raid: " + String.join("; ", failed));
	}
}
