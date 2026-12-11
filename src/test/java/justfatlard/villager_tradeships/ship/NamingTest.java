package justfatlard.villager_tradeships.ship;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NamingTest {

	@Test
	void aShipKeepsItsNameAndShipsDiffer() {
		Set<String> names = new HashSet<>();
		for (long seed = 0; seed < 200; seed++) {
			String name = ShipNames.of(seed);
			assertEquals(name, ShipNames.of(seed), "seed " + seed + " renamed itself");
			assertTrue(name.startsWith("the "), name);
			names.add(name);
		}
		assertTrue(names.size() > 120, "only " + names.size() + " names across 200 ships");
	}

	@Test
	void bearingsPointWhereTheThingIs() {
		BlockPos here = BlockPos.ZERO;
		assertEquals("about 400 blocks north", Bearing.of(here, new BlockPos(0, 64, -400)));
		assertEquals("about 400 blocks south", Bearing.of(here, new BlockPos(0, 64, 400)));
		assertEquals("about 400 blocks east", Bearing.of(here, new BlockPos(400, 64, 0)));
		assertEquals("about 400 blocks west", Bearing.of(here, new BlockPos(-400, 64, 0)));
		assertEquals("about 300 blocks north-east", Bearing.of(here, new BlockPos(212, 64, -212)));
		assertEquals("about 300 blocks south-west", Bearing.of(here, new BlockPos(-212, 64, 212)));
		assertEquals("just off our bow", Bearing.of(here, new BlockPos(10, 64, 10)));
	}
}
