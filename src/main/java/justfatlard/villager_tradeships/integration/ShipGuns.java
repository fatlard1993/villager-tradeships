package justfatlard.villager_tradeships.integration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import justfatlard.block_cannon.Ballistics;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.block_cannon.CannonBlock;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Land;
import justfatlard.villager_tradeships.TradeshipRules;
import justfatlard.villager_tradeships.ship.Crew;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Guns in a trading ship's rail and the company who fire them, when Block Cannon is installed.
 *
 * <p>They only ever defend: a monster that is after a villager, theirs or anybody's, and pirates
 * once those have opened fire. Never a player, whatever the player does, and a villager's shot hurts only monsters. Stone and gravel only, and a mob's
 * shot places nothing, so no gun of theirs changes a block of their ship or anybody's.
 *
 * <p>Only reached behind an {@code isModLoaded} check, as {@link BigBoatsHelm} is.
 */
public final class ShipGuns {
	private ShipGuns() {}

	/** How near a monster comes before it is fired on, and how far off pirates who have opened fire are answered. */
	private static final double REACH = 32;
	private static final double ANSWER_REACH = 48;
	/** Nothing is looked at with no player this near to see it. */
	private static final double AWAKE = 64;
	/** From the ship's bell to the first shot, and from one shot to the next, for the whole ship. */
	private static final int WARNING = 40;
	private static final int BETWEEN = 120;
	/** Long enough out of sight, and they stand down. */
	private static final int LOST = 60;
	private static final int CHARGE = 4;
	/** Nearer than this a gun is loaded with gravel. */
	private static final double POINT_BLANK = 9;
	private static final double AT_THE_GUN = 4;
	private static final double SAME_SHIP = 40;
	/** Pirates who have fired are answered for this long after their last shot, and so is whoever stands with them. */
	private static final int REMEMBERED = 600;
	private static final double SAME_CREW = 20;
	/** The tag Pillager Pirates gives a crew that came to attack: they lie off a full minute before they fire. */
	private static final String RAIDER = "pillager-pirates-justfatlard.raider";

	private static final Set<AbstractVillager> CREW = new HashSet<>();
	private static final Map<CannonBlockEntity, Duty> DUTIES = new HashMap<>();
	/** Pirates who have fired a cannon, and the server tick of their last shot. */
	private static final Map<AbstractIllager, Integer> FIRED = new HashMap<>();

	/** One hand at one gun, and what it is trained on. */
	private static final class Duty {
		private final AbstractVillager gunner;
		private LivingEntity mark;
		private int wait = WARNING;
		private int unseen;
		private double miss;

		private Duty(AbstractVillager gunner, LivingEntity mark) {
			this.gunner = gunner;
			this.mark = mark;
		}
	}

	/** Stands a gun in the rail, of the rail's wood, packed and loaded, with rail over it. */
	public static void place(WorldGenLevel level, BlockPos pos, Direction out, BlockState rail) {
		String wood = BuiltInRegistries.BLOCK.getKey(rail.getBlock()).getPath().replace("_fence", "");
		level.setBlock(pos, BlockCannon.cannon(wood).defaultBlockState().setValue(CannonBlock.FACING, out), Block.UPDATE_CLIENTS);
		level.setBlock(pos.above(), rail, Block.UPDATE_CLIENTS);
		level.getChunk(pos).markPosForPostProcessing(pos.above());
		if (level.getBlockEntity(pos) instanceof CannonBlockEntity cannon) pack(cannon, Items.STONE);
	}

	private static void pack(CannonBlockEntity cannon, Item load) {
		cannon.setItem(0, new ItemStack(Items.GUNPOWDER, CHARGE));
		cannon.setItem(1, new ItemStack(load));
	}

