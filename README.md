# Map++

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/map-plus-plus"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Maps and compasses get slots of their own, and an equipped map becomes a minimap you can actually read.

![A map framed on the floor, standing up as the land it shows: a river through low hills, cut through down the sides](screenshots/relief.jpg)

## What this mod does

A map is a thing you hold, which means it is a thing you are not holding a sword with. Carrying one costs a hotbar slot and every glance at it costs the use of your hand, so in practice nobody navigates by map: they make one, look at it once, and put it in a chest.

Here a map and a compass each get **a slot of their own** on the inventory screen, and a map sitting in that slot draws itself in the corner of your screen, live, while your hands stay free.

## The slots

Two extra squares on the vanilla inventory screen: one that takes a map, one that takes a compass: regular, lodestone, or recovery. Any map with something drawn on it goes in the map slot, the explorer maps included; a blank map does not, since there is nothing on it to show. Shift-clicking a map or compass in your inventory puts one in its slot when the slot is empty, the way armour goes on, and shift-clicking it there takes it back out. They persist across sessions and across deaths, and they are ordinary inventory as far as everything else is concerned.

## The minimap

A map in the slot is drawn in a screen corner, updating as you move.

**Your own marker is vanilla's.** The same white arrow the game draws on a held map, rotated to your heading, so there is nothing new to learn about reading it.

