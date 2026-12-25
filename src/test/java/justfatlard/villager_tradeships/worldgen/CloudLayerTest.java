package justfatlard.villager_tradeships.worldgen;

import justfatlard.cloud_kingdoms.block.CloudBlock;
import justfatlard.cloud_kingdoms.gen.Kingdom;
import justfatlard.cloud_kingdoms.worldgen.CloudKingdomPiece;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a skyship takes for granted about Cloud Kingdoms, held against Cloud Kingdoms itself. */
class CloudLayerTest {

	@BeforeAll
	static void boot() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void cloudLiesStillAtTheHeightSheHangsAt() {
		assertEquals(CloudBlock.SETTLE_Y, CloudLayer.HEIGHT);
	}

	@Test
	void noIslandReachesFurtherThanSheAllows() {
		for (Kingdom kingdom : Kingdom.values()) {
			int reach = new CloudKingdomPiece(kingdom, BlockPos.ZERO, 0L).getBoundingBox().maxX();
			assertTrue(reach <= CloudLayer.ISLAND_REACH, kingdom.id() + " reaches " + reach + " blocks");
		}
	}

	/** The arithmetic against the plain way: asking every chunk in reach whether an island starts there. */
	@Test
	void everyIslandInReachIsFound() {
		Random random = new Random(8);
		int near = 0;
		for (int i = 0; i < 4000; i++) {
			int spacing = 6 + random.nextInt(60);
			var spread = new RandomSpreadStructurePlacement(spacing, spacing / 3, RandomSpreadType.LINEAR, random.nextInt(1 << 30));
			long seed = random.nextLong();
			ChunkPos chunk = new ChunkPos(random.nextInt(4000) - 2000, random.nextInt(4000) - 2000);
			int clearance = 48 + random.nextInt(200);
			boolean island = false;
			for (int dx = -16; dx <= 16; dx++) {
				for (int dz = -16; dz <= 16; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) * 16 >= clearance) continue;
					ChunkPos at = new ChunkPos(chunk.x() + dx, chunk.z() + dz);
					if (spread.getPotentialStructureChunk(seed, at.x(), at.z()).equals(at)) island = true;
				}
			}
			if (island) near++;
			assertEquals(island, CloudLayer.placedNear(spread, seed, chunk, clearance), "spacing " + spacing + ", clearance " + clearance);
		}
		assertTrue(near > 200 && near < 3800, near + " of 4000 had an island near: the check is one-sided");
	}
}
