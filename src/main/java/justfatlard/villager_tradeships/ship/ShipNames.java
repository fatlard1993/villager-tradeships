package justfatlard.villager_tradeships.ship;

import java.util.Random;

/**
 * What a ship is called, drawn from the seed it was built from, so the same ship has the same name
 * on every server start and in every world grown from the same seed.
 */
public final class ShipNames {
	private ShipNames() {}

	private static final String[] QUALITIES = {
		"Patient", "Honest", "Steady", "Thrifty", "Merry", "Faithful", "Weathered", "Quiet",
		"Lucky", "Fair", "Golden", "Green", "Evening", "Northern", "Second", "Careful"
	};

	private static final String[] THINGS = {
		"Gull", "Heron", "Tern", "Emerald", "Ledger", "Lantern", "Barrel", "Wheatsheaf",
		"Haddock", "Compass", "Kelp", "Lectern", "Anvil", "Bell", "Melon", "Swell"
	};

	private static final String[] OWNINGS = {
		"Wake", "Fortune", "Promise", "Errand", "Return", "Welcome", "Bargain", "Reckoning", "Rest", "Song"
	};

	/** Names a merchant's ship would carry with a straight face. */
	private static final String[] WHOLE = {
		"the Fair Measure", "the Full Hold", "the Good Price", "the Long Haul", "the Haggler",
		"the Second Opinion", "the Small Profit", "the Open Ledger"
	};

	public static String of(long seed) {
		Random random = new Random(seed ^ 0x5EAF4E5L);
		return switch (random.nextInt(8)) {
			case 0 -> WHOLE[random.nextInt(WHOLE.length)];
			case 1, 2, 3 -> "the " + THINGS[random.nextInt(THINGS.length)] + "'s " + OWNINGS[random.nextInt(OWNINGS.length)];
			default -> "the " + QUALITIES[random.nextInt(QUALITIES.length)] + " " + THINGS[random.nextInt(THINGS.length)];
		};
	}
}
