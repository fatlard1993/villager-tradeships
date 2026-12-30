# Villager Tradeships - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Building

```bash
./gradlew build
```

The jar lands in `build/libs/`. Version targets live in `gradle.properties`.

The big-boats integration compiles against `../big-boats/build/libs/`, looking for the jar named by
the `mod_version` in big-boats' own `gradle.properties`, so build big-boats first. The tests read its
capacity table too. It is never bundled; at runtime the helm is only placed when big-boats is
installed.

The crew's sea clothes compile against `../pandorical/build/libs/` the same way, so build Pandorical
first too. It is never bundled and only a suggestion in `fabric.mod.json`: `integration/SeafarerClothes`
and `integration/ShipSounds` are the only classes that name a Pandorical type, and they are only
reached when Pandorical is loaded.

The ship's company compiles against `../village-quests/build/libs/` the same way, so build village-quests
first as well. `integration/ShipsCompany` and `integration/ShipsWork` are the only classes that name
a village-quests type, reached only when it is loaded; a village-quests from before `Vessels` existed
is caught at registration and logged, and the ships stay plain villages there.

The guns compile against `../block-cannon/build/libs/` the same way, so build block-cannon first too.
`integration/ShipGuns` is the only class that names one of its types, reached only when it is loaded.

## Where it came from

The hull, the rigging and the water soundings are Pillager Pirates', forked rather than shared: the
two mods' ships are meant to grow apart, and a shared library would tie every change to one to a
release of the other. `ship/Hull`, `worldgen/TradeshipStructure` and most of `ship/Shipwright`'s
fittings are still close to their pirate originals, so a fix to one is worth looking for in the other.

## Tests

```bash
./gradlew test
```

`ShipTest` draws every ship type across a few hundred seeds and holds three things a player taking a
ship depends on:

- **It fits its helm.** Counted the way a big-boats helm counts, against big-boats' own capacity
  for the ship's Tonnage, with a twentieth to spare. The cog is the tight one.
- **It is one piece.** A helm's flood fill goes face to face; anything joined only at an edge is left
  floating when the ship sails.
- **The hold stays dry.** The sea spreads sideways and down through air and through anything
  waterloggable.

`CrewTest` holds the company: every villager between the first level and the last, a workstation
of its profession aboard for each one, a wandering trader on every ship, and one captain on the
caravel and the carrack.

The game tests run in a client: `SmokeTest` brings a world up with the mod, and at the full level
(`-Ptest.level=full`, or `mc-test --full villager-tradeships`) `CrewAboard` puts a carrack to sea
through the piece worldgen uses and checks its company as a player finds it: every villager carrying
more trades than its own level alone gives, every wandering trader staying, and every villager
having claimed its workstation.

`GunsTest` holds where the guns go, and that a ship is drawn block for block as she was before there were
any. If you change how ships are drawn on purpose, its numbers change too: a ship half written in
somebody's world will not match herself.

`GunsAboard` puts a cog in a tank and checks what her company fires on. Give it a folder of jars to load
with `-Ptest.addMods=<folder>`: Block Cannon and Pandorical for the guns, and Big Boats too to check they
fall quiet once she is christened. Without Block Cannon it checks that her rail is whole. The first line it
prints says which it found.

`RaidOnTradeship` is a pirate raid from start to finish, at a level of its own: `-Ptest.level=raid` with
Pandorical, Block Cannon, Big Boats, Village Quests and Pillager Pirates in that folder.

## The guns

`Shipwright.guns` notes a place for each gun on the plan and draws nothing, as the helm is noted, and
`integration/ShipGuns` sets them there and is the company serving them. A villager goes only where its
brain says, so one called to a gun is given somewhere to walk to; a wandering trader is simply sent.

Pirates are known by having fired: a cannon shot whose owner is an illager. Nothing here names a class of
Pillager Pirates, only the tag it gives a crew that came to attack, who are left alone until they fire.

## How a ship gets built

- `ship/Shipwright` draws a whole ship into a `Blueprint` from its type and a seed, in the ship's
  own frame: bow toward +z, keel on x = 0, waterline at y = 0. It draws the company too, each
  villager with its profession and level, and sets its workstation on the deck it stands on. It
  never looks at the world, which is what lets every chunk the ship crosses redraw it and agree.
- `ship/Hull` is the hull as a solid: `inside(x, y, z)`. The shell is every inside block with outside
  next to it, so the hold is watertight by construction.
- `worldgen/TradeshipStructure` sounds the water before committing: deep water under the whole hull
  at full draft, open water in a ring well clear of it, at any of the four headings.
- `worldgen/TradeshipPiece` turns the blueprint to its heading and writes the part that lands in each
  chunk, then fills containers, puts the house lozenge on the banners, and spawns the hands whose
  anchor block is in that chunk.

## The company's trades

