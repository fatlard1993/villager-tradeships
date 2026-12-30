package justfatlard.villager_tradeships.integration;

import justfatlard.big_boats.BigBoats;
import justfatlard.big_boats.block.HelmBlock;
import justfatlard.big_boats.block.HelmBlockEntity;
import justfatlard.big_boats.ship.MultiBlockShipEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The ship's wheel, when big-boats is installed: a real helm, rated for exactly the ship it stands on.
 *
 * <p>A trading ship is a ship somebody could buy or take and sail away, so it comes with the one part
 * of that a player could not otherwise find aboard. The rating is the ship's own tonnage and no more -
 * a cog carries a Tonnage I helm, a carrack a Tonnage III - and the christening bottle is still the
 * player's to bring. A skyship's is Windborne already, a breeze rod bound into it, or she could never
 * leave the height she hangs at.
 *
 * <p>Only reached behind an {@code isModLoaded} check: naming a big-boats type anywhere else would load
 * it whether or not big-boats is there.
 */
public final class BigBoatsHelm {

	private BigBoatsHelm() {}

	public static void place(WorldGenLevel level, BlockPos pos, Direction facing, int tonnage, boolean windborne) {
		BlockState helmState = BigBoats.HELM_BLOCK.defaultBlockState().setValue(HelmBlock.FACING, facing);
		level.setBlock(pos, windborne ? windborne(helmState) : helmState, Block.UPDATE_CLIENTS);
		if (level.getBlockEntity(pos) instanceof HelmBlockEntity helm) {
			helm.setTonnage(tonnage);
		}
	}

	/** Whether this block is part of a ship somebody has christened, whose guns are theirs to fire. */
	public static boolean christened(ServerLevel level, BlockPos pos) {
		return !level.getEntitiesOfClass(MultiBlockShipEntity.class, new AABB(pos).inflate(64),
			ship -> ship.isDocked() && ship.getDockedBlockPositions().contains(pos)).isEmpty();
	}

	private static BlockState windborne(BlockState helm) {
		try {
			return helm.setValue(HelmBlock.WINDBORNE, true);
		} catch (LinkageError e) {
			// A Big Boats from before helms could fly: a plain helm beats a chunk that fails to generate.
			return helm;
		}
	}
}
