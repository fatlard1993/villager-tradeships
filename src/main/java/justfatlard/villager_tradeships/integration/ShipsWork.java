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
			"The biscuit's gone soft and the soft's gone green. Twelve loaves would see us to the next port."),
		new Need(null, Items.BAKED_POTATO, 10, 3,
			"Cook let the stove go out in the swell and the stores went cold and wet. Ten baked potatoes, if you can spare the fire."),
		new Need(null, Items.WOOL.white(), 8, 3,
			"The sail split along a seam in the last blow. Eight white wool and I'll have it patched by dusk."),
		new Need(null, Items.STRING, 16, 3,
			"Every line on this ship is chafed through somewhere. Sixteen string and I can lay up rope that'll hold."),
		new Need(null, Items.DRIED_KELP_BLOCK, 4, 3,
			"The seams are weeping below. Dried kelp packed tight stops them. Four bales would do it."),
		new Need(null, Items.LANTERN, 2, 3,
			"The stern lantern went over the side. Two more, so there's a spare the next time it happens."),
		new Need(null, Items.SPRUCE_LOG, 6, 3,
			"Lost a spar in the squall. Spruce bends before it breaks, and that's what you want up there. Six logs."),
		new Need("fisherman", Items.TROPICAL_FISH_BUCKET, 1, 5,
			"There's a fish in the warm water that's every colour at once. Bring me one alive, in a bucket. I won't believe it till I see it."),
		new Need("cartographer", Items.SPYGLASS, 1, 5,
			"I can't chart a coast I can't see. Bring me a spyglass and the first fair copy is yours."),
		new Need("cartographer", Items.COMPASS, 1, 4,
			"The compass got soaked and points wherever it likes now. A dry one, please. This one can be a paperweight."),
		new Need("librarian", Items.INK_SAC, 6, 3,
			"The log's being kept in charcoal because the ink ran out. Six ink sacs, before the charcoal smudges what's left."),
		new Need("cleric", Items.APPLE, 10, 4,
			"Half the crew's gums are going soft. Fresh fruit is the cure and we haven't seen any in a month. Ten apples."),
		new Need("cleric", Items.HONEY_BOTTLE, 3, 3,
			"There's a hand below with a cough that won't quit, and I've nothing to give him. Three bottles of honey."),
		new Need("butcher", Items.PORKCHOP, 8, 3,
			"We're out of salt pork. Eight raw chops and I'll salt them down myself."),
		new Need("farmer", Items.POTATO, 16, 3,
			"I keep seed potatoes for whatever land we put in at next. Sixteen of them, please, firm ones."),
		new Need("leatherworker", Items.LEATHER, 6, 3,
			"Every boot aboard lets in the sea. Six leather and I'll resole the worst of them."),
		new Need("armorer", Items.IRON_INGOT, 6, 3,
			"The anchor chain's rusted through two links. Six iron and I can forge new ones."),
		new Need("toolsmith", Items.IRON_INGOT, 6, 3,
			"The pump handle snapped clean off. Six iron and I can make one that won't."),
		new Need("weaponsmith", Items.IRON_INGOT, 6, 3,
			"We've a cutlass between the lot of us, and it's rusted into its scabbard. Six iron and nobody has to find out how bad that is.")
	);

	/** What a skyship's company asks for: they are short of everything a cloud does not grow. */
	private static final List<Need> ALOFT_NEEDS = List.of(
		new Need(null, Items.BREAD, 12, 3,
			"Nothing grows on a cloud. We've tried. Twelve loaves would see us to the next one."),
		new Need(null, Items.WOOL.white(), 8, 3,
			"The wind took a piece out of the mainsail. Eight white wool, and I'll have it patched before it takes the rest."),
		new Need(null, Items.STRING, 16, 3,
			"I tie myself on when I go aloft, and the line's down to a thread. Sixteen string, please. Soon."),
		new Need(null, Items.WATER_BUCKET, 1, 3,
			"All this cloud and not a drop to drink. One bucket of water, if you can get it up here without spilling."),
		new Need(null, Items.LANTERN, 2, 3,
			"The stern lantern went over the side. It was a long time before we heard it land. Two more, please."),
		new Need("cartographer", Items.SPYGLASS, 1, 5,
			"From up here every village is the same brown dot. Bring me a spyglass and I'll put the right names on them."),
		new Need("librarian", Items.INK_SAC, 6, 3,
			"The log's being kept in charcoal because the ink ran out. Six ink sacs, before the charcoal smudges what's left."),
		new Need("cleric", Items.HONEY_BOTTLE, 3, 3,
			"The air's thin and everyone's throat is raw with it. Three bottles of honey."),
		new Need("leatherworker", Items.LEATHER, 6, 3,
			"It's cold up here, and every boot aboard lets the wind in. Six leather and I'll resole the worst of them.")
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
