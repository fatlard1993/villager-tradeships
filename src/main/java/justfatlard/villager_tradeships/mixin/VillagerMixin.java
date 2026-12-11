package justfatlard.villager_tradeships.mixin;

import justfatlard.villager_tradeships.ship.Crew;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A ship's villager is stocked with every level's trades up to its own, the way one that worked its
 * way up would be.
 *
 * <p>Vanilla adds a level's trades as a villager reaches it, so one that starts above the first level
 * would otherwise offer only its last level's handful. This runs when its offers are first made, which
 * is the moment its empty list is being filled, and only for the crew.
 */
@Mixin(Villager.class)
public abstract class VillagerMixin {

	@Inject(method = "updateTrades", at = @At("HEAD"))
	private void villagerTradeships$stockEarlierLevels(ServerLevel level, CallbackInfo ci) {
		Villager self = (Villager) (Object) this;
		if (!Crew.isCrew(self)) return;
		MerchantOffers offers = ((AbstractVillagerAccess) self).villagerTradeships$offers();
		if (offers == null || !offers.isEmpty()) return;
		VillagerData data = self.getVillagerData();
		for (int earlier = 1; earlier < data.level(); earlier++) {
			ResourceKey<TradeSet> trades = data.profession().value().getTrades(earlier);
			if (trades != null) {
				((AbstractVillagerAccess) self).villagerTradeships$addOffersFromTradeSet(level, offers, trades);
			}
		}
	}
}
