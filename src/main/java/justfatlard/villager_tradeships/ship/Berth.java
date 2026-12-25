package justfatlard.villager_tradeships.ship;

/** What a ship lies in: open water, or the cloud layer where Cloud Kingdoms has made cloud something to lie in. */
public enum Berth {
	SEA("sea"),
	SKY("sky");

	public final String id;

	Berth(String id) {
		this.id = id;
	}

	public static Berth byId(String id) {
		for (Berth berth : values()) {
			if (berth.id.equals(id)) return berth;
		}
		throw new IllegalArgumentException("Unknown berth: " + id);
	}
}
