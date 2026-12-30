package justfatlard.villager_tradeships.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Shots;
import justfatlard.village_quests.VillageQuests;
import justfatlard.villager_tradeships.ship.Berth;
import justfatlard.villager_tradeships.ship.Blueprint;
import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.ShipType;
import justfatlard.villager_tradeships.ship.Shipwright;
import justfatlard.villager_tradeships.worldgen.TradeshipPiece;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Pillager Pirates' own attack on a cog, from the sloop coming in to her slipping away, with both crews
 * left to do as they do. {@link RaidOnTradeship} loads it only when every mod it needs is there.
 */
final class PirateRaid {
	private static final int DEEP = 5;
	private static final long SEED = 7;
	private static final String RAIDER = "pillager-pirates-justfatlard.raider";

	private static boolean watching;
	private static int pirateShots;
	private static int crewShots;
	private static int crewShotsTooSoon;
	private static final Set<Entity> DEAD = new HashSet<>();
	private static final List<String> PLAYER_HURT_BY_CREW = new ArrayList<>();

	private final ClientGameTestContext context;
	private final TestSingleplayerContext world;
	private final Blueprint plan = Shipwright.draw(ShipType.COG, SEED);
	private final Method attack;
	private final List<String> failed = new ArrayList<>();
	private int passed;
	/** The middle of the cog, in the top of the water. Land lies to the west of her and open water only to the east. */
	private BlockPos berth;

	PirateRaid(ClientGameTestContext context, TestSingleplayerContext world) throws ReflectiveOperationException {
		this.context = context;
		this.world = world;
		attack = Class.forName("justfatlard.pillager_pirates.integration.Raids").getMethod("attack", ServerLevel.class, Villager.class);
	}

	/** What went wrong. */
	List<String> run() {
		listen();
		for (String each : List.of("gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "difficulty normal", "gamemode creative @a",
			"effect give @a minecraft:resistance infinite 3 true", "effect give @a minecraft:regeneration infinite 4 true")) world.getServer().runCommand(each);
		launch();
		face(Direction.WEST);
		raid();
		System.out.println("RAID " + passed + " passed, " + failed.size() + " failed");
		if (passed + failed.size() < 13) failed.add("only " + (passed + failed.size()) + " checks ran");
		return failed;
	}

