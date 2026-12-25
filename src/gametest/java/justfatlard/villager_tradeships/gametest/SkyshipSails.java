package justfatlard.villager_tradeships.gametest;

import justfatlard.big_boats.block.HelmBlock;
import justfatlard.big_boats.ship.Christening;
import justfatlard.big_boats.ship.MultiBlockShipEntity;
import justfatlard.big_boats.util.PlayerInputStorage;
import justfatlard.villager_tradeships.integration.ShipSounds;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.CloudLayer;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The prize: a generated skyship christened with Big Boats, up out of her cloud and away. Loaded only beside Big Boats. */
final class SkyshipSails {
	private SkyshipSails() {}

	static void away(ClientGameTestContext context, TestSingleplayerContext world, BlockPos at) {
		TestServerContext server = world.getServer();
		BlockPos helm = server.computeOnServer(s -> helm(s.overworld(), at));
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a %d %d %d".formatted(helm.getX(), helm.getY() + 1, helm.getZ()));
		context.waitTicks(10);

		Vec3 moored = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			SkyshipAloft.check(level.getBlockState(helm).getValue(HelmBlock.WINDBORNE), "her helm does not fly");
			long seed = ((TradeshipPiece) SkyshipAloft.start(level, at).getPieces().getFirst()).seed();
			Blueprint plan = Shipwright.draw(ShipType.CARAVEL, Berth.SKY, seed);
			long hers = plan.blocks().values().stream().filter(state -> !state.isAir()).count() + 1;

			Christening.Outcome outcome = Christening.launch(level, helm, ship -> {});
			SkyshipAloft.check(outcome instanceof Christening.Launched, "she cannot be christened where she hangs: " + outcome);
			int taken = ((Christening.Launched) outcome).ship().getBlockCount();
			SkyshipAloft.check(taken == hers, "her helm took " + taken + " blocks of a ship of " + hers);
			SkyshipAloft.check(ShipSounds.aboard(level, helm), "she is not heard while she hangs there");
			return ((Christening.Launched) outcome).ship().position();
		});
		context.waitTicks(5);
		server.runOnServer(s -> SkyshipAloft.check(ship(s.overworld(), helm).tryMount(world.getConnection().getServerPlayer()),
			"she does not take a pilot"));

		steer(context, world, 120, new Input(false, false, false, false, true, false, false));
		Vec3 aloft = server.computeOnServer(s -> ship(s.overworld(), helm).position());
		SkyshipAloft.check(aloft.y > moored.y + 8, "she climbed only " + (aloft.y - moored.y) + " blocks out of her cloud");

		steer(context, world, 80, new Input(true, false, false, false, false, false, false));
		Vec3 away = server.computeOnServer(s -> ship(s.overworld(), helm).position());
		SkyshipAloft.check(away.subtract(aloft).horizontalDistance() > 5, "she sailed only " + away.subtract(aloft).horizontalDistance() + " blocks");

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			SkyshipAloft.check(!ShipSounds.aboard(level, helm), "she is still heard over the hole she left in the cloud");
			BoundingBox box = SkyshipAloft.start(level, at).getBoundingBox();
			boolean cloud = BlockPos.betweenClosedStream(box.minX(), CloudLayer.HEIGHT, box.minZ(), box.maxX(), CloudLayer.HEIGHT, box.maxZ())
				.anyMatch(pos -> level.getBlockState(pos) == CloudLayer.cloud());
			SkyshipAloft.check(cloud, "she took her cloud with her");
		});
	}

	private static BlockPos helm(ServerLevel level, BlockPos at) {
		BoundingBox box = SkyshipAloft.start(level, at).getBoundingBox();
		return BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
			.filter(pos -> level.getBlockState(pos).getBlock() instanceof HelmBlock).findFirst().map(BlockPos::immutable)
			.orElseThrow(() -> new AssertionError("no helm aboard her with Big Boats installed"));
	}

	private static void steer(ClientGameTestContext context, TestSingleplayerContext world, int ticks, Input input) {
		for (int tick = 0; tick < ticks; tick++) {
			world.getServer().runOnServer(s -> PlayerInputStorage.setInput(world.getConnection().getServerPlayer().getUUID(), input));
			context.waitTick();
		}
	}

	private static MultiBlockShipEntity ship(ServerLevel level, BlockPos near) {
		var ships = level.getEntitiesOfClass(MultiBlockShipEntity.class, new AABB(near).inflate(120));
		SkyshipAloft.check(!ships.isEmpty(), "the ship is gone");
		return ships.getFirst();
	}
}
