package justfatlard.villager_tradeships.ship;

import net.minecraft.core.BlockPos;

/** Where something lies from here, the way a sailor gives it: "about 400 blocks north-east". */
public final class Bearing {
	private Bearing() {}

	private static final String[] POINTS = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};

	public static String of(BlockPos from, BlockPos to) {
		int dx = to.getX() - from.getX();
		int dz = to.getZ() - from.getZ();
		int distance = (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz) / 50.0D) * 50;
		if (distance < 50) return "just off our bow";
		// Zero degrees is south, +z, and the angle turns toward west, -x.
		double degrees = Math.toDegrees(Math.atan2(-dx, dz));
		return "about " + distance + " blocks " + POINTS[Math.floorMod((int) Math.round(degrees / 45.0D), 8)];
	}
}
