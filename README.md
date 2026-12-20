# Map++

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/map-plus-plus"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Maps and compasses get slots of their own, and an equipped map becomes a minimap you can actually read.

![A map framed on the floor, standing up as the land it shows: a river through low hills, cut through down the sides](screenshots/relief.jpg)

## What this mod does

A map is a thing you hold, which means it is a thing you are not holding a sword with. Carrying one costs a hotbar slot and every glance at it costs the use of your hand, so in practice nobody navigates by map: they make one, look at it once, and put it in a chest.

Here a map and a compass each get **a slot of their own** on the inventory screen, and a map sitting in that slot draws itself in the corner of your screen, live, while your hands stay free.

## The slots

Two extra squares on the vanilla inventory screen: one that takes a map, one that takes a compass: regular, lodestone, or recovery. Any map with something drawn on it goes in the map slot, the explorer maps included; a blank map does not, since there is nothing on it to show. Shift-clicking a map or compass in your inventory puts one in its slot when the slot is empty, the way armour goes on, and shift-clicking it there takes it back out. They persist across sessions and across deaths, and they are ordinary inventory as far as everything else is concerned.

## What else it does

- **A map drawn under a roof**, in the Nether, is drawn as a slice at the height of whoever holds it, not as brown noise.
- **The cartography table** copies a lodestone compass, and marks a map with an X where a compass points.
- **A map in an item frame on the floor** stands up as the land it shows: sneak and use it with an empty hand.
- **Scroll**, for maps, keeps the minimap about where you are; **Block Magnet** and **Mob Sight**, for compasses, find blocks and mobs, and draw a radar.

## Details worth knowing

- **Compasses cost nuggets.** The recipe is four iron nuggets around a redstone rather than four ingots, because a compass you are expected to keep equipped should not cost most of an iron block.
- **The slots survive death.** They are inventory, and they come back the way the rest of your inventory does. With [Dead Heads](https://github.com/fatlard1993/dead-heads) installed they go into the head with everything else, and come back into the same slots when you collect it.
- **A death compass goes straight to the compass slot** where Dead Heads is installed, moving any ordinary compass down into the pack rather than throwing it away.

## Learn more

- [The minimap](docs/minimap.md): your marker, other players, places other mods mark, the compass bearing and needle, the radar, and every minimap setting.
- [Maps under a roof, and the cartography table](docs/maps.md): how a map is drawn in the Nether, copying a lodestone compass, and marking a map with a compass.
- [Maps on the floor](docs/maps-on-the-floor.md): a framed map standing up as the land it shows, and map tables run by redstone.
- [Enchantments](docs/enchantments.md): Scroll, Block Magnet and Mob Sight, the radar and its sound rings, and where to get each.
- [The cartographer will teach you](docs/cartographer.md): the six lessons a cartographer gives with [Village Quests](https://github.com/fatlard1993/village-quests), from the map slot to the recovery compass.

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
