package justfatlard.villager_tradeships.gametest;

import justfatlard.big_boats.ship.Christening;

/** The test ship christened where she lies. Loaded only beside Big Boats. */
final class Christened {
	private Christened() {}

	/** Nothing, or why she could not be. */
	static String christen(GunsAboard game) {
		return game.get(level -> {
			Christening.Outcome outcome = Christening.launch(level, game.aboard(game.plan.helm()), ship -> {});
			return outcome instanceof Christening.Launched ? "" : "she was refused: " + outcome;
		});
	}
}
