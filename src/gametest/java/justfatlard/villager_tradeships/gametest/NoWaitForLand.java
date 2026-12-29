package justfatlard.villager_tradeships.gametest;

import justfatlard.villager_tradeships.integration.ShipSounds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/** A player standing where the land is still on its way is no reason for the server to stop and make it. */
public final class NoWaitForLand implements FabricClientGameTest {

	private static final int UNMADE = 100_000;

	/** Which structures stand somewhere is settled early in the making of land: waiting that far is waiting too. */
	private static boolean begun(ServerLevel level, BlockPos at) {
		try {
			var visible = ServerChunkCache.class.getDeclaredMethod("getVisibleChunkIfPresent", long.class);
			visible.setAccessible(true);
			ChunkStatus reached = ((ChunkHolder) visible.invoke(level.getChunkSource(), ChunkPos.containing(at).pack())).getLatestStatus();
			return reached != null && reached.isOrAfter(ChunkStatus.STRUCTURE_REFERENCES);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equals(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				ServerLevel level = player.level();
				Vec3 home = player.position();
				BlockPos far = player.blockPosition().offset(UNMADE, 0, 0);
				boolean made;
				try {
					player.setPos(Vec3.atBottomCenterOf(far));
					player.setOnGround(true);
					level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(far), 1);
					level.getChunkSource().tick(() -> false, false);
					if (!level.hasChunkAt(far) || begun(level, far)) throw new AssertionError("the land is not on its way, so this shows nothing");
					ShipSounds.aboard(level, far);
					made = begun(level, far);
				} finally {
					level.getChunkSource().removeTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(far), 1);
					player.setPos(home);
				}
				if (made) throw new AssertionError("the server stopped to make the land under a player");
			});
		}
		System.out.println("[villager-tradeships test] PASSED NoWaitForLand");
	}
}
