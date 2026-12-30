package justfatlard.villager_tradeships.ship;

import justfatlard.villager_tradeships.VillagerTradeships;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Draws one ship, whole, from its type and a seed: hull, rigging, cargo and the company aboard.
 *
 * <p>The seed is the only input, so the same seed always draws the same ship: that is what lets every
 * chunk the ship crosses redraw it independently and agree on where each block goes and who stands
 * where. Nothing in here may look at the world.
 *
 * <p>Every villager aboard is drawn with its profession and level, and its workstation is set on the
 * deck it stands on: a villager restocks only at a workstation it has claimed, so without one its
 * trades would run dry the first time anybody bought it out.
 */
public final class Shipwright {

	public static final ResourceKey<LootTable> CARGO = loot("chests/tradeship_cargo");
	public static final ResourceKey<LootTable> STORES = loot("chests/tradeship_stores");
	public static final ResourceKey<LootTable> CAPTAIN = loot("chests/tradeship_captain");

	private static ResourceKey<LootTable> loot(String path) {
		return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, path));
	}

	/** Who signs on, and how likely: the sea leans on fishermen and cartographers. Nitwits stay ashore. */
	private static final List<Map.Entry<ResourceKey<VillagerProfession>, Integer>> PROFESSIONS = List.of(
		Map.entry(VillagerProfession.FISHERMAN, 4),
		Map.entry(VillagerProfession.CARTOGRAPHER, 3),
		Map.entry(VillagerProfession.LIBRARIAN, 2),
		Map.entry(VillagerProfession.CLERIC, 2),
		Map.entry(VillagerProfession.ARMORER, 2),
		Map.entry(VillagerProfession.WEAPONSMITH, 2),
		Map.entry(VillagerProfession.TOOLSMITH, 2),
		Map.entry(VillagerProfession.BUTCHER, 2),
		Map.entry(VillagerProfession.FARMER, 2),
		Map.entry(VillagerProfession.SHEPHERD, 2),
		Map.entry(VillagerProfession.LEATHERWORKER, 1),
		Map.entry(VillagerProfession.FLETCHER, 1),
		Map.entry(VillagerProfession.MASON, 1));

	/** Weights for levels 1 to 5: most hands are apprentices or journeymen, a few are masters. */
	private static final int[] LEVELS = {2, 3, 3, 2, 1};

	/** The houses a ship can sail for: the field of the flag, and the lozenge on it. */
	private static final Blueprint.Colours[] HOUSES = {
		new Blueprint.Colours(DyeColor.GREEN, DyeColor.LIME),
		new Blueprint.Colours(DyeColor.GREEN, DyeColor.WHITE),
		new Blueprint.Colours(DyeColor.BLUE, DyeColor.YELLOW),
		new Blueprint.Colours(DyeColor.CYAN, DyeColor.WHITE),
		new Blueprint.Colours(DyeColor.RED, DyeColor.YELLOW),
		new Blueprint.Colours(DyeColor.PURPLE, DyeColor.YELLOW),
		new Blueprint.Colours(DyeColor.ORANGE, DyeColor.WHITE),
	};

	/** The houses that sail the cloud layer, whose bands and flags are the sky's own colours. */
	private static final Blueprint.Colours[] SKY_HOUSES = {
		new Blueprint.Colours(DyeColor.LIGHT_BLUE, DyeColor.WHITE),
		new Blueprint.Colours(DyeColor.LIGHT_BLUE, DyeColor.YELLOW),
		new Blueprint.Colours(DyeColor.YELLOW, DyeColor.WHITE),
		new Blueprint.Colours(DyeColor.PINK, DyeColor.WHITE),
	};

	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private final ShipType type;
	private final Berth berth;
	private final long seed;
	private final RandomSource random;
	private final Hull hull;
	private final Timber wood;
	private final Timber trim;
	private final DyeColor canvas;
	private final DyeColor band;
	private final Blueprint plan = new Blueprint();
	private final int deckY;

	private Shipwright(ShipType type, Berth berth, long seed) {
		this.type = type;
		this.berth = berth;
		this.seed = seed;
		this.random = RandomSource.create(seed);
		this.hull = new Hull(type);
		Timber.Pair pair = Timber.pick(random, berth);
		this.wood = pair.hull();
		this.trim = pair.deck();
		Blueprint.Colours[] houses = berth == Berth.SKY ? SKY_HOUSES : HOUSES;
		Blueprint.Colours house = houses[random.nextInt(houses.length)];
		plan.colours(house);
		this.canvas = berth == Berth.SEA && random.nextInt(4) == 0 ? DyeColor.YELLOW : DyeColor.WHITE;
		this.band = house.field();
		this.deckY = type.deck;
	}

	public static Blueprint draw(ShipType type, long seed) {
		return draw(type, Berth.SEA, seed);
	}

	public static Blueprint draw(ShipType type, Berth berth, long seed) {
		return new Shipwright(type, berth, seed).build();
	}

	/** The block a villager of this profession works at, and so restocks at. */
	public static BlockState workstation(ResourceKey<VillagerProfession> profession) {
		Block block;
		if (profession == VillagerProfession.ARMORER) block = Blocks.BLAST_FURNACE;
		else if (profession == VillagerProfession.BUTCHER) block = Blocks.SMOKER;
		else if (profession == VillagerProfession.CARTOGRAPHER) block = Blocks.CARTOGRAPHY_TABLE;
		else if (profession == VillagerProfession.CLERIC) block = Blocks.BREWING_STAND;
		else if (profession == VillagerProfession.FARMER) block = Blocks.COMPOSTER;
		else if (profession == VillagerProfession.FISHERMAN) block = Blocks.BARREL;
		else if (profession == VillagerProfession.FLETCHER) block = Blocks.FLETCHING_TABLE;
		else if (profession == VillagerProfession.LEATHERWORKER) block = Blocks.CAULDRON;
		else if (profession == VillagerProfession.LIBRARIAN) block = Blocks.LECTERN;
		else if (profession == VillagerProfession.MASON) block = Blocks.STONECUTTER;
		else if (profession == VillagerProfession.SHEPHERD) block = Blocks.LOOM;
		else if (profession == VillagerProfession.TOOLSMITH) block = Blocks.SMITHING_TABLE;
		else if (profession == VillagerProfession.WEAPONSMITH) block = Blocks.GRINDSTONE;
		else throw new IllegalArgumentException("No workstation for " + profession);
		BlockState state = block.defaultBlockState();
		if (block == Blocks.GRINDSTONE) state = state.setValue(GrindstoneBlock.FACE, AttachFace.FLOOR);
		if (block == Blocks.BARREL) state = state.setValue(BlockStateProperties.FACING, Direction.UP);
		return state;
	}

	private Blueprint build() {
		hull.draw(plan, wood, trim);
		bulwarks(!type.railOnly());
		switch (type) {
			case SLOOP -> sloop();
			case COG -> cog();
			case CARAVEL -> caravel();
			case CARRACK -> carrack();
		}
		guns();
		if (berth == Berth.SKY) CloudBed.draw(plan, type, hull, seed);
		return plan;
	}

	// ---------------------------------------------------------------- the ships

	/**
	 * Wandering traders out on their own: one gaff-rigged mast, a chest of what they are selling and
	 * nobody else aboard. No bell, so nothing on it takes the boat for a village.
	 */
	private void sloop() {
		helm(deckY + 1, 2);

		int mast = 6;
		int top = deckY + 8;
		mast(mast, top);
		gaffSail(mast, deckY + 3, 2, top - 1);
		masthead(mast, top);
		BlockPos tip = bowsprit(new int[][] {{1, 1}, {2, 2}, {2, 3}});
		jib(mast, top - 2, tip.getZ(), tip.getY());

		int gangway = 4;
		gangway(gangway);
		int bow = hull.bowZ();
		plan.container(new BlockPos(1, deckY + 1, bow - 2), chest(Direction.WEST), CARGO);
		plan.container(new BlockPos(-1, deckY + 1, bow - 2), barrel(), STORES);
		sternFlag(deckY + 1);
		deckLantern(hull.halfWidth(deckY, mast + 2), mast + 2);
		deckLantern(-hull.halfWidth(deckY, mast + 2), mast + 2);

		List<BlockPos> deck = spots(deckY + 1, 3, bow - 1);
		station(deck, Blueprint.Hand.TRADER, null, 0, random.nextBoolean() ? 2 : 1);
	}

	private void cog() {
		int roof = castle(0, 2, deckY, 2, true);
		cabinLantern(0, roof - 1, 1);
		plan.container(new BlockPos(1, deckY + 1, 1), chest(Direction.SOUTH), CAPTAIN);
		plan.container(new BlockPos(-1, deckY + 1, 1), barrel(), STORES);
		helm(deckY + 1, 4);

		int mast = 8;
		int top = deckY + 10;
		mast(mast, top);
		masthead(mast, top);
		squareSail(mast, deckY + 8, 3, deckY + 4);

		hatch(mast);
		int gangway = 6;
		gangway(gangway);
		bell(mast - 1);
		holdStores(2, 1, 2, hull.bowZ() - 3);
		sternFlag(roof + 1);
		deckLantern(hull.halfWidth(deckY, 10), 10);
		deckLantern(-hull.halfWidth(deckY, 10), 10);

		List<BlockPos> deck = spots(deckY + 1, 3, hull.bowZ());
		List<BlockPos> rail = rail(deck, gangway);
		sailors(deck, rail, 2);
		station(deck, Blueprint.Hand.TRADER, null, 0, random.nextInt(3) == 0 ? 2 : 1);
	}

	private void caravel() {
		int roof = castle(0, 5, deckY, 3, true);
		captainsCabin(1, 4, roof);
		helm(roof + 1, 3);

		int main = 10;
		int mainTop = deckY + 15;
		mast(main, mainTop);
		gaffSail(main, roof + 3, 1, mainTop - 2);
		masthead(main, mainTop);

		int fore = 16;
		int foreTop = deckY + 12;
		mast(fore, foreTop);
		gaffSail(fore, deckY + 4, main + 2, foreTop - 2);
		masthead(fore, foreTop);
		BlockPos tip = bowsprit(new int[][] {{2, 1}, {3, 2}, {3, 3}, {4, 4}});
		jib(fore, foreTop - 4, tip.getZ(), tip.getY());

		hatch(main);
		int gangway = 8;
		gangway(gangway);
		bell(main - 1);
		holdStores(3, 2, 6, hull.bowZ() - 3);
		sternFlag(roof + 1);
		deckLantern(hull.halfWidth(deckY, 14), 14);
		deckLantern(-hull.halfWidth(deckY, 14), 14);

		List<BlockPos> deck = spots(deckY + 1, 6, hull.bowZ());
		List<BlockPos> rail = rail(deck, gangway);
		sailors(deck, rail, 3);
		station(deck, Blueprint.Hand.TRADER, null, 0, random.nextBoolean() ? 2 : 1);
	}

	private void carrack() {
		int quarterdeck = castle(0, 7, deckY, 3, true);
		captainsCabin(1, 6, quarterdeck);
		int poop = castle(0, 3, quarterdeck, 2, true);
		captainsQuarters(1, 2, quarterdeck + 1, poop);
		helm(quarterdeck + 1, 6);

		int bow = hull.bowZ();
		int forecastle = castle(bow - 4, bow, deckY, 3, false);
		cabinLantern(0, forecastle - 1, bow - 3);
		plan.container(new BlockPos(0, deckY + 1, bow - 2), barrel(), STORES);

		int mizzen = 10;
		int mizzenTop = deckY + 18;
		mast(mizzen, mizzenTop);
		gaffSail(mizzen, poop + 2, 4, mizzenTop - 4);
		masthead(mizzen, mizzenTop);

		int main = 15;
		int mainTop = deckY + 22;
		mast(main, mainTop);
		squareSail(main, deckY + 10, 5, deckY + 4);
		int nest = crowsNest(main, deckY + 11);
		squareSail(main, deckY + 18, 4, deckY + 14);
		masthead(main, mainTop);

		int fore = 21;
		int foreTop = deckY + 19;
		mast(fore, foreTop);
		squareSail(fore, deckY + 9, 4, deckY + 5);
		squareSail(fore, deckY + 16, 3, deckY + 11);
		masthead(fore, foreTop);
		BlockPos tip = bowsprit(new int[][] {{5, 1}, {6, 2}, {6, 3}, {7, 4}, {7, 5}});
		jib(fore, foreTop - 5, tip.getZ(), tip.getY());

		hatch(main);
		int gangway = 12;
		gangway(gangway);
		bell(main - 1);
		holdStores(5, 3, 9, bow - 7);
		sternFlag(poop + 1);
		deckLantern(hull.halfWidth(deckY, 18), 18);
		deckLantern(-hull.halfWidth(deckY, 18), 18);

		List<BlockPos> deck = spots(deckY + 1, 9, bow - 5);
		List<BlockPos> rail = rail(deck, gangway);
		sailors(deck, rail, 5);
		station(deck, Blueprint.Hand.TRADER, null, 0, 2 + random.nextInt(2));
		// The lookout: a fisherman keeping an eye out for shoals, with his barrel beside him.
		List<BlockPos> top = spots(nest + 1, main - 2, main + 2);
		signOn(top, new ArrayList<>(top), VillagerProfession.FISHERMAN);
	}

	// ---------------------------------------------------------------- hull fittings

	/**
	 * A planked bulwark with a rail along its top, or on a boat as small as a cog just the rail. Either
	 * way the rail is what keeps the crew aboard: it is too tall for a mob to jump.
	 */
	private void bulwarks(boolean planked) {
		int hw = type.halfBeam;
		for (int z = 0; z <= hull.bowZ(); z++) {
			for (int x = -hw; x <= hw; x++) {
				if (!hull.edge(x, z)) continue;
				if (planked) {
					plan.set(x, deckY + 1, z, planks());
					plan.set(x, deckY + 2, z, fence());
				} else {
					plan.set(x, deckY + 1, z, fence());
				}
			}
		}
	}

	/**
	 * A raised deckhouse at one end of the ship: walls on the hull's outline, a door and a ladder on the
	 * side facing midships, and a railed deck on top. Returns the y of that deck.
	 *
	 * <p>The ladder rather than a stair is deliberate. Villagers path over stairs and not up ladders, so
	 * the crew stays on whichever deck it was put on, and a stair beside a bulwark gives anything
	 * climbing it a step high enough to walk over the rail into the sea.
	 */
	private int castle(int zFrom, int zTo, int floorY, int height, boolean aft) {
		int hw = type.halfBeam;
		int wallZ = aft ? zTo : zFrom;
		Direction inboard = aft ? Direction.SOUTH : Direction.NORTH;
		int roofY = floorY + height + 1;

		for (int z = zFrom; z <= zTo; z++) {
			for (int x = -hw; x <= hw; x++) {
				if (!hull.inside(x, deckY, z)) continue;
				boolean wall = hull.edge(x, z) || z == wallZ;
				for (int y = floorY + 1; y <= floorY + height; y++) {
					plan.set(x, y, z, wall ? planks() : AIR);
				}
				plan.set(x, roofY, z, deckPlanks());
				if (wall) plan.set(x, roofY + 1, z, fence());
			}
		}

		// Windows: glass panes along the sides and across the end of the ship, never on the wall the
		// door and the ladder share. Panes rather than the pirates' fence grates: a merchant's cabin
		// keeps the weather out.
		int windowY = floorY + 2;
		int outer = aft ? zFrom : zTo;
		for (int z = zFrom + 1; z < zTo; z += 2) {
			int w = hull.halfWidth(deckY, z);
			plan.set(w, windowY, z, pane());
			plan.set(-w, windowY, z, pane());
		}
		int endWidth = hull.halfWidth(deckY, outer);
		for (int x = -endWidth + 1; x < endWidth; x += 2) {
			if (x != 0) plan.set(x, windowY, outer, pane());
		}

		plan.set(0, floorY + 1, wallZ, door(inboard, DoubleBlockHalf.LOWER));
		plan.set(0, floorY + 2, wallZ, door(inboard, DoubleBlockHalf.UPPER));

		int ladderX = Math.max(2, hull.halfWidth(deckY, wallZ) - 1);
		int ladderZ = wallZ + inboard.getStepZ();
		for (int y = floorY + 1; y <= roofY; y++) {
			plan.set(ladderX, y, ladderZ, ladder(inboard, false));
		}
		plan.set(ladderX, roofY + 1, wallZ, AIR);

		// Lanterns on the outboard corners of the roof rail.
		int cornerZ = aft ? zFrom + 1 : zTo - 1;
		int cornerW = hull.halfWidth(deckY, cornerZ);
		plan.set(cornerW, roofY + 2, cornerZ, lantern(false));
		plan.set(-cornerW, roofY + 2, cornerZ, lantern(false));
		return roofY;
	}

	/**
	 * The captain's cabin under the quarterdeck: the chart table, the captain's chest, a bunk the
	 * captain will claim and sleep in, and the captain, with a workstation of its own if the chart
	 * table is not it.
	 */
	private void captainsCabin(int zFrom, int zTo, int roofY) {
		int y = deckY + 1;
		plan.container(new BlockPos(1, y, zFrom), chest(Direction.SOUTH), CAPTAIN);
		plan.set(-1, y, zFrom, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
		cabinLantern(0, roofY - 1, zFrom + 1);
		int side = hull.halfWidth(deckY, zTo - 2) - 1;
		bed(-side, y, zTo - 1, Direction.NORTH);
		plan.container(new BlockPos(hull.halfWidth(deckY, zTo) - 1, y, zTo - 1), barrel(), STORES);

		ResourceKey<VillagerProfession> profession = random.nextInt(5) < 2 ? VillagerProfession.CARTOGRAPHER : profession();
		int level = random.nextInt(5) < 3 ? 4 : 5;
		List<BlockPos> cabin = spots(y, zFrom, zTo - 1);
		if (profession != VillagerProfession.CARTOGRAPHER) {
			List<BlockPos> walls = new ArrayList<>(cabin.stream().filter(p -> p.getX() > 0).toList());
			if (!walls.isEmpty()) {
				BlockPos at = walls.get(random.nextInt(walls.size()));
				plan.set(at, workstation(profession));
				cabin.remove(at);
			}
		}
		station(cabin, Blueprint.Hand.CAPTAIN, profession, level, 1);
	}

	private void captainsQuarters(int zFrom, int zTo, int y, int roofY) {
		int side = hull.halfWidth(deckY, zFrom) - 1;
		plan.set(side, y, zFrom, Blocks.LECTERN.defaultBlockState()
			.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
		plan.container(new BlockPos(-side, y, zTo), chest(Direction.EAST), CARGO);
		cabinLantern(0, roofY - 1, zFrom);
	}

	private void cabinLantern(int x, int y, int z) {
		plan.set(x, y, z, lantern(true));
	}

	/** A lantern standing on the rail, whether a fence on the deck or one topping a bulwark. */
	private void deckLantern(int x, int z) {
		plan.set(x, deckY + (type.railOnly() ? 2 : 3), z, lantern(false));
	}

	/**
	 * The ship's bell on deck abaft the mast. A bell is where villagers gather by day, so this one
	 * keeps the company on deck amidships rather than wandering off looking for a village.
	 */
	private void bell(int z) {
		plan.set(0, deckY + 1, z, Blocks.BELL.defaultBlockState()
			.setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR)
			.setValue(BellBlock.FACING, Direction.EAST));
	}

	/** A hatch in the deck just forward of the mast, and a ladder down the mast into the hold. */
	private void hatch(int mastZ) {
		int z = mastZ + 1;
		for (int y = type.keelY() + 2; y < deckY; y++) {
			plan.set(0, y, z, ladder(Direction.SOUTH, false));
		}
		plan.set(0, deckY, z, trim.trapdoor().defaultBlockState()
			.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
			.setValue(TrapDoorBlock.HALF, Half.TOP));
	}

	/**
	 * A way aboard from the water on both sides: a ladder up the hull and a gate in the bulwark at its
	 * head. The gate is the only gap in the rail at deck level, and villagers cannot open gates.
	 *
	 * <p>In cloud the ladder stops a block higher, at a foot's height over the cloud's top: one hung down
	 * into the gap beside the hull would keep the cloud under it clear, and whoever let go would fall out
	 * of the sky.
	 */
	private void gangway(int z) {
		int w = hull.halfWidth(deckY, z);
		for (int side = -1; side <= 1; side += 2) {
			int x = side * w;
			Direction out = side > 0 ? Direction.EAST : Direction.WEST;
			for (int y = 0; y <= deckY; y++) {
				// The ladder needs a full face behind it, and the turn of the bilge is a stair.
				if (y < deckY) plan.set(x, y, z, planks());
				if (y > 0 || berth == Berth.SEA) plan.set(x + side, y, z, ladder(out, y <= 0));
			}
			plan.set(x, deckY + 1, z, trim.gate().defaultBlockState()
				.setValue(BlockStateProperties.HORIZONTAL_FACING, out));
			plan.set(x, deckY + 2, z, AIR);
		}
	}

	/**
	 * Cargo stood against the sides of the hold, between two stations: chests of trade goods, and
	 * barrels that are half trade goods and half the ship's own stores.
	 */
	private void holdStores(int barrels, int chests, int zFrom, int zTo) {
		int y = type == ShipType.CARRACK ? 1 : type.keelY() + 2;
		List<BlockPos> walls = new ArrayList<>();
		for (int z = zFrom; z <= zTo; z++) {
			int w = hull.halfWidth(y, z) - 1;
			if (w < 1) continue;
			for (int x : new int[] {-w, w}) {
				if (plan.isOpen(x, y, z) && !plan.isOpen(x, y - 1, z)) walls.add(new BlockPos(x, y, z));
			}
		}
		for (int i = 0; i < chests && !walls.isEmpty(); i++) {
			BlockPos pos = walls.remove(random.nextInt(walls.size()));
			plan.container(pos, chest(pos.getX() > 0 ? Direction.WEST : Direction.EAST), CARGO);
		}
		for (int i = 0; i < barrels && !walls.isEmpty(); i++) {
			plan.container(walls.remove(random.nextInt(walls.size())), barrel(), i % 2 == 0 ? CARGO : STORES);
		}
		if (type != ShipType.CARRACK) return;

		// A carrack has a hold under its tween deck as well, and the bulk of its cargo rides there.
		int holdY = type.keelY() + 2;
		for (int z = 4; z < hull.bowZ() - 4; z += 4) {
			int w = hull.halfWidth(holdY, z) - 1;
			if (w < 1) continue;
			BlockPos pos = new BlockPos(random.nextBoolean() ? w : -w, holdY, z);
			if (plan.isOpen(pos.getX(), holdY, z)) plan.container(pos, barrel(), CARGO);
		}
	}

	// ---------------------------------------------------------------- rigging

	private void mast(int z, int top) {
		for (int y = type.keelY() + 1; y <= top; y++) {
			plan.set(0, y, z, wood.log().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
		}
	}

	private void masthead(int z, int top) {
		plan.banner(new BlockPos(0, top + 1, z), standingBanner());
	}

	/**
	 * A square sail hung from a yard across the ship, bellied forward the way wind from astern fills
	 * it: the middle of the canvas stands a block ahead of its edges. A band of the house's colour
	 * runs across its middle.
	 */
	private void squareSail(int mastZ, int yardY, int span, int bottomY) {
		for (int x = -span; x <= span; x++) {
			if (x == 0) continue;
			plan.set(x, yardY, mastZ, wood.log().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
		}
		int middle = (yardY + bottomY) / 2;
		for (int y = bottomY; y < yardY; y++) {
			for (int x = -span + 1; x <= span - 1; x++) {
				boolean belly = Math.abs(x) <= span - 3 && y > bottomY && y < yardY - 1;
				int z = belly ? mastZ + 1 : mastZ;
				if (x == 0 && !belly) continue;
				plan.set(x, y, z, Blocks.WOOL.pick(y == middle ? band : canvas).defaultBlockState());
			}
		}
	}

	/**
	 * A fore-and-aft sail set behind the mast: a boom along the foot and canvas rising toward the
	 * peak of the gaff at its after end, the house's colour along the head.
	 */
	private void gaffSail(int mastZ, int boomY, int aftZ, int peakY) {
		for (int z = aftZ; z < mastZ; z++) {
			plan.set(0, boomY, z, wood.log().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
		}
		int throatY = peakY - 2;
		for (int z = aftZ + 1; z < mastZ; z++) {
			double aft = (mastZ - z) / (double) (mastZ - aftZ);
			int head = throatY + (int) Math.round(aft * 2);
			for (int y = boomY + 1; y <= head; y++) {
				plan.set(0, y, z, Blocks.WOOL.pick(y == head ? band : canvas).defaultBlockState());
			}
		}
	}

	/** A triangle of canvas from the foremast down to the end of the bowsprit. */
	private void jib(int mastZ, int headY, int tipZ, int tipY) {
		int fromZ = mastZ + 1;
		int footY = deckY + 5;
		for (int z = fromZ; z < tipZ; z++) {
			double along = (z - mastZ) / (double) (tipZ - mastZ);
			int stay = (int) Math.round(headY + (tipY - headY) * along);
			double foot = (z - fromZ) / (double) (tipZ - fromZ);
			int bottom = (int) Math.round(footY + (tipY + 1 - footY) * foot);
			for (int y = bottom; y < stay; y++) {
				plan.set(0, y, z, Blocks.WOOL.pick(canvas).defaultBlockState());
			}
		}
	}

	/**
	 * A gun a side amidships, two on a carrack, each at the first of its stations that the company's
	 * workbenches have left room behind. Nothing here is random: a ship half written before there were guns
	 * has to draw the rest of herself the same.
	 */
	private void guns() {
		int[][] stations = switch (type) {
			case SLOOP -> new int[][] {{6, 7, 5}};
			case COG -> new int[][] {{8, 9, 11, 7, 12, 5}};
			case CARAVEL -> new int[][] {{11, 12, 10, 13, 15, 9, 16, 17}};
			case CARRACK -> new int[][] {{14, 15, 13, 16, 11}, {20, 19, 21, 22, 23}};
		};
		for (int[] choice : stations) {
			for (Direction out : new Direction[] {Direction.EAST, Direction.WEST}) {
				for (int z : choice) {
					BlockPos pos = new BlockPos(out.getStepX() * hull.halfWidth(deckY, z), deckY + 1, z);
					if (!roomForAGun(pos, out)) continue;
					plan.gun(pos, out);
					break;
				}
			}
		}
	}

	/** In a rail with nothing standing on it, open water ahead, and somewhere on deck to stand and serve it. */
	private boolean roomForAGun(BlockPos pos, Direction out) {
		BlockState rail = plan.get(pos.getX(), pos.getY(), pos.getZ());
		if (rail != fence() && rail != planks()) return false;
		BlockState over = plan.get(pos.getX(), pos.getY() + 1, pos.getZ());
		if (type.railOnly() ? !over.isAir() : over != fence() || !plan.isOpen(pos.getX(), pos.getY() + 2, pos.getZ())) return false;
		for (int ahead = 1; ahead <= 4; ahead++) {
			if (!plan.isOpen(pos.getX() + out.getStepX() * ahead, pos.getY(), pos.getZ())) return false;
		}
		int behind = pos.getX() - out.getStepX();
		return plan.isOpen(behind, pos.getY(), pos.getZ()) && plan.isOpen(behind, pos.getY() + 1, pos.getZ())
			&& plan.get(behind, pos.getY() - 1, pos.getZ()).isSolid();
	}

	/** What goes over a gun so nobody climbs out across it: the rail that is there, or on a boat with a rail only one high, the rail the gun stands in. */
	public static BlockState railOver(Blueprint plan, Blueprint.Gun gun) {
		BlockPos at = gun.pos();
		BlockState over = plan.get(at.getX(), at.getY() + 1, at.getZ());
		return over.isAir() ? plan.get(at.getX(), at.getY(), at.getZ()) : over;
	}

	/** Steps of {dy, dz} out from the bow; returns where the bowsprit ends. */
	private BlockPos bowsprit(int[][] steps) {
		int last = steps.length - 1;
		return path(steps, hull.bowZ(), i -> i < last - 1
			? wood.log().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z)
			: fence());
	}

	/**
	 * Blocks along the centreline at steps of {dy, dz} from a station, joined face to face: where a
	 * step moves both up and along, the corner between is filled from the step before. Two blocks
	 * that only touch at an edge are two things to a helm's flood fill, and the second gets left
	 * behind when the ship sails. Returns the last block.
	 */
	private BlockPos path(int[][] steps, int fromZ, IntFunction<BlockState> state) {
		BlockPos end = null;
		for (int i = 0; i < steps.length; i++) {
			int y = deckY + steps[i][0];
			int z = fromZ + steps[i][1];
			if (end != null && end.getY() != y && end.getZ() != z) {
				plan.set(0, end.getY(), z, state.apply(i));
			}
			plan.set(0, y, z, state.apply(i));
			end = new BlockPos(0, y, z);
		}
		return end;
	}

	/** Marks the wheel: the pilot sits aft of it, so it faces aft, and the seat is kept clear. */
	private void helm(int y, int z) {
		plan.helm(new BlockPos(0, y, z), Direction.NORTH);
	}

	/** A railed platform round the mast with a ladder up the mast's after face. Returns the floor y. */
	private int crowsNest(int mastZ, int y) {
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (dx == 0 && dz == 0) continue;
				plan.set(dx, y, mastZ + dz, trim.slab().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
				if (Math.abs(dx) == 2 || Math.abs(dz) == 2) plan.set(dx, y + 1, mastZ + dz, fence());
			}
		}
		for (int yy = deckY + 1; yy <= y; yy++) {
			plan.set(0, yy, mastZ - 1, ladder(Direction.NORTH, false));
		}
		return y;
	}

	private void sternFlag(int railY) {
		int stern = hull.sternZ(deckY);
		plan.set(0, railY, stern, fence());
		plan.set(0, railY + 1, stern, fence());
		plan.banner(new BlockPos(0, railY + 2, stern), standingBanner());
	}

	// ---------------------------------------------------------------- crew

	private ResourceKey<VillagerProfession> profession() {
		int total = 0;
		for (Map.Entry<ResourceKey<VillagerProfession>, Integer> entry : PROFESSIONS) total += entry.getValue();
		int roll = random.nextInt(total);
		for (Map.Entry<ResourceKey<VillagerProfession>, Integer> entry : PROFESSIONS) {
			roll -= entry.getValue();
			if (roll < 0) return entry.getKey();
		}
		throw new IllegalStateException("unreachable");
	}

	private int level() {
		int total = 0;
		for (int weight : LEVELS) total += weight;
		int roll = random.nextInt(total);
		for (int i = 0; i < LEVELS.length; i++) {
			roll -= LEVELS[i];
			if (roll < 0) return i + 1;
		}
		throw new IllegalStateException("unreachable");
	}

	/** Clear, floored, two-high spots on one level of the ship within a run of stations. */
	private List<BlockPos> spots(int y, int zFrom, int zTo) {
		List<BlockPos> found = new ArrayList<>();
		int hw = type.halfBeam + 2;
		for (int z = zFrom; z <= zTo; z++) {
			for (int x = -hw; x <= hw; x++) {
				BlockState floor = plan.get(x, y - 1, z);
				if (floor.isAir() || !floor.isSolid()) continue;
				if (!plan.isOpen(x, y, z) || !plan.isOpen(x, y + 1, z)) continue;
				BlockPos spot = new BlockPos(x, y, z);
				BlockPos wheel = plan.helm();
				if (wheel != null && (spot.equals(wheel) || spot.equals(wheel.relative(plan.helmFacing())))) continue;
				found.add(spot);
			}
		}
		return found;
	}

	/**
	 * The deck spots hard against the bulwark, where a workstation stands out of the way. Not beside
	 * the gangway, so the way aboard stays clear.
	 */
	private List<BlockPos> rail(List<BlockPos> deck, int gangwayZ) {
		List<BlockPos> rail = new ArrayList<>();
		for (BlockPos spot : deck) {
			if (Math.abs(spot.getZ() - gangwayZ) <= 1) continue;
			int w = hull.halfWidth(deckY, spot.getZ());
			if (w >= 2 && Math.abs(spot.getX()) == w - 1) rail.add(spot);
		}
		return rail;
	}

	/**
	 * Signs on {@code count} villagers, each with its profession, its level and its workstation at the
	 * rail. A villager whose workstation would not fit is not signed on: one aboard with nowhere to
	 * work would never restock.
	 */
	private void sailors(List<BlockPos> deck, List<BlockPos> rail, int count) {
		for (int i = 0; i < count && !rail.isEmpty(); i++) signOn(deck, rail, profession());
	}

	/** One villager of {@code profession}, its workstation on one of {@code benches}. */
	private void signOn(List<BlockPos> deck, List<BlockPos> benches, ResourceKey<VillagerProfession> profession) {
		if (benches.isEmpty()) return;
		BlockPos bench = benches.remove(random.nextInt(benches.size()));
		plan.set(bench, workstation(profession));
		deck.remove(bench);
		benches.removeIf(other -> other.distManhattan(bench) <= 1);
		station(deck, Blueprint.Hand.SAILOR, profession, level(), 1);
	}

	/** Puts {@code count} hands on random spots, keeping them a block apart from each other. */
	private void station(List<BlockPos> spots, Blueprint.Hand hand, ResourceKey<VillagerProfession> profession,
			int level, int count) {
		for (int i = 0; i < count && !spots.isEmpty(); i++) {
			BlockPos pos = spots.get(random.nextInt(spots.size()));
			plan.crew(pos, hand, profession, level);
			spots.removeIf(other -> other.distManhattan(pos) <= 2);
		}
	}

	// ---------------------------------------------------------------- block states

	private BlockState planks() {
		return wood.planks().defaultBlockState();
	}

	private BlockState deckPlanks() {
		return trim.planks().defaultBlockState();
	}

	private BlockState fence() {
		return trim.fence().defaultBlockState();
	}

	private static BlockState pane() {
		return Blocks.GLASS_PANE.defaultBlockState();
	}

	private BlockState ladder(Direction facing, boolean wet) {
		return Blocks.LADDER.defaultBlockState()
			.setValue(LadderBlock.FACING, facing)
			.setValue(LadderBlock.WATERLOGGED, wet);
	}

	private BlockState door(Direction facing, DoubleBlockHalf half) {
		return trim.door().defaultBlockState()
			.setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
			.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half)
			.setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.LEFT);
	}

	private BlockState lantern(boolean hanging) {
		return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
	}

	private static BlockState chest(Direction facing) {
		return Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
	}

	private static BlockState barrel() {
		return Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP);
	}

	private void bed(int x, int y, int z, Direction headward) {
		Block bed = Blocks.BED.pick(band);
		BlockState state = bed.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, headward);
		plan.set(x, y, z, state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
		plan.set(x + headward.getStepX(), y, z + headward.getStepZ(), state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
	}

	private BlockState standingBanner() {
		// Rotation 4 turns the face toward the ship's side, so the lozenge shows from abeam.
		return Blocks.BANNER.pick(plan.colours().field()).defaultBlockState().setValue(BannerBlock.ROTATION, 4);
	}
}