	private void raid() {
		BlockPos bell = get(level -> BlockPos.betweenClosedStream(berth.offset(-6, 0, -12), berth.offset(6, 20, 12))
			.filter(at -> level.getBlockState(at).is(Blocks.BELL)).map(BlockPos::immutable).findFirst().orElse(null));
		boolean village = bell != null && until(700, level -> VillageQuests.getVillageManager().findNearestVillage(level, bell) != null);
		check("her bell is somewhere to have standing", village, "Village Quests knows no village there, bell at " + bell);
		if (!village) return;
		run(level -> VillageQuests.getReputationManager().setReputation(player(), bell, 200));

		// Only now, so nothing has had a reason to fire before she comes.
		world.getServer().runCommand("gamemode survival @a");
		watching = true;
		boolean came = until(1200, this::attack);
		check("a pirate sloop comes in on a tradeship", came, "she found nowhere to lie in a minute");
		if (!came) return;
		// While somebody looks she does not slip away, so what is left at the end can be counted.
		face(Direction.EAST);
		Map<BlockPos, Block> before = get(this::standing);
		context.waitTicks(200);
		check("the tradeship's crew hold their fire while she holds hers", get(level -> crewShots == 0), "they fired first");
		run(level -> ((ServerLevelData) level.getLevelData()).setGameTime(level.getGameTime() + 1200));
		check("the pirates open fire", until(1200, level -> pirateShots > 0), "no shot in a minute");
		until(2400, level -> crewShots > 0 && !DEAD.isEmpty() || raiders(level).isEmpty());
		check("the tradeship's crew answer", get(level -> crewShots > 0 && crewShotsTooSoon == 0), get(level -> crewShots + " shots, " + crewShotsTooSoon + " before the pirates'"));

		int byThemselves = get(level -> DEAD.size());
		boolean beaten = get(level -> raiders(level).isEmpty());
		System.out.println("RAID left to themselves: " + get(level -> pirateShots) + " pirate shots, " + get(level -> crewShots) + " answers, "
			+ byThemselves + " dead, pirates beaten: " + beaten);
		// A blow nobody lives through, at all of them but one: however it is done, only one may die.
		if (!beaten) {
			run(level -> {
				Raider pirate = raiders(level).getFirst();
				for (AbstractVillager hand : company(level).stream().skip(1).toList()) {
					hand.hurtServer(level, level.damageSources().mobAttack(pirate), 1000);
				}
			});
			context.waitTicks(5);
		}
		int dead = get(level -> DEAD.size());
		check("no more than one of the company dies", dead <= 1 && (beaten || dead == 1), dead + " died");

		// Somebody in her sight on the shore either side, whom nothing hurts, or a quiet gun has only had nobody to fire at.
		run(level -> {
			for (int side : new int[] {-17, 17}) {
				Villager ashore = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				ashore.setNoAi(true);
				ashore.setPersistenceRequired();
				ashore.snapTo(berth.getX() + 6.5, berth.getY() + 1, berth.getZ() + side + 0.5, 0, 0);
				ashore.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
				level.addFreshEntity(ashore);
			}
		});
		// They answer for thirty seconds after the pirates' last shot, and one may be in the air.
		context.waitTicks(700);
		int fired = get(level -> pirateShots + crewShots);
		context.waitTicks(300);
		int after = get(level -> pirateShots + crewShots) - fired;
		check("no gun fires once it is over", after == 0 && get(level -> level.getEntitiesOfClass(CannonShot.class, new AABB(berth).inflate(90)).isEmpty()), after + " more shots");
		String broken = get(level -> {
			Map<BlockPos, Block> now = standing(level);
			before.entrySet().removeIf(each -> now.get(each.getKey()) == each.getValue());
			return before.size() + " gone, such as " + before.entrySet().stream().findFirst();
		});
		check("no block of either ship or the land is broken", before.isEmpty(), broken);
		check("no shot of the tradeship's hurts the player", get(level -> PLAYER_HURT_BY_CREW.isEmpty()), PLAYER_HURT_BY_CREW.toString());
		int left = get(level -> VillageQuests.getReputationManager().getReputation(player(), bell));
		check("nobody loses standing by it", left >= 200, "200 became " + left);

		face(Direction.WEST);
		check("it ends by itself", until(400, level -> raiders(level).isEmpty()), "pirates are still there");
		watching = false;
		check("the player's own shot would have cost standing", costsStanding(bell), "it did not, so the check on standing proves nothing");
	}

