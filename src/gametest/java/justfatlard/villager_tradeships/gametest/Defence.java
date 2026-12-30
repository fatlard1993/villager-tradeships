package justfatlard.villager_tradeships.gametest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Shots;
import justfatlard.villager_tradeships.ship.Crew;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The company at their guns: what they fire on, what they leave alone, and what their shots do. Loaded only beside Block Cannon. */
final class Defence {
	private static final String RAIDER = "pillager-pirates-justfatlard.raider";

	/** Shots gone up from the company's own guns, and everybody anything has hurt. */
	private static int shots;
	private static final Set<Entity> HURT = new HashSet<>();

	private final GunsAboard game;
	private final BlockPos quay;

	Defence(GunsAboard game) {
		this.game = game;
		this.quay = game.quay;
	}

	void run() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof CannonShot shot && shot.getOwner() instanceof AbstractVillager) shots++;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> HURT.add(victim));

		game.check("a cog has a loaded gun each side", game.get(level -> game.plan.guns().stream()
			.allMatch(gun -> level.getBlockEntity(game.aboard(gun.pos())) instanceof CannonBlockEntity cannon && !cannon.isEmpty())), "one is missing or empty");
		Map<BlockPos, Block> before = game.get(this::standing);

		game.world.getServer().runCommand("gamemode survival @a");
		game.run(level -> player().teleportTo(quay.getX() + 8.5, quay.getY(), quay.getZ() + 1.5));
		// Were they fired on and killed, nothing here would stay loaded for the checks that follow.
		game.world.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
		game.check("her company leaves a player alone", quietFor(200), "they fired");
		game.world.getServer().runCommand("gamemode creative @a");
		game.world.getServer().runCommand("effect clear @a");
		game.run(level -> player().teleportTo(quay.getX() + 8.5, quay.getY(), quay.getZ() + 8.5));

		game.run(level -> stand(level, EntityTypes.HUSK, 8, 1));
		game.check("and a monster that is after nobody", quietFor(200), "they fired");
		rule(false);
		game.run(level -> stand(level, EntityTypes.HUSK, 8, 1).setTarget(hand(level)));
		game.check("and everything, with the rule off", quietFor(200), "they fired");
		rule(true);
		Mob husk = game.get(level -> {
			Mob made = stand(level, EntityTypes.HUSK, 8, 1);
			made.setTarget(hand(level));
			return made;
		});
		game.check("they fire on a monster that is after one of them", !quietFor(600), "no shot in thirty seconds");
		game.check("and hit it", game.until(2400, level -> HURT.contains(husk)), "not once in two minutes");

		standDown();
		Mob pirate = game.get(level -> {
			Mob made = stand(level, EntityTypes.PILLAGER, 8, 1);
			made.addTag(RAIDER);
			made.setTarget(hand(level));
			return made;
		});
		game.check("they hold their fire while pirates hold theirs", quietFor(200), "they fired first");
		// Away over the land behind it, so all that is seen of it aboard is the shot going up.
		game.run(level -> Shots.fire(level, pirate, new ItemStack(Items.STONE), 4, pirate.getEyePosition().add(0, 1, 0), 90, -30));
		game.check("and fire back once pirates have fired", !quietFor(600), "no shot in thirty seconds");
		game.context.waitTicks(100);
		String gone = game.get(level -> {
			Map<BlockPos, Block> after = standing(level);
			before.entrySet().removeIf(each -> after.get(each.getKey()) == each.getValue());
			return before.toString();
		});
		game.check("no block of hers or the quay's is broken", gone.equals("{}"), gone);

		game.check("a shot of theirs hurts a monster", struck(EntityTypes.HUSK), "it did not");
		game.check("but not a villager in its way", !struck(EntityTypes.VILLAGER), "it did");
		game.check("nor a golem", !struck(EntityTypes.IRON_GOLEM), "it did");
		game.world.getServer().runCommand("gamemode survival @a");
		game.check("nor a player", !struck(EntityTypes.PLAYER), "it did");
		game.world.getServer().runCommand("gamemode creative @a");

		if (!FabricLoader.getInstance().isModLoaded("big-boats-justfatlard")) return;
		standDown();
		String launched = Christened.christen(game);
		game.check("she can be christened", launched.isEmpty(), launched);
		game.run(level -> stand(level, EntityTypes.HUSK, 8, 1).setTarget(hand(level)));
		game.check("once she is christened her guns are nobody's but her owner's", quietFor(200), "they fired");
	}

	/** Nothing left to fire at, and long enough for them to see it. */
	private void standDown() {
		game.run(this::clear);
		game.context.waitTicks(100);
	}

	/** Whether none of them fires for this long. */
	private boolean quietFor(int ticks) {
		game.run(level -> shots = 0);
		return !game.until(ticks, level -> shots > 0);
	}

	/** A trader's shot fired straight at one of these, six blocks off on the quay. Whether it was hurt. */
	private boolean struck(EntityType<?> type) {
		LivingEntity victim = game.get(level -> {
			clear(level);
			LivingEntity made;
			if (type == EntityTypes.PLAYER) {
				made = player();
				player().teleportTo(quay.getX() - 9.5, quay.getY(), quay.getZ() + 0.5);
			} else {
				made = spawn(level, type, -10, 0);
			}
			AbstractVillager gunner = (AbstractVillager) spawn(level, EntityTypes.WANDERING_TRADER, -2, 0);
			gunner.addTag(Crew.TAG);
			HURT.clear();
			return made;
		});
		game.context.waitTicks(5);
		game.run(level -> {
			AbstractVillager gunner = level.getEntitiesOfClass(AbstractVillager.class, new AABB(quay.offset(-2, 0, 0)).inflate(2), Crew::isCrew).getFirst();
			Shots.fire(level, gunner, new ItemStack(Items.STONE), 4, Vec3.atBottomCenterOf(quay.offset(-4, 0, 0)).add(0.4, 1.2, 0), 90, 0);
		});
		game.context.waitTicks(40);
		boolean hurt = game.get(level -> HURT.contains(victim));
		// A shot comes to rest by whoever it does not hurt, and a player picks it up. One that went by has shown nothing.
		boolean reached = hurt || game.get(level -> victim == player() && player().getInventory().contains(new ItemStack(Items.STONE))
			|| !level.getEntitiesOfClass(ItemEntity.class, victim.getBoundingBox().inflate(2.5), each -> each.getItem().is(Items.STONE)).isEmpty());
		game.check("a shot at the " + EntityType.getKey(type).getPath() + " reaches it", reached, "it went by");
		game.run(level -> {
			clear(level);
			player().teleportTo(quay.getX() + 8.5, quay.getY(), quay.getZ() + 8.5);
		});
		return hurt;
	}

	/** Alone on the quay, this far east and south of its middle: nothing before it is left there. */
	private Mob stand(ServerLevel level, EntityType<? extends Mob> type, int east, int south) {
		clear(level);
		return spawn(level, type, east, south);
	}

	private Mob spawn(ServerLevel level, EntityType<?> type, int east, int south) {
		Mob mob = (Mob) type.create(level, EntitySpawnReason.COMMAND);
		mob.setPos(quay.getX() + east + 0.5, quay.getY(), quay.getZ() + south + 0.5);
		mob.setNoAi(true);
		mob.setPersistenceRequired();
		level.addFreshEntity(mob);
		return mob;
	}

	private void clear(ServerLevel level) {
		level.getEntitiesOfClass(Entity.class, new AABB(quay).inflate(12, 12, 24), each -> !(each instanceof ServerPlayer)).forEach(Entity::discard);
	}

	private AbstractVillager hand(ServerLevel level) {
		return level.getEntitiesOfClass(AbstractVillager.class, new AABB(game.berth).inflate(12), Crew::isCrew).getFirst();
	}

	/** Every block that is not air or water, of the ship and of the quay facing her. */
	private Map<BlockPos, Block> standing(ServerLevel level) {
		Map<BlockPos, Block> found = new HashMap<>();
		for (BlockPos at : BlockPos.betweenClosed(quay.offset(-8, -2, -14), quay.offset(34, 18, 14))) {
			var state = level.getBlockState(at);
			if (!state.isAir() && !state.liquid()) found.put(at.immutable(), state.getBlock());
		}
		return found;
	}

	private void rule(boolean on) {
		game.world.getServer().runCommand("gamerule villager-tradeships-justfatlard:ships_defend_themselves " + on);
	}

	private ServerPlayer player() {
		return game.world.getConnection().getServerPlayer();
	}
}
