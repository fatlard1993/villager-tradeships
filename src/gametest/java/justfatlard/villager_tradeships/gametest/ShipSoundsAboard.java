package justfatlard.villager_tradeships.gametest;

import java.util.List;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.integration.ShipSounds;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * The ship's ambience is heard aboard a generated ship while she stands where she was built, and not
 * once she has been christened and sailed away: Big Boats takes every block of her and leaves her
 * old spot empty water, while the world still remembers the structure there.
 *
 * <p>The ship is written through the piece worldgen uses and her start registered in the chunks the
 * way worldgen registers it, so the structure lookup finds her as it finds a generated one. Her
 * leaving is the footprint emptied, which is what Big Boats does to the blocks it takes to sea.
 *
 * <p>Only at the full test level ({@code -Ptest.level=full}): it builds a ship.
 */
public final class ShipSoundsAboard implements FabricClientGameTest {
	private static final long SEED = 20261220L;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runCommand("gamemode spectator @a");
			BlockPos origin = server.computeOnServer(s -> world.getConnection().getServerPlayer().blockPosition());
			BlockPos at = origin.above(4);

			BlockPos deck = server.computeOnServer(s -> launch(s.overworld(), at));
			context.waitTicks(5);
			if (!server.computeOnServer(s -> ShipSounds.aboard(s.overworld(), deck))) {
				throw new AssertionError("a trading ship standing where she was built is not heard aboard at " + deck.toShortString());
			}

			server.runOnServer(s -> sailAway(s.overworld(), at));
			context.waitTicks(5);
			if (server.computeOnServer(s -> ShipSounds.aboard(s.overworld(), deck))) {
				throw new AssertionError("a trading ship that has sailed away is still heard at her empty old spot, "
					+ deck.toShortString());
			}
		}
		// Closing a world still coming out of a pause deadlocks the harness's own tick lock.
		context.waitTicks(10);
	}

	private static TradeshipPiece piece(BlockPos at) {
		return new TradeshipPiece(ShipType.SLOOP, Berth.SEA, at, Rotation.NONE, SEED, Shipwright.draw(ShipType.SLOOP, SEED));
	}

	/** Writes the sloop and registers her start as worldgen would; returns a spot inside her. */
	private static BlockPos launch(ServerLevel level, BlockPos at) {
		TradeshipPiece piece = piece(at);
		BoundingBox box = piece.getBoundingBox();
		ChunkPos home = new ChunkPos(at.getX() >> 4, at.getZ() >> 4);
		piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
			RandomSource.create(SEED), BoundingBox.infinite(), home, at);

		Structure sloop = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValueOrThrow(ResourceKey.create(
			Registries.STRUCTURE, Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "sloop")));
		StructureStart start = new StructureStart(sloop, home, 0, new PiecesContainer(List.of(piece)));
		level.getChunk(home.x(), home.z()).setStartForStructure(sloop, start);
		for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
			for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
				level.getChunk(cx, cz).addReferenceForStructure(sloop, home.pack());
			}
		}
		return box.getCenter();
	}

	/** What Big Boats leaves when she undocks: her footprint emptied, the structure still on record. */
	private static void sailAway(ServerLevel level, BlockPos at) {
		BoundingBox box = piece(at).getBoundingBox();
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}
}
