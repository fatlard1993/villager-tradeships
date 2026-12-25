package justfatlard.villager_tradeships.gametest;

import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Set;

/**
 * A carrack put to sea through the piece worldgen uses, and its company checked as a player finds it:
 * every villager at its drawn level with the trades of every level up to it, and the wandering traders
 * staying for good, with sea stock to sell.
 *
 * <p>Only at the full test level ({@code -Ptest.level=full}): it builds a sea and a ship, which a smoke
 * run has no time for.
 */
public final class CrewAboard implements FabricClientGameTest {

	private static final long SEED = 20261211L;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!"full".equalsIgnoreCase(System.getProperty("pandorical.test.level", "smoke"))) return;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			BlockPos origin = server.computeOnServer(s -> world.getConnection().getServerPlayer().blockPosition());
			int x = origin.getX();
			int y = origin.getY();
			int z = origin.getZ();
			server.runCommand("gamemode spectator @a");
			// A test world's clock stands at midnight's end, when villagers rest and walk to no workstation.
			server.runCommand("time set noon");
			for (int strip = -24; strip <= 24; strip += 16) {
				server.runCommand("fill %d %d %d %d %d %d minecraft:water"
					.formatted(x - 12, y - 6, z + strip, x + 12, y - 1, z + strip + 15));
				server.runCommand("fill %d %d %d %d %d %d minecraft:air"
					.formatted(x - 12, y, z + strip, x + 12, y + 30, z + strip + 15));
			}

			Blueprint plan = Shipwright.draw(ShipType.CARRACK, SEED);
			BlockPos at = new BlockPos(x, y - 1, z);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				new TradeshipPiece(ShipType.CARRACK, Berth.SEA, at, Rotation.NONE, SEED, plan).postProcess(level,
					level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(SEED),
					BoundingBox.infinite(), new ChunkPos(at.getX() >> 4, at.getZ() >> 4), at);
			});
			context.waitTicks(20);

			long villagersDrawn = plan.crew().stream().filter(c -> c.hand() != Blueprint.Hand.TRADER).count();
			long tradersDrawn = plan.crew().stream().filter(c -> c.hand() == Blueprint.Hand.TRADER).count();
			String verdict = server.computeOnServer(s -> check(s.overworld(), at, villagersDrawn, tradersDrawn));
			if (!verdict.isEmpty()) throw new AssertionError(verdict);

			// Long enough for every villager to have walked to its workstation and claimed it: one
			// that has not would never restock.
			context.waitTicks(600);
			String unclaimed = server.computeOnServer(s -> unclaimed(s.overworld(), at));
			if (!unclaimed.isEmpty()) throw new AssertionError(unclaimed);
		}
		context.waitTicks(10);
	}

	private static String unclaimed(ServerLevel level, BlockPos at) {
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(at).inflate(24), Crew::isCrew)) {
			if (villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).isEmpty()) {
				return "a " + villager.getVillagerData().profession().getRegisteredName() + " at "
					+ villager.blockPosition().toShortString() + " has not claimed a workstation" + why(level, villager);
			}
		}
		return "";
	}

	/** What a villager without a workstation was doing, and what stood between it and each one it could take. */
	private static String why(ServerLevel level, Villager villager) {
		StringBuilder why = new StringBuilder(": at day time ").append(level.getOverworldClockTime() % 24000)
			.append(", ").append(villager.getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("no activity"))
			.append(", eyeing ").append(villager.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE)
				.map(site -> site.pos().toShortString()).orElse("nothing"));
		level.getPoiManager().findAll(villager.getVillagerData().profession().value().acquirableJobSite(), pos -> true,
				villager.blockPosition(), 24, PoiManager.Occupancy.ANY).forEach(bench -> {
			Path path = villager.getNavigation().createPath(bench, 1);
			why.append("; ").append(bench.toShortString())
				.append(level.getPoiManager().exists(bench, type -> true) ? "" : " (no point of interest)")
				.append(path == null ? " no path" : path.canReach() ? " reachable" : " path ends at " + path.getTarget().toShortString())
				.append(level.getPoiManager().findAll(type -> true, bench::equals, bench, 0, PoiManager.Occupancy.HAS_SPACE)
					.findAny().isPresent() ? ", free" : ", taken");
		});
		why.append(". The crew:");
		level.getEntitiesOfClass(Villager.class, new AABB(villager.blockPosition()).inflate(32), Crew::isCrew).forEach(hand -> why
			.append(" ").append(hand.getVillagerData().profession().getRegisteredName()).append(" at ")
			.append(hand.blockPosition().toShortString()).append(" works ")
			.append(hand.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(site -> site.pos().toShortString()).orElse("-"))
			.append(" eyes ")
			.append(hand.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).map(site -> site.pos().toShortString()).orElse("-"))
			.append(";"));
		return why.toString();
	}

	private static String check(ServerLevel level, BlockPos at, long villagersDrawn, long tradersDrawn) {
		AABB around = new AABB(at).inflate(24);
		List<Villager> villagers = level.getEntitiesOfClass(Villager.class, around, Crew::isCrew);
		List<WanderingTrader> traders = level.getEntitiesOfClass(WanderingTrader.class, around, Crew::isCrew);
		if (villagers.size() != villagersDrawn) {
			return villagers.size() + " villagers came aboard of the " + villagersDrawn + " drawn";
		}
		if (traders.size() != tradersDrawn) return traders.size() + " traders came aboard of the " + tradersDrawn + " drawn";

		long captains = villagers.stream().filter(Crew::isCaptain).count();
		if (captains != 1) return captains + " captains aboard a carrack";

		for (Villager villager : villagers) {
			int lvl = villager.getVillagerData().level();
			if (villager.getVillagerXp() <= 0) return "a level " + lvl + " villager came aboard with no experience";
			MerchantOffers offers = villager.getOffers();
			// A vanilla level adds two trades, so one stocked at its own level alone has two at most;
			// one stocked at every level below it too has at least one more for each.
			if (offers.size() < (lvl == 1 ? 1 : lvl + 1)) {
				return "a level " + lvl + " " + villager.getVillagerData().profession().getRegisteredName()
					+ " offers only " + offers.size() + " trades";
			}
		}
		for (WanderingTrader trader : traders) {
			if (trader.getDespawnDelay() != 0) return "a trader aboard will leave in " + trader.getDespawnDelay() + " ticks";
			if (!trader.isPersistenceRequired()) return "a trader aboard is not persistent";
			if (trader.getOffers().isEmpty()) return "a trader aboard has nothing to sell";
			String stock = seaStock(trader.getOffers());
			if (!stock.isEmpty()) return "a trader aboard " + stock;
		}
		return "";
	}

	/**
	 * What a ship's trader sells is the sea's: every offer one of the sea stock's, at least the two it
	 * buys and the five goods, and none of the dyes, flowers and seeds a trader ashore carries.
	 */
	private static String seaStock(MerchantOffers offers) {
		Set<Item> sea = Set.of(Items.TROPICAL_FISH_BUCKET, Items.PUFFERFISH_BUCKET, Items.SALMON_BUCKET,
			Items.SEA_PICKLE, Items.NAUTILUS_SHELL, Items.KELP, Items.BRAIN_CORAL_BLOCK, Items.BUBBLE_CORAL_BLOCK,
			Items.FIRE_CORAL_BLOCK, Items.HORN_CORAL_BLOCK, Items.TUBE_CORAL_BLOCK, Items.MANGROVE_PROPAGULE,
			Items.JUNGLE_SAPLING, Items.ACACIA_SAPLING, Items.CHERRY_SAPLING, Items.PRISMARINE_SHARD,
			Items.PRISMARINE_CRYSTALS, Items.SPONGE, Items.GLOW_INK_SAC, Items.COCOA_BEANS, Items.SPYGLASS,
			Items.TURTLE_SCUTE, Items.FILLED_MAP, Items.BURIED_TREASURE_MAP, Items.HEART_OF_THE_SEA, Items.TURTLE_EGG);
		int buying = 0;
		int selling = 0;
		for (MerchantOffer offer : offers) {
			Item result = offer.getResult().getItem();
			if (result == Items.EMERALD) buying++;
			else if (sea.contains(result)) selling++;
			else return "sells " + result + ", which is not sea stock";
		}
		if (buying != 2 || selling < 5) return "buys " + buying + " things and sells " + selling + ", not 2 and at least 5";
		return "";
	}
}
