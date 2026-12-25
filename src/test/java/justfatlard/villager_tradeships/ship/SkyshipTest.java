package justfatlard.villager_tradeships.ship;

import justfatlard.big_boats.ship.ShipConfig;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a skyship has to be beyond a ship: free of the cloud she lies in, so a helm takes her and
 * leaves it, and with no slot beside her for a visitor to fall out of the sky through.
 */
class SkyshipTest {

	private static final int SEEDS = 300;
	private static final ShipType TYPE = ShipType.CARAVEL;

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** The helm's flood fill, let loose on ship and cloud together, has to come back with the ship alone. */
	@Test
	void aHelmTakesTheShipAndLeavesTheCloud() {
		int capacity = ShipConfig.capacityForTonnage(TYPE.tonnage);
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(TYPE, Berth.SKY, seed);
			Set<BlockPos> hers = hers(plan);
			Set<BlockPos> cloud = new HashSet<>(plan.cloud());
			assertTrue(cloud.size() > 500, "seed " + seed + " has only " + cloud.size() + " blocks of cloud to lie in");

			Set<BlockPos> taken = new HashSet<>();
			ArrayDeque<BlockPos> queue = new ArrayDeque<>();
			BlockPos start = plan.helm().below();
			taken.add(start);
			queue.add(start);
			while (!queue.isEmpty()) {
				BlockPos pos = queue.poll();
				for (Direction side : Direction.values()) {
					BlockPos next = pos.relative(side);
					if ((hers.contains(next) || cloud.contains(next)) && taken.add(next)) queue.add(next);
				}
			}
			Set<BlockPos> cloudTaken = new HashSet<>(taken);
			cloudTaken.retainAll(cloud);
			assertEquals(Set.of(), cloudTaken, "seed " + seed + ": the helm takes cloud with her");
			assertEquals(hers.size(), taken.size(), "seed " + seed + ": the helm leaves some of her behind");
			assertTrue(taken.size() + 1 <= capacity - capacity / 20, "seed " + seed + " is " + taken.size() + " blocks");
		}
	}

	/** Beside the hull, wherever there is no cloud at a visitor's feet there is cloud a step below. Astern is open sky, plainly. */
	@Test
	void nobodyFallsBetweenShipAndCloud() {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(TYPE, Berth.SKY, seed);
			Set<Long> covered = new HashSet<>();
			Set<BlockPos> hers = hers(plan);
			for (BlockPos pos : plan.cloud()) covered.add(column(pos.getX(), pos.getZ()));
			for (BlockPos pos : hers) if (pos.getY() <= TYPE.deck) covered.add(column(pos.getX(), pos.getZ()));
			for (BlockPos pos : hers) {
				if (pos.getY() < CloudBed.BOTTOM || pos.getY() > 0) continue;
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						int x = pos.getX() + dx;
						int z = pos.getZ() + dz;
						if (z < 0) continue;
						assertTrue(covered.contains(column(x, z)), "seed " + seed + ": open sky beside the hull at " + x + ", " + z);
					}
				}
			}
		}
	}

	/** Cloud under the layer would float up into the hull, and a keel inside the cloud could not be seen from below. */
	@Test
	void theKeelHangsUnderTheCloud() {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(TYPE, Berth.SKY, seed);
			int lowest = plan.cloud().stream().mapToInt(BlockPos::getY).min().orElseThrow();
			assertEquals(CloudBed.BOTTOM, lowest);
			assertTrue(lowest - TYPE.keelY() >= 2, "only " + (lowest - TYPE.keelY()) + " layers of hull show under the cloud");
		}
	}

	/** At sea the ladders run down under the waterline, full of it. Up here that would pour out of the sky. */
	@Test
	void sheCarriesNoSeaUpWithHer() {
		for (long seed = 0; seed < SEEDS; seed++) {
			for (Map.Entry<BlockPos, BlockState> entry : Shipwright.draw(TYPE, Berth.SKY, seed).blocks().entrySet()) {
				assertTrue(entry.getValue().getFluidState().isEmpty(), "seed " + seed + ": water at " + entry.getKey().toShortString());
			}
		}
	}

	@Test
	void aShipAtSeaHasNoCloud() {
		for (ShipType type : ShipType.values()) {
			for (long seed = 0; seed < SEEDS; seed++) {
				assertTrue(Shipwright.draw(type, seed).cloud().isEmpty(), type.id + " seed " + seed + " has cloud at sea");
			}
		}
	}

	/** She trades like any ship: a trader for the sky goods, a captain, hands with benches to restock at. */
	@Test
	void sheIsCrewed() {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(TYPE, Berth.SKY, seed);
			assertTrue(plan.crew().stream().anyMatch(hand -> hand.hand() == Blueprint.Hand.TRADER), "no trader, seed " + seed);
			assertEquals(1, plan.crew().stream().filter(hand -> hand.hand() == Blueprint.Hand.CAPTAIN).count());
			assertFalse(plan.containers().isEmpty());
		}
	}

	private static long column(int x, int z) {
		return ((long) x << 32) | (z & 0xffffffffL);
	}

	private static Set<BlockPos> hers(Blueprint plan) {
		Set<BlockPos> hers = new HashSet<>();
		for (Map.Entry<BlockPos, BlockState> entry : plan.blocks().entrySet()) {
			if (!entry.getValue().isAir()) hers.add(entry.getKey());
		}
		return hers;
	}
}