**Other players are diamonds.** Anyone standing inside the area the map covers shows as a diamond in the colour their dot has on the locator bar, whether or not they carry the map and whether or not your compass has Mob Sight (a compass enchantment; see [Enchantments](#enchantments)). Spectators and invisible players are left off, the way the locator bar leaves them off. So is anyone who turned off "Show me on maps" on Pandorical's page of their settings.

**Places other mods mark are on it too.** Shared places from [TP Me Plz](https://github.com/fatlard1993/tp-me-plz), portals from [Player Portals](https://github.com/fatlard1993/player-portals), ships from [Big Boats](https://github.com/fatlard1993/big-boats) and photos from [Redstone Photography](https://github.com/fatlard1993/redstone-photography), each where it is on the map; with [Web Map](https://github.com/fatlard1993/web-map) on the server, the homes, villages, map signs and beacons it shows as well. Your own private TP Me Plz places show on your map and nobody else's. Anything another mod publishes to Pandorical's map markers shows up the same way, with nothing to install here. Places with a banner on the web map get a banner here, the rest a small square in their colour. "Minimap shows places" in the Map++ settings turns them off. Nothing is shown to a player [Spawn Lock](https://github.com/fatlard1993/spawn-lock) is still holding at the spawn, and a home is left off while its owner hides from maps.

**A compass adds a bearing.** With one in the compass slot, the minimap gains a marker for whatever the compass is pointed at: a lodestone, your last death for a recovery compass, world spawn for a plain one. If that target is off the edge of the map it is clamped to the correct edge and turned outward, which is how vanilla draws an off-map decoration, so the direction is still readable when the distance is not.

The compass's own needle is drawn small in the bottom-left corner of the map, so you can see which way it points without doing the arithmetic yourself.

**A compass with no map** gets the corner to itself: a needle rotated to where you are looking, and under it the way you are facing and the distance, as in `NW  120m`. A death compass or a lodestone you are walking back to is one bearing and one number, and the map is the part you do not need. With nothing to point at in the world you are in, nothing is drawn. A compass with Mob Sight or Block Magnet draws a radar here instead; see [Enchantments](#enchantments).

**A radar and a map share the corner.** A Mob Sight or Block Magnet radar is not hidden by a map: it moves out of the map's way, stacked past it along the screen edge (under a map at the top of the screen, over one at the bottom) or beside it, as the player chooses. The map is the overview; the radar is what is close, and how far above or below.

**The fishing minigame gets the screen.** While [Minedew Fishing](https://github.com/fatlard1993/minedew-fishing)'s minigame is up, the minimap, the needle and the radar all stand aside, and come back once it is over.

## Maps under a roof

Vanilla draws a map in the Nether, or any other dimension with a ceiling, as brown noise: looking down from the top meets only the roof. Here such a map is drawn as a slice at the height of whoever holds it. Open floor below head height is drawn as the ground it is, shaded for its slopes, lava as lava; rock at head height is drawn as the walls around it. Walk a tunnel and the map shows the tunnel. Climb above the roof and the roof is drawn instead.

The slice is taken where the holder stands, so one map filled in at two heights shows each part as it was seen. Each pixel's slice height is kept, which is what lets a framed Nether map stand up; see [Maps on the floor](#maps-on-the-floor).

## The cartography table

The table already copies a map onto a blank map and widens one with paper. It now does the same two things for compasses.

**A lodestone compass copies.** Put it in the map slot and a plain compass in the other, and two come out pointing at the same lodestone. The plain one is the blank, the way an empty map is for a map copy.

**A compass marks a map.** Put the map in the map slot and any compass in the other, and the map comes out with an X where the compass points: its lodestone, your last death for a recovery compass, world spawn for a plain one. The place has to be on the map (same dimension, inside its edges), or the table offers nothing, the way it offers nothing for a map that cannot be widened any further. The compass is not spent; the map has learned where it points, and it still points there. Mark the same map again with another compass and the X's add up, so one map can carry every lodestone you own.

The mark is the same one an explorer map carries for its target, stored on the item the same way, so it survives copying, framing and every vanilla client.

## Maps on the floor

A map in an item frame on the floor can stand up as the land it shows. Sneak and use it with an empty hand and it rises out of the frame as a miniature of the ground it covers, block by block: trees standing on their trunks, lakes and rivers, beaches, rock breaking through a hillside, flowers as specks of colour. Every block is its own colour, tinted by its biome as the world tints it, and the sides of the model are a cut through the ground, grass over dirt over stone with whatever ore happens to be in the way. It stands on a slab four blocks thick under the lowest ground on the map. Do it again and it lies flat.

- **To the map's own scale.** Each pixel of the map is a column of blocks, as tall as it is wide, so a map of a small area stands up to its mountains and a zoomed-out one reads flatter, because it is.
- **Only what the map has drawn stands up.** Unexplored parts stay empty, and the model keeps up as the map is filled in.
- **What the map sees, it shows.** Blocks a map looks through, glass among them, are left out; so is the grass and fern carpeting the ground, which at this size would only be a speckle over every field.
- **Markers float over the ground they mark.** Banners and the compass X's from the cartography table sit just above the land beneath them rather than inside a hill.
- **The frame remembers, not the map.** The setting survives a restart, and swapping the map in that frame stands the new one up too.
- **A map drawn under a roof stands up its slice.** Each part of a Nether map stands up as the ground it showed, read down from the height it was sliced at: the room you walked through with its walls, the lava sea below the ledge.
- **Far-off maps work.** The ground is read from the saved world without loading it, so a map of somewhere a thousand blocks away stands up on your floor at home.

### Map tables

Maps framed side by side on the floor are one table, and redstone stands the whole table up. Put a lever or button on the side of any block under it, run dust into one, or put a button on the tabletop beside a map, and every map on the table rises when the power comes on and lies down when it goes. Only the maps have to touch: one switch runs the lot, however many there are.

- **It turns as a wave from the switch.** Each map rises out of its frame rather than appearing, and the one the power reaches goes first, each map a step further along following a beat after, with a note that climbs as the wave goes out. Where you put the switch decides how the table comes alive: a lever in a corner sweeps it corner to corner, one in the middle opens it outwards. Turning it off runs the wave back the same way.
- **It answers the switch, like a door.** Power coming on stands the table up and power going lays it flat; in between, any map on it can still be turned by hand.
- **One floor for the whole table.** The maps stand from the lowest floor any of them needs, so a coast on one map meets the sea on the next at the same height rather than a step at the seam.
- **Adding a map to a table that is on stands it up** as it goes in.

## Enchantments

**Scroll**, one level, for maps. An ordinary map is a picture of where it was made: walk far enough and you fall off the edge of it, and the only cure is to make a second one and carry both. A scroll map in the map slot re-centres itself on you, so the minimap is always about where you are. It does this only from the slot: in your hand it is an ordinary map and stays where it was drawn. A locked map, or a map of another dimension, stays put too.

A map with something drawn on it goes in the enchanting table, which offers Scroll from its middle rows up; it is also found on books in loot and sold by librarians, for an anvil.

It re-centres in place, under the same map id, so the item in your inventory is never swapped and the world does not accumulate an abandoned map every few hundred blocks. Re-centring costs the picture, since the new one starts blank and fills in as vanilla's scan catches up, so it happens as rarely as it can while still keeping you on the map: only once you are three quarters of the way to an edge, and then it puts you back in the middle with the whole width to cross before it is needed again.

**Block Magnet**, for compasses, up to level III. Use the compass on any block and it takes that block up: from then on it points to the nearest other block of the same kind, within 32 blocks.

- **Levels.** Each level lets it feel for one more kind at once: Block Magnet III can seek diamond, iron and gold together, and points at the nearest of any of them. Use it on a kind it is not seeking and it takes that up too, letting go of the kind it took up first when it has no room.
- **Seeking one kind alone.** Use it on the same kind three times running and it lets go of the rest and seeks that one alone; the second time, it tells you once more will do it. The compass lists what it seeks, each in the colour it has on the radar.
- **Not the vein in front of you.** The block you used it on does not count, and neither does the rest of its vein, so used on one diamond ore it points to the next vein rather than to the ore beside the one in front of you. It looks again every second while it is in your hand or the compass slot, so it keeps up as you move and moves on as you dig out what it found; with nothing in reach it spins.
- **Radar.** In the compass slot it becomes a radar, the same one Mob Sight draws, from the moment it is slotted: every block it feels within 32 is a blip, magenta, cyan or white by which kind it is, dimmed when it is well above or below you, with the gold marker on the nearest. With a map in the other slot the radar sits beside the minimap, and the blocks are dots on the minimap as well. A compass carrying both Block Magnet and Mob Sight shows the blocks and the mobs together.
- **Sneak to take up, sneak to let go.** A plain right-click on a chest or door still opens it, as ever; sneak to take one up instead. Sneak and use it in the air to make it let go.

**Mob Sight**, for compasses. A recovery compass takes it too. With it in the compass slot and a map in the other, the whole area the map covers is scanned each tick and the 50 mobs nearest you are shown as coloured dots on the minimap: blue for villagers, red for hostiles, green for passive animals, orange for everything else. The settings can hide the red dots, and the green and orange ones; villager dots always show.

The compass also draws its own ground, beside the map or, with no map, alone in the corner: a radar 64 pixels across, 32 blocks to the rim, turned so that straight up is the way you are facing. Up to 64 of whatever is nearest shows on it, in the same colours and under the same settings, each dot sized by how big the mob is and dimmed when it is well above or below you; other players show among them as diamonds. A gold needle points at whatever the compass points at, its head on the rim when that is out of range, and under the radar are the way you are facing and the distance. It takes the place of the needle a plain compass draws.

**What was that?** A sound within the radar's 32 blocks is a small ring on it where it came from, there for two seconds, opening out and fading as it goes: red for a hostile mob, green for an animal, blue for another player, yellow for a block, a door or a chest or a lever, or a block broken. An explosion is a larger ring, in orange. Rain, thunder, music and ambience are left off, and so are the sounds you make yourself. A ring is dimmed like a dot when the sound was well above or below you, and a mob's footsteps make no ring at all, since the mob is a dot there already. No more than five rings show at once, each fainter than a dot. Only the sounds the server sends are marked, the ones that really happened, never the ambience a client plays for itself, and only when you would have been near enough to hear them. Any radar shows them, Mob Sight's or Block Magnet's.

A compass goes in the enchanting table: it is as enchantable as a book, and Block Magnet and Mob Sight are what it can be offered. The table offers Block Magnet I from its top row; II and III come from combining at an anvil. Both are also found on books in loot and sold by librarians, for an anvil.

## Settings

Every minimap setting is the player's own, on the Map++ page of Pandorical's mod menu: which corner it sits in (top right by default), its size (50 to 200 pixels, default 100) and its padding in from the screen edge (0 to 20 pixels, default 5), its zoom (5 to 40 tenths, default 10, which shows the whole map; more shows less of it, closer), whether the facing-and-coordinates line shows under it, and whether hostile and other mobs are drawn on it. Those last three are on until turned off. The needle and the radar sit in the same corner with the same padding, and the two mob switches apply to the radar too. With a map there as well, the radar goes stacked past the map (the default) or side by side with it; side by side keeps a large minimap and its radar on a short screen. Sounds on the radar can be turned off; they are on until then. Each player's choices are kept by Pandorical on the server, so they follow the player and never touch anyone else's map.

## Details worth knowing

- **Compasses cost nuggets.** The recipe is four iron nuggets around a redstone rather than four ingots, because a compass you are expected to keep equipped should not cost most of an iron block.
- **The slots survive death.** They are inventory, and they come back the way the rest of your inventory does. With [Dead Heads](https://github.com/fatlard1993/dead-heads) installed they go into the head with everything else, and come back into the same slots when you collect it.
- **A death compass goes straight to the compass slot** where Dead Heads is installed, moving any ordinary compass down into the pack rather than throwing it away.

## For server owners

### Pandorical

Map++ is one of the most Pandorical-dependent mods in this suite. The slots are registered through Pandorical's player-inventory API, which patches the vanilla inventory screen to add and persist them; the minimap, the needle and the radar are Pandorical HUD overlays, pushed from the server as you move and as the map data changes.

Map++ needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical), installed on the server alongside it. **Pandorical must be installed client-side as well for any of this to appear.** Without it there are no extra slots and no minimap. No Map++ jar is needed on a client.

Only players with Pandorical see a framed map stand up as a model, and only they get Mob Sight's radar. Everyone else sees the map lying flat, as it always did.

### Default minimap settings

`config/map-plus-plus.properties`, generated on first run, holds what a player gets for the corner, size and padding before they have chosen:

| Key | Default | |
|---|---|---|
| `minimap_position` | `TOP_RIGHT` | `TOP_RIGHT`, `TOP_LEFT`, `BOTTOM_RIGHT`, or `BOTTOM_LEFT` |
| `minimap_size` | `100` | Size in pixels |
| `minimap_padding` | `5` | Padding from the screen edge in pixels |

### Works with other mods

Xaero's Minimap, JourneyMap and VoxelMap draw a minimap too, so with one installed you would have two in the corner. Each is listed as a conflict in this mod's manifest, so the loader says so at startup.

### Development

Installing and the map of the source are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