	public static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof AbstractVillager hand && Crew.isCrew(hand)) CREW.add(hand);
			if (entity instanceof CannonShot shot && shot.getOwner() instanceof AbstractIllager pirate) FIRED.put(pirate, level.getServer().getTickCount());
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof AbstractVillager hand) CREW.remove(hand);
			if (entity instanceof AbstractIllager pirate) FIRED.remove(pirate);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			CREW.clear();
			DUTIES.clear();
			FIRED.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (CREW.isEmpty()) return;
			if (server.getTickCount() % 20 == 0) {
				FIRED.values().removeIf(at -> server.getTickCount() - at > REMEMBERED);
				CREW.forEach(ShipGuns::lookOut);
			}
			DUTIES.entrySet().removeIf(duty -> !serve(duty.getKey(), duty.getValue()));
		});
	}

	/** Sends an idle hand to a gun near them that has something in its sights. The captain keeps to the cabin. */
	private static void lookOut(AbstractVillager hand) {
		if (!hand.isAlive() || Crew.isCaptain(hand) || !(hand.level() instanceof ServerLevel level) || !defends(level)) return;
		if (!level.hasNearbyAlivePlayer(hand.getX(), hand.getY(), hand.getZ(), AWAKE)) return;
		if (DUTIES.values().stream().anyMatch(duty -> duty.gunner == hand)) return;
		if (!Land.ready(level, hand.position(), 8)) return;
		BlockPos feet = hand.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-7, -1, -7), feet.offset(7, 1, 7))) {
			if (!(level.getBlockState(pos).getBlock() instanceof CannonBlock)) continue;
			if (!(level.getBlockEntity(pos) instanceof CannonBlockEntity gun) || gun.held() || DUTIES.containsKey(gun)) continue;
			LivingEntity mark = mark(level, gun);
			if (mark == null || christened(level, gun.getBlockPos())) continue;
			if (shipmates(gun) == 0) {
				Vec3 at = gun.pivot();
				level.playSound(null, at.x, at.y, at.z, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3, 1);
			}
			DUTIES.put(gun, new Duty(hand, mark));
			return;
		}
	}

	private static boolean defends(ServerLevel level) {
		return level.getDifficulty() != Difficulty.PEACEFUL && level.getGameRules().get(TradeshipRules.DEFEND);
	}

	private static boolean christened(ServerLevel level, BlockPos pos) {
		return FabricLoader.getInstance().isModLoaded("big-boats-justfatlard") && BigBoatsHelm.christened(level, pos);
	}

	/** How many other guns of the same ship are being served. */
	private static int shipmates(CannonBlockEntity gun) {
		return (int) DUTIES.keySet().stream()
			.filter(other -> other != gun && other.getLevel() == gun.getLevel() && other.getBlockPos().closerThan(gun.getBlockPos(), SAME_SHIP)).count();
	}

	/** One tick at a gun. Whether to stay at it. */
	private static boolean serve(CannonBlockEntity gun, Duty duty) {
		AbstractVillager gunner = duty.gunner;
		if (gun.isRemoved() || gun.held() || !gunner.isAlive() || gunner.isRemoved() || !(gun.getLevel() instanceof ServerLevel level)
			|| gunner.level() != level || !defends(level)) return false;
		if (level.getGameTime() % 10 == 0) {
			if (sees(level, gun, duty.mark)) {
				duty.unseen = 0;
			} else {
				LivingEntity other = mark(level, gun);
				if (other != null) duty.mark = other;
				else if ((duty.unseen += 10) >= LOST) return false;
			}
			if (christened(level, gun.getBlockPos())) return false;
		}
		Vec3 at = gun.pivot();
		if (gunner.position().distanceToSqr(at) > 2 * 2) goTo(gunner, gun.getBlockPos());
		gunner.getLookControl().setLookAt(duty.mark);
		Vec3 aim = aim(gun, duty.mark);
		boolean trained = aim != null && gun.swing((float) (aim.x + duty.miss), (float) aim.y);
		if (duty.wait > 0) duty.wait--;
		if (duty.wait > 0 || !trained || duty.unseen > 0 || gunner.position().distanceToSqr(at) > AT_THE_GUN * AT_THE_GUN) return true;
		pack(gun, duty.mark.position().closerThan(at, POINT_BLANK) ? Items.GRAVEL : Items.STONE);
		if (gun.light(gunner)) {
			duty.wait = BETWEEN * (1 + shipmates(gun));
			duty.miss = (level.getRandom().nextDouble() - 0.5) * 8;
			LivingEntity next = mark(level, gun);
			if (next != null) duty.mark = next;
		}
		return true;
	}

	/** A villager walks where its brain says and nowhere else; one with somewhere to be does not run from what it sees. */
	private static void goTo(AbstractVillager gunner, BlockPos gun) {
		if (gunner.isSleeping()) gunner.stopSleeping();
		if (gunner instanceof Villager) gunner.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(gun, 0.6F, 1));
		else gunner.getNavigation().moveTo(gun.getX() + 0.5, gun.getY(), gun.getZ() + 0.5, 0.6);
	}

	/** What this gun fires on next: the nearest there is. */
	private static @Nullable LivingEntity mark(ServerLevel level, CannonBlockEntity gun) {
		Vec3 at = gun.pivot();
		LivingEntity best = null;
		for (LivingEntity each : level.getEntitiesOfClass(LivingEntity.class, new AABB(gun.getBlockPos()).inflate(ANSWER_REACH))) {
			if ((best == null || each.distanceToSqr(at) < best.distanceToSqr(at)) && sees(level, gun, each)) best = each;
		}
		return best;
	}

	/** Whether they may fire on this at all: a monster after a villager, or pirates who fired first. */
	private static boolean attacks(LivingEntity who) {
		if (!(who instanceof Mob mob && mob instanceof Enemy)) return false;
		if (mob.entityTags().contains(RAIDER)) return openedFire(mob);
		return mob.getTarget() instanceof AbstractVillager || openedFire(mob);
	}

	private static boolean openedFire(Mob mob) {
		return mob instanceof AbstractIllager
			&& FIRED.keySet().stream().anyMatch(pirate -> pirate.level() == mob.level() && pirate.closerThan(mob, SAME_CREW));
	}

	private static boolean sees(ServerLevel level, CannonBlockEntity gun, LivingEntity who) {
		if (!who.isAlive() || who.level() != level || !attacks(who)) return false;
		double reach = who instanceof Mob mob && openedFire(mob) ? ANSWER_REACH : REACH;
		if (!who.position().closerThan(gun.pivot(), reach) || aim(gun, who) == null) return false;
		// A line of sight over land still being made would hold the server until it is.
		if (!Land.ready(level, gun.pivot(), who.position(), 1)) return false;
		Vec3 over = gun.pivot().add(gun.getBlockState().getValue(CannonBlock.FACING).getUnitVec3());
		return level.clip(new ClipContext(over, who.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
	}

	/**
	 * The yaw and pitch, as x and y, that put a shot on somebody. Null where the gun would have to fire
	 * back over its own deck, or up into the rail above it.
	 */
	private static @Nullable Vec3 aim(CannonBlockEntity gun, LivingEntity who) {
		Vec3 to = who.getBoundingBox().getCenter().subtract(gun.pivot());
		double across = Math.sqrt(to.x * to.x + to.z * to.z);
		double yaw = Math.toDegrees(Math.atan2(-to.x, to.z));
		float off = Ballistics.wrap((float) yaw - gun.getBlockState().getValue(CannonBlock.FACING).toYRot());
		double pitch = Ballistics.aim(Ballistics.speed(CHARGE), across, to.y);
		if (Math.abs(off) > 65 || Double.isNaN(pitch) || pitch < -18 || pitch > 50) return null;
		return new Vec3(yaw, pitch, 0);
	}
}