`ship/Crew` puts a villager aboard at its drawn level with the experience that level starts at (never
none: a first-level villager with none may still give up its profession). It does not make the
villager's offers. Some trades are explorer maps, made by searching the world for a structure, and
that search must not run on a worldgen thread; vanilla makes a villager's offers the first time
somebody trades with it, on the server thread, and so does this.

Vanilla only ever adds the trades of the level a villager has just reached. `mixin/VillagerMixin`
runs at the head of `Villager.updateTrades` while a crew villager's offer list is still empty, which
is the moment it is first filled, and adds each earlier level's trade set before vanilla adds its
current one. Only villagers with the `villager-tradeships-justfatlard.crew` entity tag are touched.

A wandering trader aboard has its despawn delay left at zero, which is the timer never started.

## The crew's clothes

Every hand is given the `villager-tradeships-justfatlard.crew` entity tag when it is spawned, which
is saved with it, and the captain `villager-tradeships-justfatlard.captain` as well. With Pandorical
loaded, `integration/SeafarerClothes` gives each tagged villager and wandering trader an entity
overlay every time it loads (Pandorical keeps overlays in memory only): the captain's sheet, the
sheet named for the villager's profession, or the sea trader's. A profession with no sheet of its
own, another mod's, wears the plain sailor's; `CrewTest` fails if any profession that can sign on is
one of those.

Pandorical draws an overlay on a villager above its biome, profession and level layers; anything
lower would be hidden under the profession's robe. The sheets leave the level badge clear so the
level still shows, and every villager cap covers the top five rows of the hat shell, which is where
the professions' own hats are. The farmer's and the fisherman's hats also reach out over the brim
plate, so the steward's and the lookout's hats have brims at least as wide.

The sixteen sheets in `assets/.../textures/entity/crew/` are drawn by `generate_seafarer_textures.py`,
pixel by pixel on the vanilla villager layout. It needs no Pillow and writes the same bytes every
run. `--preview DIR` also writes each sheet over a plains villager of its own profession or the
wandering trader, front and back and as the whole sheet, to look at: a profession's hat or robe
showing past its clothes shows there.

```bash
python3 generate_seafarer_textures.py --preview /tmp/crew
```

## The ship's company

Village Quests makes a village of any bell, so every villager ship becomes one. `ShipsCompany`
registers a `Vessels` finder that answers for a bell inside a tradeship structure, reading the seed
off its `TradeshipPiece`. For a ship big-boats has sailed away from where it was built, it reads the
seed off the crew standing near the bell instead: every hand carries a
`villager-tradeships-justfatlard.ship.<seed in hex>` tag. The seed names the ship (`ShipNames`), so a ship
keeps its name across restarts. Hands spawned before the ship tag existed are only found through the
structure.

The captain is renamed on every load to "Captain" plus the name Village Quests gave them, once.
Their three topics are universal dialogue options that only a captain returns. The port and wreck
searches are the ones a cartographer's map runs, at most once per captain per server run.

`ShipsWork` is the `aboard` generator: fetch quests for what a ship uses, some for anyone and some for
one profession. The sloop carries no bell, so none of this touches it.

## The skyship

She is a caravel with `"berth": "sky"` in her structure JSON. `ship/Berth` is the only switch: `Shipwright`
draws from paler woods and the sky's colours, `CloudBed` draws the cloud she lies in, and the piece binds
the helm Windborne and tags the hands `villager-tradeships-justfatlard.aloft`, which is how a trader knows
which stock to sell.

- **Nothing here names a class of Cloud Kingdoms.** `worldgen/CloudLayer` finds the cloud block and the
  islands' structure type by id in the game's registries. Every data file of hers carries a
  `fabric:load_conditions` on that mod, so without it none of them is loaded; tags name them
  `"required": false`.
- **Her cloud must never touch her.** Big Boats' flood fill takes any block it reaches, cloud included, and
  the patch would put her past her helm's rating. That leaves a gap a block wide, so the patch is two
  layers deep where the hull flares, and the upper layer's gap lies over the lower layer. The transom does
  not flare: astern the cloud is left out altogether, so the drop is open to see.
- **The bottom layer is at y=192.** Any lower and cloud floats up, into the hull.
- **Islands are avoided by arithmetic.** Where a random spread puts a structure is a function of the
  world seed, so `CloudLayer.islandNear` works out each island set's nearest candidates and loads nothing.
  It counts every candidate as an island.

`mc-test --full villager-tradeships` runs without Cloud Kingdoms, and `NoSkyWithoutClouds` holds that
nothing of hers is registered there. `./gradlew runClientGameTest -Ptest.level=full -Paloft` loads Cloud
Kingdoms and Big Boats too, and `SkyshipAloft` finds one the world generated, leaves her for a day and a
night, christens her and sails. The whole suite's run loads them all and does the same.

## Testing a change

`/place structure villager-tradeships-justfatlard:<ship> <x> <y> <z>` over deep ocean places one on
demand (it runs the same water check, so it refuses over land).
