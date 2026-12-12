package justfatlard.villager_tradeships.ship;

import justfatlard.villager_tradeships.VillagerTradeships;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.trading.TradeSet;

import java.util.List;

/**
 * What a ship's wandering trader sells and buys, in the order its offers are listed: the buying first,
 * as vanilla lists a trader's, then the sea goods, then one rare piece. The trades themselves are data,
 * in data/villager-tradeships-justfatlard/{trade_set,villager_trade,tags/villager_trade}/sea_trader.
 */
public final class SeaStock {

	private SeaStock() {}

	public static final ResourceKey<TradeSet> BUYING = set("buying");
	public static final ResourceKey<TradeSet> GOODS = set("goods");
	public static final ResourceKey<TradeSet> RARE = set("rare");
	public static final List<ResourceKey<TradeSet>> TRADE_SETS = List.of(BUYING, GOODS, RARE);

	private static ResourceKey<TradeSet> set(String name) {
		return ResourceKey.create(Registries.TRADE_SET,
			Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "sea_trader/" + name));
	}
}
