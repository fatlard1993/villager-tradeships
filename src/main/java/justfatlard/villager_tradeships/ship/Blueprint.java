package justfatlard.villager_tradeships.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A whole ship, drawn in its own coordinates before any of it touches the world.
 *
 * <p>A ship spans several chunks and its piece is asked to write each of them separately, so the ship
 * is drawn in full from its seed and every chunk writes the part of it that lands inside. The frame is
 * the one {@link ShipType} describes: bow toward +z, keel on x = 0, waterline at y = 0. Turning it to
 * face the way it was placed happens at write time.
 *
 * <p>Air is a real entry here, not an absence. Below the waterline it is what empties the hold of the
 * sea the ship was set down in.
 */
public final class Blueprint {

	public enum Hand { SAILOR, CAPTAIN, TRADER }

	public record Container(BlockPos pos, ResourceKey<LootTable> loot) {}

	/**
	 * One hand aboard. A sailor or the captain is a villager of {@code profession} at {@code level},
	 * both drawn with the rest of the ship so its workstation can stand on the same deck; a trader is a
	 * wandering trader, and has neither.
	 */
	public record Crew(BlockPos pos, Hand hand, ResourceKey<VillagerProfession> profession, int level) {}

	/** A cannon in the rail, and the way out over the water from it. */
	public record Gun(BlockPos pos, Direction out) {}

	/** The trading house a ship sails for: the field of its flags and the lozenge on them. */
	public record Colours(DyeColor field, DyeColor emblem) {}

	private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
	private final List<Container> containers = new ArrayList<>();
	private final List<BlockPos> banners = new ArrayList<>();
	private final List<Crew> crew = new ArrayList<>();
	private final List<BlockPos> cloud = new ArrayList<>();
	private final List<Gun> guns = new ArrayList<>();
	private BlockPos helm;
	private Direction helmFacing = Direction.NORTH;
	private Colours colours = new Colours(DyeColor.GREEN, DyeColor.WHITE);

	public void set(int x, int y, int z, BlockState state) {
		blocks.put(new BlockPos(x, y, z), state);
	}

	public void set(BlockPos pos, BlockState state) {
		blocks.put(pos.immutable(), state);
	}

	public BlockState get(int x, int y, int z) {
		return blocks.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
	}

	public boolean isOpen(int x, int y, int z) {
		return get(x, y, z).isAir();
	}

	/** A chest or barrel, filled from {@code loot} when its chunk is written. */
	public void container(BlockPos pos, BlockState state, ResourceKey<LootTable> loot) {
		set(pos, state);
		containers.add(new Container(pos.immutable(), loot));
	}

	/** A banner block that gets the house's lozenge put on it once it exists. */
	public void banner(BlockPos pos, BlockState state) {
		set(pos, state);
		banners.add(pos.immutable());
	}

	public void crew(BlockPos pos, Hand hand, ResourceKey<VillagerProfession> profession, int level) {
		crew.add(new Crew(pos.immutable(), hand, profession, level));
	}

	/**
	 * A block of the cloud a skyship lies in. Kept apart from the ship's blocks because it is not hers,
	 * and, like the helm, because only the piece knows the block another mod makes it of.
	 */
	public void cloud(BlockPos pos) {
		cloud.add(pos.immutable());
	}

	public List<BlockPos> cloud() {
		return cloud;
	}

	public void colours(Colours colours) {
		this.colours = colours;
	}

	public Colours colours() {
		return colours;
	}

	/**
	 * Where a big-boats helm goes, facing the way the pilot sits. Not a block here: the ship is drawn
	 * the same whether or not big-boats is installed, and only the piece knows which it is.
	 */
	public void helm(BlockPos pos, Direction facing) {
		helm = pos.immutable();
		helmFacing = facing;
	}

	/**
	 * Where a Block Cannon goes, in place of the rail there. Like the helm, not a block here: the ship is
	 * drawn the same whether or not Block Cannon is installed.
	 */
	public void gun(BlockPos pos, Direction out) {
		guns.add(new Gun(pos.immutable(), out));
	}

	public List<Gun> guns() {
		return guns;
	}

	public BlockPos helm() {
		return helm;
	}

	public Direction helmFacing() {
		return helmFacing;
	}

	public Map<BlockPos, BlockState> blocks() {
		return blocks;
	}

	public List<Container> containers() {
		return containers;
	}

	public List<BlockPos> banners() {
		return banners;
	}

	public List<Crew> crew() {
		return crew;
	}

	public BoundingBox bounds() {
		List<BlockPos> all = new ArrayList<>(blocks.keySet());
		all.addAll(cloud);
		return BoundingBox.encapsulatingPositions(all).orElseThrow();
	}
}
