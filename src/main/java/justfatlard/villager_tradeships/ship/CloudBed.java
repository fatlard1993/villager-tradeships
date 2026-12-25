package justfatlard.villager_tradeships.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The patch of cloud a skyship lies in, drawn round her hull in her own frame.
 *
 * <p>Cloud never touches the ship. A big-boats helm takes in every block its flood fill reaches face
 * to face, so one cloud block against the hull would bring in the whole patch and leave her too big
 * for her helm. The gap that leaves beside her is a block wide and would drop anybody who stepped in
 * it out of the sky, so the patch is two layers deep where the hull flares: the gap in the upper
 * layer lies over cloud in the lower one. The transom does not flare, so astern the cloud is open
 * right out to its edge, a wake anybody can see rather than a slot they cannot.
 */
final class CloudBed {

	private CloudBed() {}

	/** The lower layer, a block under the waterline. Everything of the hull below it shows from the ground. */
	static final int BOTTOM = -1;
	/** The level the odd billow rises to, over the deck of the patch. */
	private static final int BILLOW = 1;

	/** How far the patch reaches past the hull. */
	private static final int REACH = 9;
	/** Cloud always lies this far out from the hull, however ragged the edge comes out. */
	private static final int SURE = 3;
	/** The patch is squared off to cells this wide, as the clouds the game draws are. */
	private static final int CELL = 4;
	/** How far past the transom it runs down either side of her wake: a cell, since any longer reads as a pair of prongs. */
	private static final int ASTERN = CELL;

	static void draw(Blueprint plan, ShipType type, Hull hull, long seed) {
		int reachX = type.halfBeam + REACH;
		for (int z = -ASTERN; z <= hull.bowZ() + REACH; z++) {
			for (int x = -reachX; x <= reachX; x++) {
				if (z < 0 && Math.abs(x) <= type.halfBeam) continue;
				boolean beside = beside(hull, x, z);
				double depth = depth(type, reachX, x, z, seed);
				if (!beside && depth < 0) continue;
				for (int y = BOTTOM; y <= BILLOW; y++) {
					if (y == BILLOW && (beside || depth < 0.62)) continue;
					BlockPos pos = new BlockPos(x, y, z);
					if (clear(plan, pos)) plan.cloud(pos);
				}
			}
		}
	}

	private static boolean beside(Hull hull, int x, int z) {
		for (int dx = -SURE; dx <= SURE; dx++) {
			for (int dz = -SURE; dz <= SURE; dz++) {
				if (hull.inside(x + dx, 0, z + dz)) return true;
			}
		}
		return false;
	}

	/** How far inside the ragged edge of the patch a column is; negative is open sky. */
	private static double depth(ShipType type, int reachX, int x, int z, long seed) {
		int cellX = Math.floorDiv(x, CELL);
		int cellZ = Math.floorDiv(z, CELL);
		double dx = (cellX + 0.5) * CELL / reachX;
		double dz = ((cellZ + 0.5) * CELL - type.length / 2.0) / (type.length / 2.0 + REACH);
		return 1 - dx * dx - dz * dz + (hash01(seed, cellX, cellZ) - 0.5) * 0.8;
	}

	private static boolean clear(Blueprint plan, BlockPos pos) {
		if (plan.blocks().containsKey(pos)) return false;
		for (Direction side : Direction.values()) {
			if (!plan.get(pos.getX() + side.getStepX(), pos.getY() + side.getStepY(), pos.getZ() + side.getStepZ()).isAir()) {
				return false;
			}
		}
		return true;
	}

	/** SplitMix64 over the cell and the ship's seed, in [0, 1). */
	private static double hash01(long seed, int cellX, int cellZ) {
		long h = seed + cellX * 0x9E3779B97F4A7C15L + cellZ * 0xC2B2AE3D27D4EB4FL;
		h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
	}
}
