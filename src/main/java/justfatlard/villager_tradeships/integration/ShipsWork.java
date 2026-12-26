package justfatlard.villager_tradeships.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import justfatlard.village_quests.quest.FetchItemQuest;
import justfatlard.village_quests.quest.VillagerQuest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Work a ship's company asks for: what wears out, runs out or goes over the side at sea, and what a
 * deckhand cannot get without making land. Offered ahead of a village's ordinary work, about half
 * the time, by Village Quests through {@code Vessels}.
 */
final class ShipsWork {
	private ShipsWork() {}

	/** How often a turn at the ship's own work turns up anything, rather than leaving it to the usual. */
	private static final float CHANCE = 0.8F;

	/** @param profession who asks it, by profession path, or null for anyone aboard */
	private record Need(@Nullable String profession, Item item, int count, int shift, String ask) {}

	private static final List<Need> NEEDS = List.of(
		new Need(null, Items.BREAD, 12, 3,
			"Our bread has gone moldy and the crew is hungry. Would you bring us 12 loaves of bread?"),
		new Need(null, Items.BAKED_POTATO, 10, 3,
			"The stove went out and we can't cook. Would you bring us 10 baked potatoes?"),
		new Need(null, Items.WOOL.white(), 8, 3,
			"Our sail is torn. Would you bring me 8 white wool, so I can mend it?"),
		new Need(null, Items.STRING, 16, 3,
			"Our ropes are wearing out. Would you bring me 16 string, so I can make new ones?"),
		new Need(null, Items.DRIED_KELP_BLOCK, 4, 3,
			"The ship is leaking. If I pack dried kelp into the gaps, the water stays out. Would you bring me 4 dried kelp "
				+ "blocks?"),
		new Need(null, Items.LANTERN, 2, 3,
			"One of our lanterns fell into the sea. Would you bring me 2 lanterns, so we have a spare?"),
		new Need(null, Items.SPRUCE_LOG, 6, 3,
			"Part of our mast broke in a storm. Would you bring me 6 spruce logs, so I can mend it?"),
		new Need("fisherman", Items.TROPICAL_FISH_BUCKET, 1, 5,
			"I've never seen a tropical fish up close. Would you bring me a live one in a bucket? They live in warm seas."),
		new Need("cartographer", Items.SPYGLASS, 1, 5,
			"I'm drawing a map of the coast, but I can't see far enough. Would you bring me a spyglass? You make one from "
				+ "copper and an amethyst shard."),
		new Need("cartographer", Items.COMPASS, 1, 4,
			"Our compass is broken. Would you bring me a new one? You make them from iron and redstone."),
		new Need("librarian", Items.INK_SAC, 6, 3,
			"I write down everywhere we go, and I've run out of ink. Would you bring me 6 ink sacs? You get them from squid."),
		new Need("cleric", Items.APPLE, 10, 4,
			"We haven't had any fresh fruit for a month. Would you bring us 10 apples?"),
		new Need("cleric", Items.HONEY_BOTTLE, 3, 3,
			"One of the crew has a bad cough, and honey would help. Would you bring me 3 bottles of honey?"),
		new Need("butcher", Items.PORKCHOP, 8, 3,
			"We've run out of meat. Would you bring us 8 raw porkchops?"),
		new Need("farmer", Items.POTATO, 16, 3,
			"I'd like to plant some potatoes at the next place we stop. Would you bring me 16 potatoes?"),
		new Need("leatherworker", Items.LEATHER, 6, 3,
			"Everybody's boots are letting the water in. Would you bring me 6 leather, so I can mend them?"),
		new Need("armorer", Items.IRON_INGOT, 6, 3,
			"The anchor chain is rusty and I'm afraid it will break. Would you bring me 6 iron ingots, so I can make a new one?"),
		new Need("toolsmith", Items.IRON_INGOT, 6, 3,
			"The handle of our water pump snapped. Would you bring me 6 iron ingots, so I can make a new one?"),
		new Need("weaponsmith", Items.IRON_INGOT, 6, 3,
			"We've only got one sword on this ship, and it's rusty. Would you bring me 6 iron ingots, so I can make some new "
				+ "ones?")
	);

	/** What a skyship's company asks for: they are short of everything a cloud does not grow. */
	private static final List<Need> ALOFT_NEEDS = List.of(
		new Need(null, Items.BREAD, 12, 3,
			"We can't grow wheat on a ship, and we've run out of bread. Would you bring us 12 loaves?"),
		new Need(null, Items.WOOL.white(), 8, 3,
			"The wind tore our sail. Would you bring me 8 white wool, so I can mend it before it gets worse?"),
		new Need(null, Items.STRING, 16, 3,
			"I tie myself on with a rope when I climb the mast, and it's nearly worn through. Would you bring me 16 string, so "
				+ "I can make a new one?"),
		new Need(null, Items.WATER_BUCKET, 1, 3,
			"We've run out of water up here. Would you bring me a bucket of water?"),
		new Need(null, Items.LANTERN, 2, 3,
			"One of our lanterns fell over the side. Would you bring me 2 lanterns, so we have a spare?"),
		new Need("cartographer", Items.SPYGLASS, 1, 5,
			"I'm drawing a map, but I can't make out the villages from up here. Would you bring me a spyglass? You make one "
				+ "from copper and an amethyst shard."),
		new Need("librarian", Items.INK_SAC, 6, 3,
			"I write down everywhere we go, and I've run out of ink. Would you bring me 6 ink sacs? You get them from squid."),
		new Need("cleric", Items.HONEY_BOTTLE, 3, 3,
			"It's cold and windy up here, and everybody has a sore throat. Would you bring me 3 bottles of honey?"),
		new Need("leatherworker", Items.LEATHER, 6, 3,
			"It's cold up here and everybody's boots have holes in them. Would you bring me 6 leather, so I can mend them?")
	);

	static @Nullable VillagerQuest offer(Villager villager, String villagerName, int reputation, Random random) {
		return offer(NEEDS, villager, villagerName, random);
	}

	static @Nullable VillagerQuest offerAloft(Villager villager, String villagerName, int reputation, Random random) {
		return offer(ALOFT_NEEDS, villager, villagerName, random);
	}

	private static @Nullable VillagerQuest offer(List<Need> needs, Villager villager, String villagerName, Random random) {
		if (random.nextFloat() >= CHANCE) return null;
		Identifier key = BuiltInRegistries.VILLAGER_PROFESSION.getKey(
			(VillagerProfession) villager.getVillagerData().profession().value());
		String profession = key != null ? key.getPath() : "none";

		List<Need> theirs = new ArrayList<>();
		for (Need need : needs) {
			if (need.profession() == null || need.profession().equals(profession)) theirs.add(need);
		}
		Need need = theirs.get(random.nextInt(theirs.size()));
		return new FetchItemQuest(villagerName, villager.getUUID(), need.item(), need.count(), need.shift())
			.withAsk(need.ask());
	}
}
