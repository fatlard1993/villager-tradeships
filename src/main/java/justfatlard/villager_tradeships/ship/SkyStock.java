package justfatlard.villager_tradeships.ship;

import justfatlard.villager_tradeships.VillagerTradeships;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.trading.TradeSet;

import java.util.List;

/**
 * What a skyship's wandering trader sells, in the order its offers are listed: it buys what any ship
 * runs short of, then always sells the wind and the wings, then a couple of sundries, and now and then
 * a magic bean. The trades are data in {@code sky_trader}, loaded only beside Cloud Kingdoms, whose
 * bean and cloud they sell.
 */
public final class SkyStock {

	private SkyStock() {}

	public static final ResourceKey<TradeSet> GOODS = set("goods");
	public static final ResourceKey<TradeSet> SUNDRIES = set("sundries");
	public static final ResourceKey<TradeSet> BEAN = set("bean");
	public static final List<ResourceKey<TradeSet>> TRADE_SETS = List.of(SeaStock.BUYING, GOODS, SUNDRIES, BEAN);

	private static ResourceKey<TradeSet> set(String name) {
		return ResourceKey.create(Registries.TRADE_SET,
			Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "sky_trader/" + name));
	}
}
