package justfatlard.villager_tradeships.gametest;

import justfatlard.pandorical.gametest.Pictures;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * The pictures for the readme and the mod page: a carrack under sail with its company on deck, the
 * other three ships together, and the crew close to.
 *
 * <p>Out on a generated ocean, and each ship goes in through {@link TradeshipPiece}, the piece the
 * structure itself places, so the crew is the crew worldgen puts aboard and the picture is of what
 * a player sails up to.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261211L;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		if (FabricLoader.getInstance().isModLoaded("cloud-kingdoms-justfatlard")) skyship(context);
		if (Boolean.getBoolean("villager-tradeships.only-aloft")) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);

			BlockPos spawn = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			BlockPos ocean = server.computeOnServer(s -> Pictures.near(s.overworld(), spawn, "minecraft:deep_ocean"));
			check(ocean != null, "no deep ocean near spawn on seed " + SEED);
			server.runCommand("tp @a %d 200 %d".formatted(ocean.getX(), ocean.getZ()));
			Pictures.settle(context, connection);

			int x = ocean.getX();
			int z = ocean.getZ();
			int water = server.computeOnServer(s -> s.overworld().getSeaLevel() - 1);

			BlockPos carrack = new BlockPos(x, water, z);
			BlockPos caravel = new BlockPos(x + 44, water, z + 30);
			BlockPos cog = new BlockPos(x + 16, water, z + 58);
			BlockPos sloop = new BlockPos(x + 52, water, z + 66);
			Blueprint carrackPlan = Shipwright.draw(ShipType.CARRACK, SEED);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				launch(level, ShipType.CARRACK, carrack, Rotation.NONE, SEED, carrackPlan);
				launch(level, ShipType.CARAVEL, caravel, Rotation.CLOCKWISE_90, SEED + 1, Shipwright.draw(ShipType.CARAVEL, SEED + 1));
				launch(level, ShipType.COG, cog, Rotation.COUNTERCLOCKWISE_90, SEED + 2, Shipwright.draw(ShipType.COG, SEED + 2));
				launch(level, ShipType.SLOOP, sloop, Rotation.CLOCKWISE_180, SEED + 3, Shipwright.draw(ShipType.SLOOP, SEED + 3));
			});
			// Time for the company to find its feet: off the spots they were put on, and about the deck.
			context.waitTicks(100);

			// The carrack from off her bow quarter, masts and flags against the sky.
			frame(server, Vec3.atCenterOf(carrack).add(0, 9, 0), 40, 2, 140);
			Pictures.shoot(context, connection, "carrack");

			// The three smaller ships together, from high enough to see across them.
			frame(server, new Vec3(x + 38, water + 4, z + 52), 62, 22, 220);
			Pictures.shoot(context, connection, "fleet");

			// The crew on the carrack's main deck, close enough to see what they wear.
			BlockPos hand = carrackPlan.crew().stream()
				.map(c -> world(carrack, ShipType.CARRACK, c.pos()))
				.min(Comparator.comparingInt(p -> Math.abs(p.getZ() - carrack.getZ())))
				.orElseThrow();
			frame(server, Vec3.atBottomCenterOf(hand).add(0, 1, 0), 9, 3, 100);
			Pictures.shoot(context, connection, "crew");
		}
	}

	/** A skyship the world made, from beside her, from the ground under her and from her own deck. */
	private static void skyship(ClientGameTestContext context) {
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);
			BlockPos ship = server.computeOnServer(s -> SkyshipAloft.locate(s.overworld()));
			server.runCommand("tp @a %d 225 %d".formatted(ship.getX(), ship.getZ()));
			Pictures.settle(context, connection);
			context.waitTicks(100);

			Vec3 hull = Vec3.atCenterOf(ship);
			frame(server, hull.add(0, 5, 0), 36, 6, 130);
			Pictures.shoot(context, connection, "skyship");

			// From the ground, a little to one side of right underneath.
			BlockPos below = server.computeOnServer(s -> Pictures.ground(s.overworld(), ship.getX() + 26, ship.getZ() + 26));
			Pictures.look(server, Vec3.atBottomCenterOf(below.above(2)), hull);
			Pictures.shoot(context, connection, "skyship-from-the-ground");

			// Her deck, from the mast's height over one rail down along it.
			Vec3 trader = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(WanderingTrader.class,
				new AABB(ship).inflate(32), Crew::isAloft).getFirst().position());
			frame(server, trader.add(0, 1, 0), 9, 3, 100);
			Pictures.shoot(context, connection, "skyship-deck");
		}
	}

	/** One ship, through the piece the structure itself places. */
	private static void launch(ServerLevel level, ShipType type, BlockPos at, Rotation heading, long seed, Blueprint plan) {
		new TradeshipPiece(type, Berth.SEA, at, heading, seed, plan).postProcess(level, level.structureManager(),
			level.getChunkSource().getGenerator(), RandomSource.create(seed), BoundingBox.infinite(),
			new ChunkPos(at.getX() >> 4, at.getZ() >> 4), at);
	}

	/** Where a spot on an unturned ship's plan is in the world: the plan's length runs along z, centred on the origin. */
	private static BlockPos world(BlockPos origin, ShipType type, BlockPos local) {
		return origin.offset(local.offset(0, 0, -type.length / 2));
	}

	/** Stand the camera where it can see {@code target}, or fail saying it could not. */
	private static void frame(TestServerContext server, Vec3 target, double distance, double rise, double degrees) {
		Vec3 from = server.computeOnServer(s -> Pictures.vantage(s.overworld(), target, distance, rise, degrees));
		check(from != null, "nowhere in reach to see " + target + " from");
		Pictures.look(server, from, target);
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
