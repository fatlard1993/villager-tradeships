package justfatlard.villager_tradeships.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractVillager.class)
public interface AbstractVillagerAccess {

	@Accessor("offers")
	@Nullable MerchantOffers villagerTradeships$offers();

	@Invoker("addOffersFromTradeSet")
	void villagerTradeships$addOffersFromTradeSet(ServerLevel level, MerchantOffers offers, ResourceKey<TradeSet> trades);
}
