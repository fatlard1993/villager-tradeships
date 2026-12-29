package justfatlard.villager_tradeships.integration;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.villager_tradeships.VillagerTradeships;
import justfatlard.villager_tradeships.worldgen.ShipStructureRegistration;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Tells a player's richer ambience when they are aboard or alongside a trading ship, as
 * {@code value("villager-tradeships-justfatlard:aboard")}, so the hull creaks and the sails take the
 * wind. The strands that listen ship in this mod's assets.
 */
public final class ShipSounds {
	private ShipSounds() {}

	private static final String VALUE = VillagerTradeships.MOD_ID + ":aboard";
	private static final int EVERY = 40;
	private static final Map<UUID, Boolean> told = new HashMap<>();

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % EVERY != 0) return;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) tell(player);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> told.remove(handler.getPlayer().getUUID()));
	}

	private static void tell(ServerPlayer player) {
		boolean aboard = aboard(player.level(), player.blockPosition());
		if (told.getOrDefault(player.getUUID(), false) == aboard) return;
		told.put(player.getUUID(), aboard);
		try {
			PandoricalApi.setAmbience(player, VALUE, aboard ? 1.0F : 0.0F);
		} catch (LinkageError olderPandorical) {
			// A Pandorical from before ambience values: nothing to tell.
		}
	}

	public static boolean aboard(ServerLevel level, BlockPos pos) {
		// Asking what stands on land still being made holds the server until it is made.
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return false;
		boolean aboard = false;
		var structures = level.structureManager();
		for (var entry : structures.getAllStructuresAt(pos).entrySet()) {
			var structure = entry.getKey();
			if (structure.type() != ShipStructureRegistration.TRADESHIP || !startsThere(level, entry.getValue())) continue;
			// Null where the chunk only refers to a ship whose start is elsewhere and not inside it.
			var start = structures.getStructureAt(pos, structure);
			// The world keeps a ship's structure where she was built after Big Boats sails her off; heard only while her hull stands there.
			if (start != null && !start.getPieces().isEmpty() && stands(level, start.getBoundingBox())) {
				aboard = true;
				break;
			}
		}
		return aboard;
	}

	/** Whether the chunks these structures start in are all there: one that is not would be waited for. */
	public static boolean startsThere(ServerLevel level, LongSet starts) {
		for (long start : starts) if (level.getChunkSource().getChunkNow(ChunkPos.getX(start), ChunkPos.getZ(start)) == null) return false;
		return true;
	}

	/** Something of the hull down the middle of her footprint: not open air or water. */
	private static boolean stands(ServerLevel level, BoundingBox box) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(box.getCenter().getX(), 0, box.getCenter().getZ());
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null) return false;
		for (int y = box.maxY(); y >= box.minY(); y--) {
			var state = level.getBlockState(pos.setY(y));
			if (!state.isAir() && state.getFluidState().isEmpty()) return true;
		}
		return false;
	}
}
