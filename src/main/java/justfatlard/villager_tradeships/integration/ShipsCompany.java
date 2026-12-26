package justfatlard.villager_tradeships.integration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import justfatlard.village_quests.api.DialogueRegistry;
import justfatlard.village_quests.api.VillageQuestsAPI;
import justfatlard.village_quests.api.Vessels;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.ship.Bearing;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.ShipNames;
import justfatlard.villager_tradeships.worldgen.ShipStructureRegistration;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * The ship's company as Village Quests sees it, and the only class besides {@link ShipsWork} that
 * names its types. A tradeship's bell makes it a village there; this says it is a ship, what it is
 * called and what work its hands ask for, gives its captain the title, and gives the captain
 * something to say that only a captain would know.
 */
public final class ShipsCompany {
	private ShipsCompany() {}

	private static final String PORT = VillagerTradeships.MOD_ID + ":port";
	private static final String NEWS = VillagerTradeships.MOD_ID + ":news";
	private static final String CHARTS = VillagerTradeships.MOD_ID + ":charts";
	private static final String TITLE = "Captain ";

	/** The charts are shown to somebody the company trusts, not to anyone who climbs aboard. */
	private static final int CHARTS_REPUTATION = 25;
	/** How far the captain knows the coast: the radius, in chunks, that a cartographer's maps search. */
	private static final int KNOWN_WATERS = 50;
	/** How far from a bell the crew of a ship that has sailed from where it was built are looked for. */
	private static final double CREW_REACH = 16.0D;

	private static final Map<UUID, Optional<BlockPos>> PORTS = remembered();
	private static final Map<UUID, Optional<BlockPos>> WRECKS = remembered();

