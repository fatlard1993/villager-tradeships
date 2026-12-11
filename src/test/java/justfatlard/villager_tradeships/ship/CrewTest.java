package justfatlard.villager_tradeships.ship;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
