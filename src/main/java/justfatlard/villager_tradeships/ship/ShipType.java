package justfatlard.villager_tradeships.ship;

/**
 * The hulls a villager trading house puts to sea in, and the sloop wandering traders sail alone, and the dimensions each is drawn to.
 *
 * <p>Every ship is drawn bow toward +z with its keel on the centreline, and y measured from the
 * waterline: {@code y = 0} is the top layer of water, so the hull below it is what sits in the sea
 * and {@link #deck} is how high the main deck stands out of it.
 *
 * <p>{@link #tonnage} is the big-boats helm rating the ship is built to, and the one the helm aboard
 * carries. {@code ShipTest} holds every ship under the capacity big-boats gives that rating.
 *
 * <p>{@link #bilge} is the hull's cross-section from the keel up: how far each layer is pulled in from
 * the full beam. The first entry is always the keel itself, which is one block wide whatever it says.
 * Layers past the end of the array are full beam.
 */
public enum ShipType {
	SLOOP("sloop", 1, 11, 2, 1, 1, new int[] {2}, 0.6),
	COG("cog", 1, 14, 3, 2, 2, new int[] {3, 1}, 0.5),
	CARAVEL("caravel", 2, 22, 4, 3, 2, new int[] {4, 2, 1}, 0.7),
	CARRACK("carrack", 3, 30, 5, 4, 3, new int[] {5, 3, 2, 1}, 0.5);

	public final String id;
	public final int tonnage;
	public final int length;
	public final int halfBeam;
	public final int draft;
	public final int deck;
	private final int[] bilge;
	/** How sharply the bow closes in: 1 is a straight-sided wedge, lower is a fuller, rounder bow. */
	public final double bowFullness;

	ShipType(String id, int tonnage, int length, int halfBeam, int draft, int deck, int[] bilge, double bowFullness) {
		this.id = id;
		this.tonnage = tonnage;
		this.length = length;
		this.halfBeam = halfBeam;
		this.draft = draft;
		this.deck = deck;
		this.bilge = bilge;
		this.bowFullness = bowFullness;
	}

	/** Whether the ship's rail is a fence on the deck rather than one topping a planked bulwark. */
	public boolean railOnly() {
		return this == SLOOP || this == COG;
	}

	public int keelY() {
		return -draft;
	}

	/** How far the layer at {@code y} is pulled in from the full beam. */
	public int inset(int y) {
		int layer = y - keelY();
		return layer < bilge.length ? bilge[layer] : 0;
	}

	public static ShipType byId(String id) {
		for (ShipType type : values()) {
			if (type.id.equals(id)) return type;
		}
		throw new IllegalArgumentException("Unknown ship type: " + id);
	}
}
