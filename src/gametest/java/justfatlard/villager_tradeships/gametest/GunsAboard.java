package justfatlard.villager_tradeships.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * A cog with Block Cannon beside her, and without it. Which of the two a run was is the first thing it
 * says, so a run meant to have the guns cannot pass by not finding them.
 *
 * <p>She lies in a tank of deep water built on flat land, with a stone quay to the west for whatever comes
 * at her. Every check is made even when one before it fails, and each says so when it passes.
 *
 * <p>Only at the full test level ({@code -Ptest.level=full}).
 */
public final class GunsAboard implements FabricClientGameTest {
	private static final int DEEP = 5;
	private static final long SEED = 7;

	ClientGameTestContext context;
	TestSingleplayerContext world;
	/** On the quay, level with the water's top. Its edge is ten blocks east of here, the ship's side thirteen beyond. */
	BlockPos quay;
	BlockPos berth;
	final Blueprint plan = Shipwright.draw(ShipType.COG, SEED);
	private final List<String> failed = new ArrayList<>();
	private int passed;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;
		boolean guns = FabricLoader.getInstance().isModLoaded("block-cannon-justfatlard");
		System.out.println("TRADESHIPS with Block Cannon: " + guns + ", with Big Boats: " + FabricLoader.getInstance().isModLoaded("big-boats-justfatlard"));
		this.context = context;
		passed = 0;
		failed.clear();
		try (TestSingleplayerContext made = context.worldBuilder().create()) {
			world = made;
			world.getConnection().waitForChunksRender();
			for (String each : List.of("gamerule spawn_mobs false", "time set noon", "difficulty normal", "gamemode creative @a")) world.getServer().runCommand(each);
			launch();
			if (guns) new Defence(this).run();
			else plain();
		}
		// Closing a world still coming out of a pause deadlocks the harness's own tick lock.
		context.waitTicks(10);
		System.out.println("TRADESHIPS " + passed + " passed, " + failed.size() + " failed");
		if (passed + failed.size() < (guns ? 13 : 2)) failed.add("only " + (passed + failed.size()) + " checks ran");
		if (!failed.isEmpty()) throw new AssertionError("tradeships: " + String.join("; ", failed));
	}

	/** Without Block Cannon she has her rails and nothing else changes. */
	private void plain() {
		check("a ship knows where her guns would go", plan.guns().size() == 2, plan.guns().size() + " places");
		check("without Block Cannon her rail is whole there", get(level -> plan.guns().stream()
			.allMatch(gun -> level.getBlockState(aboard(gun.pos())).getBlock() instanceof FenceBlock)), "there is a gap in it");
	}

	/** Water five deep over a floor, a stone quay along its west side, and the cog afloat in it. */
	private void launch() {
		run(level -> {
			BlockPos ground = world.getConnection().getServerPlayer().blockPosition();
			quay = ground.offset(0, DEEP, 0);
			for (BlockPos at : BlockPos.betweenClosed(ground.offset(-24, 0, -20), ground.offset(44, DEEP - 1, 20))) {
				int x = at.getX() - ground.getX();
				boolean wall = x <= 10 || x == 44 || Math.abs(at.getZ() - ground.getZ()) == 20 || at.getY() == ground.getY();
				level.setBlock(at, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			world.getConnection().getServerPlayer().teleportTo(quay.getX() + 0.5, quay.getY(), quay.getZ() + 12.5);
			berth = quay.offset(26, -1, 0);
			new TradeshipPiece(ShipType.COG, Berth.SEA, berth, Rotation.NONE, SEED, plan).postProcess(level, level.structureManager(),
				level.getChunkSource().getGenerator(), RandomSource.create(SEED), BoundingBox.infinite(), ChunkPos.containing(berth), berth);
		});
		context.waitTicks(20);
	}

	/** Where a block of her plan stands. */
	BlockPos aboard(BlockPos local) {
		return TradeshipPiece.toWorld(berth, Rotation.NONE, ShipType.COG, local);
	}

	void check(String name, boolean held, String otherwise) {
		System.out.println((held ? "PASS tradeships: " : "FAIL tradeships: ") + name + (held ? "" : " (" + otherwise + ")"));
		if (held) passed++;
		else failed.add(name + " (" + otherwise + ")");
	}

	@FunctionalInterface
	interface OnLevel {
		void run(ServerLevel level);
	}

	void run(OnLevel what) {
		world.getServer().runOnServer(server -> what.run(server.overworld()));
	}

	<T> T get(Function<ServerLevel, T> what) {
		return world.getServer().computeOnServer(server -> what.apply(server.overworld()));
	}

	/** Waits until this holds, twenty ticks at a time. Whether it came to. */
	boolean until(int ticks, Function<ServerLevel, Boolean> what) {
		for (int waited = 0; waited < ticks; waited += 20) {
			if (get(what)) return true;
			context.waitTicks(20);
		}
		return get(what);
	}
}
