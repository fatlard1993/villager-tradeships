package justfatlard.villager_tradeships.ship;

import justfatlard.villager_tradeships.VillagerTradeships;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.WorldGenLevel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Puts a ship's company aboard, once, during the one worldgen pass its chunk ever gets.
 *
 * <p>A villager comes aboard already at the level the blueprint drew for it, with the experience that
 * level starts at, so it carries on levelling from there when traded with. Its offers are not made
 * here: some trades are maps that search the world for a structure, and that search must not run on
 * a worldgen thread. They are made the first time somebody trades with it, as for any villager, and
 * {@code VillagerMixin} then stocks every level up to its own rather than only the last.
 *
 * <p>Every hand is marked persistent and carries the {@link #TAG} entity tag, saved with it, so the
 * company can be told from any other villager whenever it loads. A wandering trader aboard never
 * leaves: its despawn timer is never started.
 */
public final class Crew {

	private Crew() {}

	/** The entity tag every hand aboard is given at spawn. */
	public static final String TAG = VillagerTradeships.MOD_ID + ".crew";
	/** The one villager aboard who is the captain, besides being crew. */
	public static final String CAPTAIN_TAG = VillagerTradeships.MOD_ID + ".captain";

	/**
	 * Before the seed of the ship a hand was put aboard, in hex: how a ship's company is known as one
	 * ship once big-boats has sailed it away from where it was built.
	 */
	public static final String SHIP_TAG = VillagerTradeships.MOD_ID + ".ship.";

	/** Given besides {@link #TAG} to the hands of a skyship, who trade in what the sky gives. */
	public static final String ALOFT_TAG = VillagerTradeships.MOD_ID + ".aloft";

	/** Sailors come from every village there is, so their dress is drawn rather than taken from the sea. */
	private static final List<ResourceKey<VillagerType>> TYPES = List.of(VillagerType.DESERT, VillagerType.JUNGLE,
		VillagerType.PLAINS, VillagerType.SAVANNA, VillagerType.SNOW, VillagerType.SWAMP, VillagerType.TAIGA);

	public static boolean isCrew(Entity entity) {
		return entity.entityTags().contains(TAG);
	}

	public static boolean isCaptain(Entity entity) {
		return entity.entityTags().contains(CAPTAIN_TAG);
	}

	public static boolean isAloft(Entity entity) {
		return entity.entityTags().contains(ALOFT_TAG);
	}

	/** The seed of the ship this hand was put aboard, or null for one put aboard before hands knew it. */
	public static @Nullable Long ship(Entity entity) {
		for (String tag : entity.entityTags()) {
			if (!tag.startsWith(SHIP_TAG)) continue;
			try {
				return Long.parseUnsignedLong(tag.substring(SHIP_TAG.length()), 16);
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return null;
	}

	public static void spawn(WorldGenLevel level, BlockPos pos, Blueprint.Crew hand, RandomSource random, long ship,
			Berth berth) {
		List<String> tags = new ArrayList<>(List.of(TAG, SHIP_TAG + Long.toHexString(ship)));
		if (berth == Berth.SKY) tags.add(ALOFT_TAG);
		try {
			switch (hand.hand()) {
				case SAILOR -> villager(level, pos, hand, random, false, tags);
				case CAPTAIN -> villager(level, pos, hand, random, true, tags);
				case TRADER -> trader(level, pos, random, tags);
			}
		} catch (Exception e) {
			// A missing hand is a quieter ship, not a broken chunk.
			VillagerTradeships.LOGGER.error("Could not place {} at {}", hand.hand(), pos, e);
		}
	}

	/**
	 * One villager, finished before it is handed to the world: during worldgen the chunk takes its copy
	 * of an entity the moment it is added, so anything set afterwards is set on nothing.
	 *
	 * <p>The experience is never left at nothing. A villager at the first level with none is one the
	 * game still lets give up its profession, and one aboard that had not yet claimed its workstation
	 * would wander the deck jobless and take whichever it found first.
	 */
	private static void villager(WorldGenLevel level, BlockPos pos, Blueprint.Crew hand, RandomSource random,
			boolean captain, List<String> tags) {
		Villager villager = EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (villager == null) return;
		villager.snapTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
		villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);

		RegistryAccess registries = level.registryAccess();
		VillagerData data = villager.getVillagerData()
			.withType(registries, TYPES.get(random.nextInt(TYPES.size())))
			.withProfession(registries, hand.profession())
			.withLevel(hand.level());
		villager.setVillagerData(data);
		villager.setVillagerXp(Math.max(1, VillagerData.getMinXpPerLevel(hand.level())));
		// Its brain was made for the profession it was created with, none: left so, it takes any
		// workstation and lets each go the tick after, never working, never restocking.
		villager.refreshBrain(level.getLevel());

		villager.setPersistenceRequired();
		tags.forEach(villager::addTag);
		if (captain) villager.addTag(CAPTAIN_TAG);
		level.addFreshEntityWithPassengers(villager);
	}

	private static void trader(WorldGenLevel level, BlockPos pos, RandomSource random, List<String> tags) {
		WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (trader == null) return;
		trader.snapTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, random.nextFloat() * 360.0F, 0.0F);
		trader.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
		// Zero is the timer never started: a trader the spawner sends counts down from its own.
		trader.setDespawnDelay(0);
		trader.setPersistenceRequired();
		tags.forEach(trader::addTag);
		level.addFreshEntityWithPassengers(trader);
	}
}
