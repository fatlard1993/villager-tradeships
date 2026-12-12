package justfatlard.villager_tradeships.ship;

import justfatlard.villager_tradeships.integration.SeafarerClothes;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the company aboard has to be for a player trading with it: villagers at a level between the
 * first and the last, each with a workstation of its own aboard to restock at, and a wandering trader
 * on every ship.
 */
class CrewTest {

	private static final int SEEDS = 300;

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@ParameterizedTest
	@EnumSource(ShipType.class)
	void everyVillagerHasAWorkstationAboard(ShipType type) {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(type, seed);
			Map<BlockState, Integer> benches = new HashMap<>();
			plan.blocks().values().forEach(state -> benches.merge(state.getBlock().defaultBlockState(), 1, Integer::sum));
			Map<ResourceKey<VillagerProfession>, Integer> hands = new HashMap<>();
			int villagers = 0;
			for (Blueprint.Crew hand : plan.crew()) {
				if (hand.hand() == Blueprint.Hand.TRADER) continue;
				villagers++;
				assertTrue(hand.level() >= 1 && hand.level() <= 5, type.id + " seed " + seed + ": level " + hand.level());
				hands.merge(hand.profession(), 1, Integer::sum);
			}
			if (type == ShipType.SLOOP) {
				assertEquals(0, villagers, "a sloop is the wandering traders' own, seed " + seed);
				assertTrue(plan.blocks().values().stream().noneMatch(state -> state.is(Blocks.BELL)),
					"a sloop carries no bell for anything to take for a village, seed " + seed);
			} else {
				assertTrue(villagers >= 2, type.id + " seed " + seed + " sails with " + villagers + " villagers");
			}
			for (Map.Entry<ResourceKey<VillagerProfession>, Integer> entry : hands.entrySet()) {
				BlockState bench = Shipwright.workstation(entry.getKey()).getBlock().defaultBlockState();
				int aboard = benches.getOrDefault(bench, 0);
				assertTrue(aboard >= entry.getValue(), type.id + " seed " + seed + ": " + entry.getValue() + " "
					+ entry.getKey().identifier().getPath() + " aboard and " + aboard + " " + bench.getBlock() + " for them");
			}
		}
	}

	/**
	 * Every trade that signs on wears clothes of its own, and the sheet for them is in the jar: a
	 * profession added to the pool without one would go to sea as a plain sailor, or as nothing.
	 */
	@ParameterizedTest
	@EnumSource(ShipType.class)
	void everyTradeAboardHasItsOwnClothes(ShipType type) {
		Set<ResourceKey<VillagerProfession>> trades = new HashSet<>();
		for (long seed = 0; seed < SEEDS; seed++) {
			for (Blueprint.Crew hand : Shipwright.draw(type, seed).crew()) {
				if (hand.hand() != Blueprint.Hand.TRADER) trades.add(hand.profession());
			}
		}
		for (ResourceKey<VillagerProfession> trade : trades) {
			String name = trade.identifier().getPath();
			assertTrue(SeafarerClothes.ownClothes(trade), name + " signs on with no clothes of its own");
			Identifier sheet = SeafarerClothes.sheet(trade);
			String path = "/assets/" + sheet.getNamespace() + "/" + sheet.getPath();
			assertNotNull(CrewTest.class.getResource(path), name + "'s clothes are not in the jar at " + path);
		}
	}

	@ParameterizedTest
	@EnumSource(ShipType.class)
	void everyShipCarriesATraderAndOneCaptainAtMost(ShipType type) {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(type, seed);
			long traders = plan.crew().stream().filter(c -> c.hand() == Blueprint.Hand.TRADER).count();
			long captains = plan.crew().stream().filter(c -> c.hand() == Blueprint.Hand.CAPTAIN).count();
			assertTrue(traders >= 1, type.id + " seed " + seed + " has no wandering trader aboard");
			if (type == ShipType.SLOOP) assertTrue(traders <= 2, "sloop seed " + seed + " crowded with " + traders + " traders");
			assertEquals(type == ShipType.COG || type == ShipType.SLOOP ? 0 : 1, captains, type.id + " seed " + seed + " captains");
		}
	}

	/**
	 * A villager claims only a workstation it can walk to, so each sailor has to reach one of its
	 * profession's on the deck it was put on. The crow's nest is the narrow one: a topsail hung a block
	 * lower cuts it in two, the lookout on one side and his barrel on the other.
	 */
	@ParameterizedTest
	@EnumSource(ShipType.class)
	void everySailorCanWalkToAWorkstation(ShipType type) {
		for (long seed = 0; seed < SEEDS; seed++) {
			Blueprint plan = Shipwright.draw(type, seed);
			for (Blueprint.Crew hand : plan.crew()) {
				if (hand.hand() != Blueprint.Hand.SAILOR) continue;
				BlockState bench = Shipwright.workstation(hand.profession()).getBlock().defaultBlockState();
				assertTrue(reachesBench(plan, hand.pos(), bench), type.id + " seed " + seed + ": the "
					+ hand.profession().identifier().getPath() + " at " + hand.pos().toShortString()
					+ " cannot walk to a " + bench.getBlock());
			}
		}
	}

	/** Walks the level {@code from} stands on, as far as there is floor and headroom. */
	private static boolean reachesBench(Blueprint plan, BlockPos from, BlockState bench) {
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>();
		open.add(from);
		seen.add(from);
		while (!open.isEmpty()) {
			BlockPos at = open.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (plan.get(at.getX() + dx, at.getY(), at.getZ() + dz).getBlock().defaultBlockState() == bench) return true;
				}
			}
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos next = at.relative(side);
				if (!seen.add(next)) continue;
				if (plan.get(next.getX(), next.getY() - 1, next.getZ()).isSolid()
						&& passable(plan.get(next.getX(), next.getY(), next.getZ()))
						&& passable(plan.get(next.getX(), next.getY() + 1, next.getZ()))) {
					open.add(next);
				}
			}
		}
		return false;
	}

	/** A ladder is walked through, the way the game's pathfinding does. */
	private static boolean passable(BlockState state) {
		return state.isAir() || state.is(Blocks.LADDER);
	}
}
