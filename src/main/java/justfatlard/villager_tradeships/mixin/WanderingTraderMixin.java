package justfatlard.villager_tradeships.mixin;

import justfatlard.villager_tradeships.ship.Crew;
import justfatlard.villager_tradeships.ship.SeaStock;
import justfatlard.villager_tradeships.ship.SkyStock;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A wandering trader aboard a ship carries sea stock instead of the hedgerow goods one ashore does:
 * what the sea gives and what can only be had overseas, a rare piece among it, and it buys what a ship
 * runs short of. Aboard a skyship it carries sky stock the same way. One that walks in from land is untouched.
 */
@Mixin(WanderingTrader.class)
public abstract class WanderingTraderMixin {

	@Inject(method = "updateTrades", at = @At("HEAD"), cancellable = true)
	private void villagerTradeships$shipStock(ServerLevel level, CallbackInfo ci) {
		WanderingTrader self = (WanderingTrader) (Object) this;
		if (!Crew.isCrew(self)) return;
		AbstractVillagerAccess access = (AbstractVillagerAccess) self;
		MerchantOffers offers = self.getOffers();
		for (ResourceKey<TradeSet> stock : Crew.isAloft(self) ? SkyStock.TRADE_SETS : SeaStock.TRADE_SETS) {
			access.villagerTradeships$addOffersFromTradeSet(level, offers, stock);
		}
		ci.cancel();
	}
}
