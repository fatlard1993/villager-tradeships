package justfatlard.villager_tradeships;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** What an operator can switch off, once there are guns to do it with. */
public final class TradeshipRules {
	private TradeshipRules() {}

	/** Whether a trading ship's crew fires her guns at whatever attacks them. */
	public static GameRule<Boolean> DEFEND;

	public static void register() {
		DEFEND = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MOBS)
			.buildAndRegister(Identifier.fromNamespaceAndPath(VillagerTradeships.MOD_ID, "ships_defend_themselves"));
	}
}
