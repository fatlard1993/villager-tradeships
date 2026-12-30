# Villager Tradeships

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/villager-tradeships"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Villagers have put to sea.

Out on open water there are trading ships now: whole, afloat, and crewed by villagers who already know their trade. They are built the way [Pillager Pirates](https://github.com/fatlard1993/pillager-pirates)' ships are, two woods, flared hulls, log masts, a raised stern with a cabin in it, but these fly a trading house's colours, carry cargo instead of plunder, and are glad to see you.

![A carrack afloat: three masts, square sails banded in her house's colour, flags at every masthead, her lookout in the crow's nest](screenshots/carrack.jpg)

## What to know first

- **Four ships**: the sloop is the wandering traders' own boat, out on the water without a village behind it. The cog, the caravel and the carrack belong to villager trading houses.
- **Out at sea.** A ship only goes where it would actually float, roughly one to every 380 blocks of open ocean.
- **With [Cloud Kingdoms](https://github.com/fatlard1993/cloud-kingdoms) installed, one hangs in the sky**: the skyship, a caravel in pale wood lying in a patch of cloud of her own, selling wind charges, breeze rods and phantom membrane. From the ground you see her keel.
- **Every ship has a boarding ladder up each side amidships**, with a gate in the rail at the top. Swim or row up to it.
- **Every villager aboard comes with a profession and a level already**, and has every level's trades. **They restock**, and **wandering traders** sail on every ship, and stay. **They carry sea stock.**
- With [Village Quests](https://github.com/fatlard1993/village-quests) on the server, each villager ship is a company of its own, not a village. With [Big Boats](https://github.com/fatlard1993/big-boats) installed, every ship has a helm at its wheel. With [Block Cannon](https://github.com/fatlard1993/block-cannon) installed, every new ship has guns in her rail, and her company fires them at whatever attacks.

## Learn more

- [The ships](docs/ships.md): each kind's size, rig and company, how each is drawn, and what the chests hold.
- [Finding and boarding one](docs/finding-and-boarding.md): where ships go, and the ladders, hatches and crow's nest aboard.
- [The company](docs/company.md): the crew's levels and trades, restocking, the wandering traders' sea stock, and what each hand wears.
- [With other mods](docs/other-mods.md): a ship's company with Village Quests, sailing one home with Big Boats, and her guns with Block Cannon.

## For server owners

### Finding one with a command

```
/locate structure #villager-tradeships-justfatlard:tradeship
```

or name a particular kind, e.g. `villager-tradeships-justfatlard:carrack`.

### Changing it

Everything about where ships go and what is on them is datapack data under `data/villager-tradeships-justfatlard/`, and can be overridden by a datapack of your own:

- `worldgen/structure_set/tradeships.json`: how often ships appear, and the mix of kinds. `skyships.json` beside it is the skyship's.
- `tags/worldgen/biome/has_structure/tradeship.json`: which biomes are searched. The water check still has the final say.
- `loot_table/chests/`: the three chests.
- `villager_trade/`, `trade_set/` and their tags: what the wandering traders aboard sell, `sea_trader` at sea and `sky_trader` aloft.
- `worldgen/structure/<ship>.json`: the `spawn_overrides` there keeps monsters from spawning on deck at night.

### Installing

Server-side, with [Fabric API](https://modrinth.com/mod/fabric-api). The ships are built entirely from vanilla blocks and mobs, so on a server without Pandorical players connect with an unmodified client and see everything. Pandorical is optional: with it on the server the company wear sea clothes, and every Java player needs it on their own game to join. Singleplayer works too. It targets the Minecraft, Fabric Loader and Fabric API versions declared in this mod's `gradle.properties`.

### Development

Building, the tests and how a ship is drawn are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
