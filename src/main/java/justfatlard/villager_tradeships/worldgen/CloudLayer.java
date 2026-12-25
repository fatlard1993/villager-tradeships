package justfatlard.villager_tradeships.worldgen;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Cloud Kingdoms as a skyship needs to know it: the block her cloud is made of, the height it lies
 * still at, and where the islands are. All of it is looked up by name in the game's own registries,
 * so nothing here loads a class of that mod, and without it there is simply no cloud to lie in.
 */
public final class CloudLayer {

	private CloudLayer() {}

	private static final String CLOUD_KINGDOMS = "cloud-kingdoms-justfatlard";
	private static final Identifier CLOUD = Identifier.fromNamespaceAndPath(CLOUD_KINGDOMS, "cloud");
	private static final Identifier ISLAND = Identifier.fromNamespaceAndPath(CLOUD_KINGDOMS, "cloud_kingdom");

	/** The lowest height cloud stays put at: any lower and it floats up, into the hull. */
	public static final int HEIGHT = 192;

	/** The furthest any island is drawn from the middle of its chunk. */
	public static final int ISLAND_REACH = 88;

	/** The cloud block, or null without Cloud Kingdoms. */
	public static @Nullable BlockState cloud() {
		return BuiltInRegistries.BLOCK.getOptional(CLOUD).map(Block::defaultBlockState).orElse(null);
	}

	/**
	 * Whether an island may lie within {@code clearance} blocks of a chunk's middle.
	 *
	 * <p>Worked out from the islands' own placement rather than looked for: where a random spread puts
	 * its structures is arithmetic on the world seed, so this reads no chunk, generates nothing, and
	 * follows a data pack that moves the islands. An island thinned out by a data pack still counts,
	 * which costs a ship and never lands one on an island.
	 */
	public static boolean islandNear(HolderGetter.Provider registries, long seed, ChunkPos chunk, int clearance) {
		Optional<? extends HolderGetter<StructureSet>> sets = registries.lookup(Registries.STRUCTURE_SET);
		// Nothing to list them from is no evidence of open sky.
		if (sets.isEmpty() || !(sets.get() instanceof HolderLookup<StructureSet> all)) return true;
		return all.listElements().map(holder -> holder.value())
			.filter(set -> set.structures().stream().anyMatch(entry -> isIsland(entry.structure().value().type())))
			.anyMatch(set -> set.placement() instanceof RandomSpreadStructurePlacement spread
				&& placedNear(spread, seed, chunk, clearance));
	}

	private static boolean isIsland(StructureType<?> type) {
		return ISLAND.equals(BuiltInRegistries.STRUCTURE_TYPE.getKey(type));
	}

	static boolean placedNear(RandomSpreadStructurePlacement spread, long seed, ChunkPos chunk, int clearance) {
		int cells = clearance / (spread.spacing() * 16) + 1;
		for (int dx = -cells; dx <= cells; dx++) {
			for (int dz = -cells; dz <= cells; dz++) {
				ChunkPos island = spread.getPotentialStructureChunk(seed,
					chunk.x() + dx * spread.spacing(), chunk.z() + dz * spread.spacing());
				int apart = Math.max(Math.abs(island.x() - chunk.x()), Math.abs(island.z() - chunk.z())) * 16;
				if (apart < clearance) return true;
			}
		}
		return false;
	}
}
