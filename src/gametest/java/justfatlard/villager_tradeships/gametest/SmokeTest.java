package justfatlard.villager_tradeships.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/**
 * This mod loads, its mixins bind, and a world comes up with it installed.
 *
 * <p>The showcase used to be the only test here, and so the only thing that ever brought a world up
 * with this mod in it. It builds its scene only for a pictures run now, so this is what an
 * ordinary run reaches a world with. Written out rather than using Pandorical's harness, because
 * this mod does not depend on Pandorical.
 */
public final class SmokeTest implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded("villager-tradeships-justfatlard")) {
			throw new AssertionError("villager-tradeships-justfatlard is not loaded: the test is testing nothing");
		}

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			// Long enough for anything that registers on join to have thrown if it was going to.
			context.waitTicks(60);
		}
		// Closing a world still coming out of a pause deadlocks the harness's own tick lock.
		context.waitTicks(10);
	}
}
