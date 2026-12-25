package justfatlard.villager_tradeships.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;
/**
 * A villager trading ship riding on open water, or in a cloud of her own.
 *
 * <p>The biome list only says where a ship may be looked for. Whether one actually goes there is
 * decided here, by sounding the water it would sit in: every point under the hull has to be sea deep
 * enough to float it with a block to spare, and a ring well clear of it has to be open water too. A
 * chunk that is ocean by biome but half beach, or a river too narrow to turn in, is turned down. The
 * ship is tried at all four headings before the chunk gives up on it, so a long channel still gets
 * a ship lying along it.
 *
 * <p>A ship whose {@code berth} is the sky needs none of that. She needs Cloud Kingdoms, whose cloud she
 * lies in, no island of its near enough to touch, and no mountain reaching up to her keel.
 *
 * <p>{@code terrain_adaptation} has to stay {@code none} in the JSON: there is no terrain under a
 * ship to adapt, only sea floor well below the keel.
 */
public class TradeshipStructure extends Structure {

	public static final MapCodec<TradeshipStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
		instance.group(
			Structure.settingsCodec(instance),
			ExtraCodecs.NON_EMPTY_STRING
				.fieldOf("ship")
				.forGetter(structure -> structure.ship.id),
			ExtraCodecs.NON_EMPTY_STRING
				.optionalFieldOf("berth", Berth.SEA.id)
				.forGetter(structure -> structure.berth.id)
		).apply(instance, TradeshipStructure::new));

	/** Clear water kept beside the hull at full depth. */
	private static final int BERTH = 2;
	/** How far out the surface has to stay open, so a ship is not moored in a pond. */
	private static final int SEA_ROOM = 12;

	/** Open sky kept between a skyship's patch of cloud and the nearest island there could be. */
	private static final int SKY_ROOM = 24;
	/** Open air kept under a skyship's keel, over the highest ground below: room for the tallest tree and more. */
	private static final int GROUND_CLEARANCE = 32;

	private final ShipType ship;
	private final Berth berth;

	public TradeshipStructure(StructureSettings settings, String ship, String berth) {
		super(settings);
		this.ship = ShipType.byId(ship);
		this.berth = Berth.byId(berth);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		return berth == Berth.SKY ? aloft(context) : afloat(context);
	}

	private Optional<GenerationStub> aloft(GenerationContext context) {
		if (CloudLayer.cloud() == null) return Optional.empty();

		long seed = context.random().nextLong();
		Rotation heading = Rotation.getRandom(context.random());
		Blueprint plan = Shipwright.draw(ship, berth, seed);
		BoundingBox box = plan.bounds();
		int reach = Math.max(box.maxX(), Math.max(ship.length / 2 - box.minZ(), box.maxZ() - ship.length / 2));
		if (CloudLayer.islandNear(context.registryAccess(), context.seed(), context.chunkPos(),
				CloudLayer.ISLAND_REACH + reach + SKY_ROOM)) {
			return Optional.empty();
		}

		// A block over the bottom of the layer: the lower of her two layers of cloud lies on it.
		BlockPos origin = new BlockPos(context.chunkPos().getMiddleBlockX(), CloudLayer.HEIGHT + 1,
			context.chunkPos().getMiddleBlockZ());
		if (!overOpenGround(context, origin, reach)) return Optional.empty();
		return Optional.of(new GenerationStub(origin, builder ->
			builder.addPiece(new TradeshipPiece(ship, berth, origin, heading, seed, plan))));
	}

	/** The ground under her middle and the four corners of her patch, asked of the noise and not of any chunk. */
	private boolean overOpenGround(GenerationContext context, BlockPos origin, int reach) {
		int highest = origin.getY() + ship.keelY() - GROUND_CLEARANCE;
		int[][] points = {{0, 0}, {reach, reach}, {-reach, reach}, {reach, -reach}, {-reach, -reach}};
		for (int[] point : points) {
			if (context.chunkGenerator().getFirstFreeHeight(origin.getX() + point[0], origin.getZ() + point[1],
					Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()) > highest) {
				return false;
			}
		}
		return true;
	}

	private Optional<GenerationStub> afloat(GenerationContext context) {
		int waterTop = context.chunkGenerator().getSeaLevel() - 1;
		BlockPos origin = new BlockPos(
			context.chunkPos().getMiddleBlockX(),
			waterTop,
			context.chunkPos().getMiddleBlockZ());

		// Drawn here and carried on the piece: the piece writes the ship one chunk at a time and every
		// one of those chunks has to agree on it.
		long seed = context.random().nextLong();
		Rotation first = Rotation.getRandom(context.random());

		for (int turn = 0; turn < 4; turn++) {
			Rotation heading = Rotation.values()[(first.ordinal() + turn) % 4];
			if (!seaworthy(context, origin, heading)) continue;

			Blueprint plan = Shipwright.draw(ship, seed);
			return Optional.of(new GenerationStub(origin, builder ->
				builder.addPiece(new TradeshipPiece(ship, berth, origin, heading, seed, plan))));
		}
		return Optional.empty();
	}

	private boolean seaworthy(GenerationContext context, BlockPos origin, Rotation heading) {
		int reach = ship.halfBeam + BERTH;
		int stern = -2;
		int bow = ship.length + 1;

		// The centreline first: most failures are land under the middle of the ship, and it is the
		// cheapest place to find out.
		for (int z = stern; z <= bow; z += 3) {
			if (!deepWater(context, origin, heading, 0, z)) return false;
		}
		for (int z = stern; z <= bow; z += 3) {
			if (!deepWater(context, origin, heading, reach, z)) return false;
			if (!deepWater(context, origin, heading, -reach, z)) return false;
		}

		int room = ship.halfBeam + SEA_ROOM;
		int[][] ring = {
			{0, stern - SEA_ROOM}, {0, bow + SEA_ROOM},
			{room, ship.length / 2}, {-room, ship.length / 2},
			{room, stern - SEA_ROOM / 2}, {-room, stern - SEA_ROOM / 2},
			{room, bow + SEA_ROOM / 2}, {-room, bow + SEA_ROOM / 2},
		};
		for (int[] point : ring) {
			if (!openWater(context, origin, heading, point[0], point[1])) return false;
		}
		return true;
	}

	/** Water from the surface down past the keel, with nothing standing on it. */
	private boolean deepWater(GenerationContext context, BlockPos origin, Rotation heading, int x, int z) {
		NoiseColumn column = column(context, origin, heading, x, z);
		int waterTop = origin.getY();
		if (!column.isEmpty(waterTop + 1)) return false;
		for (int y = waterTop - ship.draft - 1; y <= waterTop; y++) {
			if (!water(column, y)) return false;
		}
		return true;
	}

	private boolean openWater(GenerationContext context, BlockPos origin, Rotation heading, int x, int z) {
		NoiseColumn column = column(context, origin, heading, x, z);
		int waterTop = origin.getY();
		return column.isEmpty(waterTop + 1) && water(column, waterTop);
	}

	/** A noise column holds solid ground as null, and only fluids and air as blocks. */
	private static boolean water(NoiseColumn column, int y) {
		BlockState block = column.getBlock(y);
		return block != NoiseColumn.SOLID && block.getFluidState().is(FluidTags.WATER);
	}

	private NoiseColumn column(GenerationContext context, BlockPos origin, Rotation heading, int x, int z) {
		BlockPos at = TradeshipPiece.toWorld(origin, heading, ship, new BlockPos(x, 0, z));
		return context.chunkGenerator().getBaseColumn(at.getX(), at.getZ(), context.heightAccessor(),
			context.randomState());
	}

	@Override
	public StructureType<?> type() {
		return ShipStructureRegistration.TRADESHIP;
	}
}
