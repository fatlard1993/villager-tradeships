package justfatlard.villager_tradeships.ship;

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The guns a ship has room for with Block Cannon beside her, and that she is drawn the same for having them. */
class GunsTest {
	private static final int SEEDS = 300;

	/** Every ship as she was drawn before there were guns: blocks, cargo, flags, wheel and company. */
	private static final Map<String, Integer> BEFORE = Map.of("SEA SLOOP", 946475749, "SEA COG", -2030373193,
		"SEA CARAVEL", -1411750858, "SEA CARRACK", 758358600, "SKY CARAVEL", 1836177561);

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/**
	 * A ship can be half written when the mod is updated, and the rest of her is drawn again from her seed:
	 * one gun taking one turn of her random would leave the two halves of two different ships. A change to
	 * how ships are drawn on purpose changes these numbers, and the ships half written then.
	 */
	@Test
	void theyChangeNothingElseAboutHer() {
		for (Berth berth : Berth.values()) {
			for (ShipType type : ShipType.values()) {
				if (berth == Berth.SKY && type != ShipType.CARAVEL) continue;
				int drawn = 1;
				for (long seed = 0; seed < 50; seed++) {
					Blueprint plan = Shipwright.draw(type, berth, seed);
					drawn = 31 * drawn + (plan.blocks() + "" + plan.containers() + plan.banners() + plan.helm() + plan.helmFacing()
						+ plan.crew() + plan.colours() + plan.cloud()).hashCode();
				}
				assertEquals(BEFORE.get(berth + " " + type), drawn, berth + " " + type);
			}
		}
	}

	/**
	 * Every gun stands in the rail with rail over it, open air outboard to fire through, and a floor inboard
	 * for whoever serves it, however the benches fell. The company must not be able to climb out over one.
	 */
	@Test
	void everyGunIsInTheRailWithAClearWayOut() {
		for (Berth berth : Berth.values()) {
			for (ShipType type : ShipType.values()) {
				if (berth == Berth.SKY && type != ShipType.CARAVEL) continue;
				for (long seed = 0; seed < SEEDS; seed++) check(type, berth, seed);
			}
		}
	}

	private static void check(ShipType type, Berth berth, long seed) {
		Blueprint plan = Shipwright.draw(type, berth, seed);
		String ship = berth + " " + type + " " + seed;
		int aSide = type == ShipType.CARRACK ? 2 : 1;
		for (Direction side : new Direction[] {Direction.EAST, Direction.WEST}) {
			assertEquals(aSide, plan.guns().stream().filter(gun -> gun.out() == side).count(), ship + " guns to the " + side);
		}
		for (Blueprint.Gun gun : plan.guns()) {
			String where = ship + " gun at " + gun.pos().toShortString();
			assertFalse(at(plan, gun.pos()).isAir(), where + " stands in no rail");
			assertFalse(at(plan, gun.pos()).getBlock() instanceof FenceGateBlock, where + " takes the gangway's place");
			assertTrue(Shipwright.railOver(plan, gun).getBlock() instanceof FenceBlock, where + " has no rail over it");
			for (int out = 1; out <= 4; out++) {
				assertTrue(at(plan, gun.pos().relative(gun.out(), out)).isAir(), where + " fires into something");
			}
			BlockPos inboard = gun.pos().relative(gun.out(), -1);
			assertTrue(at(plan, inboard).isAir() && at(plan, inboard.above()).isAir(), where + " has nowhere to stand behind it");
			assertTrue(at(plan, inboard.below()).isSolid(), where + " has no deck behind it");
			assertFalse(plan.cloud().contains(gun.pos().relative(gun.out())), where + " fires into her cloud");
		}
	}

	private static BlockState at(Blueprint plan, BlockPos pos) {
		return plan.get(pos.getX(), pos.getY(), pos.getZ());
	}
}