	public static void register() {
		Vessels.register(ShipsCompany::vessel);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && Crew.isCaptain(villager)) title(villager);
		});

		DialogueRegistry.registerUniversalDialogue((villager, player, reputation) -> !Crew.isCaptain(villager) ? List.of() : List.of(
			new DialogueRegistry.DialogueOption(PORT, Component.literal("Where's the nearest port?"), Integer.MIN_VALUE, Integer.MAX_VALUE),
			new DialogueRegistry.DialogueOption(NEWS, Component.literal("Any news from the other ports?"), Integer.MIN_VALUE, Integer.MAX_VALUE),
			new DialogueRegistry.DialogueOption(CHARTS, Component.literal("Could I see your charts?"), CHARTS_REPUTATION, Integer.MAX_VALUE)));
		DialogueRegistry.registerRichDialogueHandler(PORT, (villager, player, id) -> port(villager));
		DialogueRegistry.registerRichDialogueHandler(NEWS, (villager, player, id) -> news(villager));
		DialogueRegistry.registerRichDialogueHandler(CHARTS, (villager, player, id) -> charts(villager));
	}

	/** The ship whose bell this is: the tradeship built around it, or the company standing near it. */
	private static Vessels.@Nullable Vessel vessel(ServerLevel level, BlockPos bell) {
		Long seed = null;
		boolean aloft = false;
		@Nullable StructureStart start = level.structureManager().getStructureWithPieceAt(bell,
			holder -> holder.value().type() == ShipStructureRegistration.TRADESHIP);
		if (start != null) {
			for (StructurePiece piece : start.getPieces()) {
				if (piece instanceof TradeshipPiece ship) {
					seed = ship.seed();
					aloft = ship.berth() == Berth.SKY;
				}
			}
		}
		if (seed == null) {
			for (Villager hand : level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(CREW_REACH), Crew::isCrew)) {
				seed = Crew.ship(hand);
				aloft = Crew.isAloft(hand);
				if (seed != null) break;
			}
		}
		return seed == null ? null : new Vessels.Vessel(ShipNames.of(seed), aloft ? ShipsWork::offerAloft : ShipsWork::offer);
	}

	/** Gives a captain the title before the name the village gave them, once. */
	private static void title(Villager captain) {
		String name = VillageQuestsAPI.villagerName(captain);
		if (!name.startsWith(TITLE)) VillageQuestsAPI.renameVillager(captain, TITLE + name);
	}

	private static DialogueRegistry.Reply port(Villager captain) {
		BlockPos port = nearest(PORTS, captain, StructureTags.VILLAGE);
		if (port == null) {
			return DialogueRegistry.Reply.of("There isn't a village near enough for us to stop at. We trade with whoever comes "
				+ "out to the ship.")
				.walkAway("Fair enough.");
		}
		String name = VillageQuestsAPI.getVillageName(port);
		return DialogueRegistry.Reply.of((name != null ? name : "There's a village") + ", " + Bearing.of(captain.blockPosition(), port)
				+ (Crew.isAloft(captain)
					? ". They're nice people, and they pay in emeralds. It takes a while to get down there from up here, so be "
						+ "careful."
					: ". They're nice people, and they pay in emeralds."))
			.walkAway("Thank you, Captain.");
	}

	private static final String[] NEWS_LINES = {
		"If you give a dolphin some raw fish, it swims to the nearest shipwreck or treasure. That's how we find most of ours!",
		"Farmers will give you an emerald for wheat, and librarians will give you one for paper. If you grow wheat and sugar "
			+ "cane, you'll always have something to sell.",
		"Librarians sell enchanted books. If you want a good one, talk to every librarian you meet, because they all sell "
			+ "different ones.",
		"If you haven't slept for three nights, phantoms come after you. We make sure everybody on this ship gets some sleep.",
		"Turtles like seagrass. If you feed two of them, one goes back to the beach where it hatched and lays eggs. Please "
			+ "don't step on the eggs!"
	};

	private static final String[] ALOFT_NEWS_LINES = {
		"We can see pillager outposts from up here. They're tall dark towers, and there are a lot of crossbows inside, so stay "
			+ "well away.",
		"High up on the mountains it snows, even when it's raining down here. Bring some leather boots, so you don't sink into "
			+ "the powder snow.",
		"Every village has a bell. If you ring it, everybody runs indoors, so please only ring it when there's danger.",
		"If you're going to walk about up high, bring a potion of slow falling. You can brew one with a phantom membrane.",
		"Phantoms attack us when we've been awake too long. They're scared of cats, so I'd love to have a cat on this ship."
	};

	private static final String PIRATE_NEWS =
		"There are pillagers at sea now, with ships of their own. Watch out for them if you go sailing.";

	private static DialogueRegistry.Reply news(Villager captain) {
		var random = captain.getRandom();
		if (Crew.isAloft(captain)) {
			return DialogueRegistry.Reply.of(ALOFT_NEWS_LINES[random.nextInt(ALOFT_NEWS_LINES.length)])
				.walkAway("I'll remember that.");
		}
		boolean pirates = FabricLoader.getInstance().isModLoaded("pillager-pirates-justfatlard") && random.nextInt(3) == 0;
		return DialogueRegistry.Reply.of(pirates ? PIRATE_NEWS : NEWS_LINES[random.nextInt(NEWS_LINES.length)])
			.walkAway("I'll remember that.");
	}

	private static DialogueRegistry.Reply charts(Villager captain) {
		BlockPos wreck = nearest(WRECKS, captain, StructureTags.SHIPWRECK);
		if (wreck == null) {
			return DialogueRegistry.Reply.of("I don't have anything marked near here. Ask me again when we meet somewhere else.")
				.walkAway("Thanks for showing me.");
		}
		return DialogueRegistry.Reply.of("I've got a shipwreck marked on here. It's " + Bearing.of(captain.blockPosition(), wreck)
				+ ". Shipwrecks have chests in them, so there may be something worth finding. You'll need to dive for it.")
			.walkAway("I'll take a look.");
	}

	/** The nearest of a kind of structure to where the captain first said, remembered per captain. */
	private static @Nullable BlockPos nearest(Map<UUID, Optional<BlockPos>> known, Villager captain, TagKey<Structure> kind) {
		if (!(captain.level() instanceof ServerLevel level)) return null;
		return known.computeIfAbsent(captain.getUUID(), id ->
			Optional.ofNullable(level.findNearestMapStructure(kind, captain.blockPosition(), KNOWN_WATERS, false))).orElse(null);
	}

	/** Keeps the last few hundred captains' answers: a search per click is the cost of a cartographer's trade, not of a conversation. */
	private static Map<UUID, Optional<BlockPos>> remembered() {
		return new LinkedHashMap<>(16, 0.75F, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<UUID, Optional<BlockPos>> eldest) {
				return size() > 256;
			}
		};
	}
}