	private boolean attack(ServerLevel level) {
		Villager mark = company(level).stream().filter(Villager.class::isInstance).map(Villager.class::cast).findFirst().orElseThrow();
		try {
			return (boolean) attack.invoke(null, level, mark);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private boolean costsStanding(BlockPos bell) {
		run(level -> {
			VillageQuests.getReputationManager().setReputation(player(), bell, 200);
			Villager victim = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			victim.setNoAi(true);
			victim.snapTo(berth.getX() - 13.5, berth.getY() + 1, berth.getZ() - 5.5, 0, 0);
			level.addFreshEntity(victim);
			victim.setHealth(1);
			Shots.fire(level, player(), new ItemStack(Items.STONE), 4, Vec3.atBottomCenterOf(berth.offset(-14, 1, 0)).add(0, 1.2, 0), 180, 0);
		});
		return until(100, level -> VillageQuests.getReputationManager().getReputation(player(), bell) < 200);
	}

	private void listen() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!watching || !(entity instanceof CannonShot shot)) return;
			if (shot.getOwner() instanceof Raider) pirateShots++;
			if (shot.getOwner() instanceof AbstractVillager) {
				crewShots++;
				if (pirateShots == 0) crewShotsTooSoon++;
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (watching && victim instanceof AbstractVillager) DEAD.add(victim);
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (watching && victim instanceof ServerPlayer && source.getEntity() instanceof AbstractVillager) PLAYER_HURT_BY_CREW.add(source.getMsgId() + " " + taken);
		});
	}

	/** Land with a long basin of deep water let into its east side, too narrow to lie across, and the cog at the near end. */
	private void launch() {
		run(level -> {
			BlockPos ground = player().blockPosition();
			berth = ground.offset(0, DEEP - 1, 0);
			for (BlockPos at : BlockPos.betweenClosed(ground.offset(-26, 0, -17), ground.offset(48, DEEP - 1, 17))) {
				int x = at.getX() - ground.getX();
				boolean wall = x <= -6 || x == 48 || Math.abs(at.getZ() - ground.getZ()) == 17 || at.getY() == ground.getY();
				level.setBlock(at, (wall ? Blocks.STONE : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			player().teleportTo(berth.getX() - 15.5, berth.getY() + 1, berth.getZ() + 0.5);
			new TradeshipPiece(ShipType.COG, Berth.SEA, berth, Rotation.NONE, SEED, plan).postProcess(level, level.structureManager(),
				level.getChunkSource().getGenerator(), RandomSource.create(SEED), BoundingBox.infinite(), ChunkPos.containing(berth), berth);
		});
		context.waitTicks(40);
		check("the tradeship has her guns and her company", get(level -> company(level).size() >= 3 && plan.guns().stream()
			.allMatch(gun -> level.getBlockEntity(TradeshipPiece.toWorld(berth, Rotation.NONE, ShipType.COG, gun.pos())) instanceof CannonBlockEntity)),
			"company of " + get(level -> company(level).size()));
	}

	/** Every block of both ships and of the land. */
	private Map<BlockPos, Block> standing(ServerLevel level) {
		Map<BlockPos, Block> found = new HashMap<>();
		for (BlockPos at : BlockPos.betweenClosed(berth.offset(-26, 1 - DEEP, -17), berth.offset(48, 24, 17))) {
			var state = level.getBlockState(at);
			if (!state.isAir() && !state.liquid()) found.put(at.immutable(), state.getBlock());
		}
		return found;
	}

	private List<AbstractVillager> company(ServerLevel level) {
		return level.getEntitiesOfClass(AbstractVillager.class, new AABB(berth).inflate(40), each -> each.isAlive() && Crew.isCrew(each));
	}

	private List<Raider> raiders(ServerLevel level) {
		return level.getEntitiesOfClass(Raider.class, new AABB(berth).inflate(90), each -> each.isAlive() && each.entityTags().contains(RAIDER));
	}

	private ServerPlayer player() {
		return world.getConnection().getServerPlayer();
	}

	private void face(Direction way) {
		context.runOnClient(client -> {
			client.player.setYRot(way.toYRot());
			client.player.setXRot(0);
		});
		context.waitTicks(10);
	}

	private void check(String name, boolean held, String otherwise) {
		System.out.println((held ? "PASS raid: " : "FAIL raid: ") + name + (held ? "" : " (" + otherwise + ")"));
		if (held) passed++;
		else failed.add(name + " (" + otherwise + ")");
	}

	private void run(GunsAboard.OnLevel what) {
		world.getServer().runOnServer(server -> what.run(server.overworld()));
	}

	private <T> T get(Function<ServerLevel, T> what) {
		return world.getServer().computeOnServer(server -> what.apply(server.overworld()));
	}

	private boolean until(int ticks, Function<ServerLevel, Boolean> what) {
		for (int waited = 0; waited < ticks; waited += 20) {
			if (get(what)) return true;
			context.waitTicks(20);
		}
		return get(what);
	}
}
