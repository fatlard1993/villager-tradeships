package justfatlard.villager_tradeships.gametest;

import com.mojang.datafixers.util.Pair;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.CloudLayer;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A skyship as the world makes one: found by the search a player's {@code /locate} runs, generated with
 * the land under her, and then held to what she promises. She hangs in cloud of her own clear of every
 * island, her trader sells the sky's goods, her company is still aboard after a day and a night, and
 * with Big Boats she is christened, climbs out of her cloud and sails.
 *
 * <p>Runs where Cloud Kingdoms is loaded beside this mod, as {@code runClientGameTest
 * -Ptest.level=full -Paloft} and the whole suite's run load it.
 */
public final class SkyshipAloft implements FabricClientGameTest {

	private static final String SEED = "20261224";
	/** How many places in the world a skyship might be are tried against the islands, each way from the middle. */
	private static final int CELLS = 9;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;
		if (!FabricLoader.getInstance().isModLoaded("cloud-kingdoms-justfatlard")) return;

		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(creation -> {
			creation.setSeed(SEED);
			creation.setAllowCommands(true);
		}).create()) {
			TestServerContext server = world.getServer();
			server.runCommand("gamerule spectators_generate_chunks true");
			server.runCommand("gamemode spectator @a");
			server.runOnServer(s -> clearOfIslands(s.overworld()));

			BlockPos found = server.computeOnServer(s -> locate(s.overworld()));
			server.runCommand("tp @a %d 215 %d".formatted(found.getX(), found.getZ()));
			context.waitTicks(20);
			server.runOnServer(s -> hangsInHerCloud(s.overworld(), found));
			context.waitTicks(20);
			server.runOnServer(s -> crewed(s.overworld(), found));

			aDayAndANight(context, server, found);
			server.runOnServer(s -> crewed(s.overworld(), found));

			if (FabricLoader.getInstance().isModLoaded("big-boats-justfatlard")) SkyshipSails.away(context, world, found);
			server.runOnServer(s -> cost(s.overworld(), found));
		}
		context.waitTicks(10);
	}

	static Holder<Structure> skyship(ServerLevel level) {
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE,
			Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "skyship")));
	}

	/** The middle of the nearest skyship's chunk. */
	static BlockPos locate(ServerLevel level) {
		Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
			.findNearestMapStructure(level, HolderSet.direct(skyship(level)), BlockPos.ZERO, 4, false);
		check(found != null, "no skyship to be found with Cloud Kingdoms installed");
		return new ChunkPos(found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4).getMiddleBlockPosition(CloudLayer.HEIGHT + 1);
	}

	static StructureStart start(ServerLevel level, BlockPos at) {
		StructureStart start = level.getChunk(at.getX() >> 4, at.getZ() >> 4).getStartForStructure(skyship(level).value());
		check(start != null && !start.getPieces().isEmpty(), "the ship located at " + at.toShortString() + " is not there");
		return start;
	}

	/** Every place the world would put one, against every place it would put an island, by the game's own answer. */
	private static void clearOfIslands(ServerLevel level) {
		var generator = level.getChunkSource().getGenerator();
		var state = level.getChunkSource().getGeneratorState();
		var sets = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
		Identifier island = Identifier.parse("cloud-kingdoms-justfatlard:cloud_kingdom");
		List<StructureSet> islands = sets.listElements().map(Holder::value).filter(set -> set.structures().stream().anyMatch(entry ->
			island.equals(BuiltInRegistries.STRUCTURE_TYPE.getKey(entry.structure().value().type())))).toList();
		check(islands.size() >= 7, "only " + islands.size() + " sets of islands to stay clear of");
		var spread = (RandomSpreadStructurePlacement) sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET,
			Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "skyships"))).value().placement();

		var climate = state.randomState().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
		int raised = 0;
		int refused = 0;
		long spent = 0;
		for (int cx = -CELLS; cx <= CELLS; cx++) {
			for (int cz = -CELLS; cz <= CELLS; cz++) {
				ChunkPos chunk = spread.getPotentialStructureChunk(level.getSeed(), cx * spread.spacing(), cz * spread.spacing());
				Holder<Structure> skyship = skyship(level);
				long before = System.nanoTime();
				StructureStart start = skyship.value().generate(skyship, level.dimension(), level.registryAccess(), generator,
					generator.getBiomeSource(), climate, state.randomState(), level.getServer().getStructureTemplateManager(),
					level.getSeed(), chunk, level, biome -> true);
				spent += System.nanoTime() - before;
				if (start == null || start.getPieces().isEmpty()) {
					refused++;
					continue;
				}
				raised++;
				BoundingBox box = start.getBoundingBox();
				for (int dx = -8; dx <= 8; dx++) {
					for (int dz = -8; dz <= 8; dz++) {
						for (StructureSet set : islands) {
							if (!set.placement().isStructureChunk(state, chunk.x() + dx, chunk.z() + dz)) continue;
							BlockPos middle = new ChunkPos(chunk.x() + dx, chunk.z() + dz).getMiddleBlockPosition(CloudLayer.HEIGHT);
							BoundingBox reach = new BoundingBox(middle).inflatedBy(CloudLayer.ISLAND_REACH);
							check(!reach.intersects(box), "a skyship at " + chunk + " touches the island at " + middle.toShortString());
						}
					}
				}
			}
		}
		System.out.printf("[skyship] %d raised, %d turned down, %.2f ms each to decide%n", raised, refused, spent / 1e6 / (raised + refused));
		check(raised > refused, raised + " ships raised and " + refused + " turned down");
		check(refused > 0, "nowhere was turned down, so nothing was kept clear of");
	}

	private static void hangsInHerCloud(ServerLevel level, BlockPos at) {
		StructureStart start = start(level, at);
		TradeshipPiece piece = (TradeshipPiece) start.getPieces().getFirst();
		check(piece.berth() == Berth.SKY, "a ship aloft berthed at " + piece.berth());
		Blueprint plan = Shipwright.draw(ShipType.CARAVEL, Berth.SKY, piece.seed());
		BlockState cloud = CloudLayer.cloud();
		int clouds = 0;
		int wood = 0;
		BoundingBox box = start.getBoundingBox();
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState state = level.getBlockState(pos);
			if (state == cloud) {
				clouds++;
				check(pos.getY() >= CloudLayer.HEIGHT, "cloud at " + pos.toShortString() + " will float up into the hull");
			} else if (!state.isAir()) {
				wood++;
			}
		}
		long drawn = plan.blocks().values().stream().filter(state -> !state.isAir()).count();
		check(clouds == plan.cloud().size(), clouds + " blocks of cloud round her of the " + plan.cloud().size() + " drawn");
		// The helm is the one block the plan leaves to the piece.
		check(wood >= drawn && wood <= drawn + 1, wood + " blocks of ship stand of the " + drawn + " drawn");
	}

	/**
	 * The world's own ticks, run on the server in strides: the test kit holds the server to a tick a frame,
	 * and {@code /tick sprint} with it. The clock is the server's, so it is moved on beside them.
	 */
	private static void aDayAndANight(ClientGameTestContext context, TestServerContext server, BlockPos at) {
		int stride = 500;
		long began = System.nanoTime();
		server.runOnServer(s -> s.getPlayerList().setSimulationDistance(4));
		server.runCommand("time set noon");
		context.waitTicks(5);
		int youngest = server.computeOnServer(s -> age(s.overworld(), at));
		for (int lived = 0; lived < 24000; lived += stride) {
			server.runOnServer(s -> {
				for (int tick = 0; tick < stride; tick++) s.overworld().tick(() -> false);
			});
			server.runCommand("time add " + stride);
			context.waitTick();
		}
		int lived = server.computeOnServer(s -> age(s.overworld(), at)) - youngest;
		System.out.printf("[skyship] the crew lived %d ticks in %d s%n", lived, (System.nanoTime() - began) / 1_000_000_000L);
		check(lived >= 24000, "the crew lived only " + lived + " ticks of the day and night");
	}

	private static int age(ServerLevel level, BlockPos at) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(64, 250, 64), Crew::isCrew).stream()
			.mapToInt(hand -> hand.tickCount).min().orElseThrow(() -> new AssertionError("nobody is left aboard"));
	}

	/** Every hand she was drawn with is alive, tagged for the sky and standing on her deck, not on the cloud or gone. */
	private static void crewed(ServerLevel level, BlockPos at) {
		TradeshipPiece piece = (TradeshipPiece) start(level, at).getPieces().getFirst();
		int drawn = Shipwright.draw(ShipType.CARAVEL, Berth.SKY, piece.seed()).crew().size();
		List<LivingEntity> hands = level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(64, 250, 64), Crew::isCrew);
		check(hands.size() == drawn, hands.size() + " hands aboard of the " + drawn + " drawn, at day time " + level.getOverworldClockTime());
		int traders = 0;
		for (LivingEntity hand : hands) {
			check(hand.getY() >= at.getY() + ShipType.CARAVEL.deck + 0.9,
				hand.getType() + " has left the deck for " + hand.blockPosition().toShortString());
			check(Crew.isAloft(hand), hand.getType() + " does not know it is aloft");
			if (hand instanceof WanderingTrader trader) {
				traders++;
				sellsTheSky(trader);
			}
		}
		check(traders > 0, "no trader aboard");
	}

	private static void sellsTheSky(WanderingTrader trader) {
		Item cloud = BuiltInRegistries.ITEM.getValue(Identifier.parse("cloud-kingdoms-justfatlard:cloud"));
		Item bean = BuiltInRegistries.ITEM.getValue(Identifier.parse("cloud-kingdoms-justfatlard:magic_bean"));
		Set<Item> sundries = Set.of(Items.FIREWORK_ROCKET, Items.FEATHER, Items.SPYGLASS, cloud, bean, Items.EMERALD);
		Set<Item> missing = new HashSet<>(Set.of(Items.WIND_CHARGE, Items.BREEZE_ROD, Items.PHANTOM_MEMBRANE));
		for (MerchantOffer offer : trader.getOffers()) {
			Item sold = offer.getResult().getItem();
			check(missing.remove(sold) || sundries.contains(sold), "a sky trader sells " + sold);
		}
		check(missing.isEmpty(), "a sky trader has no " + missing);
		check(trader.getDespawnDelay() == 0, "a sky trader will leave");
	}

	/** What each chunk she crosses pays to have her in it. Printed to be read: a time is no thing to fail on. */
	private static void cost(ServerLevel level, BlockPos at) {
		StructureStart start = start(level, at);
		BoundingBox box = start.getBoundingBox();
		int chunks = 0;
		double worst = 0;
		double total = 0;
		for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
			for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
				ChunkPos chunk = new ChunkPos(cx, cz);
				BoundingBox slice = new BoundingBox(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(),
					chunk.getMaxBlockX(), level.getMaxY(), chunk.getMaxBlockZ());
				long before = System.nanoTime();
				start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1), slice, chunk);
				double ms = (System.nanoTime() - before) / 1e6;
				chunks++;
				total += ms;
				worst = Math.max(worst, ms);
			}
		}
		System.out.printf("[skyship] written over %d chunks: %.1f ms in all, %.1f ms the dearest%n", chunks, total, worst);
	}

	static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
