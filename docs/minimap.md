# The minimap

A map in the slot is drawn in a screen corner, updating as you move.

**Carry the next map and it joins on.** Any other filled map in your inventory that touches the one in the slot, at the same scale, is laid beside it, and one touching that beside that. You stay in the middle of the minimap as you near an edge and walk on over it, and the map you walk onto is drawn in as you go. With no map of the ground there, the view stops at the edge of the one you have. Maps in bundles and boxes do not count, and nor do maps of another scale.

**Your own marker is vanilla's.** The same white arrow the game draws on a held map, rotated to your heading, so there is nothing new to learn about reading it.

**Other players are diamonds.** Anyone standing inside the area the map covers shows as a diamond in the colour their dot has on the locator bar, whether or not they carry the map and whether or not your compass has Mob Sight (a compass enchantment; see [Enchantments](enchantments.md)). Spectators and invisible players are left off, the way the locator bar leaves them off. So is anyone who turned off "Show me on maps" on Pandorical's page of their settings.

**Places other mods mark are on it too.** Shared places from [TP Me Plz](https://github.com/fatlard1993/tp-me-plz), portals from [Player Portals](https://github.com/fatlard1993/player-portals), ships from [Big Boats](https://github.com/fatlard1993/big-boats) and photos from [Redstone Photography](https://github.com/fatlard1993/redstone-photography), each where it is on the map; with [Web Map](https://github.com/fatlard1993/web-map) on the server, the homes, villages, map signs and beacons it shows as well. Your own private TP Me Plz places show on your map and nobody else's. Anything another mod publishes to Pandorical's map markers shows up the same way, with nothing to install here. Places with a banner on the web map get a banner here, the rest a small square in their colour. "Minimap shows places" in the Map++ settings turns them off. Nothing is shown to a player [Spawn Lock](https://github.com/fatlard1993/spawn-lock) is still holding at the spawn, and a home is left off while its owner hides from maps.

**A compass adds a bearing.** With one in the compass slot, the minimap gains a marker for whatever the compass is pointed at: a lodestone, your last death for a recovery compass, world spawn for a plain one. If that target is out of view it is held at the correct edge and turned outward, which is how vanilla draws an off-map decoration, so the direction is still readable when the distance is not.

The compass's own needle is drawn small in the bottom-left corner of the map, so you can see which way it points without doing the arithmetic yourself.

**Your coordinates are always under the map.** With a compass that has somewhere to point, the way you are facing and how far that place is go on a second line, as in `NW  120m`.

**A compass with no map** gets the corner to itself: a needle rotated to where you are looking, and under it the way you are facing and the distance, as in `NW  120m`. A death compass or a lodestone you are walking back to is one bearing and one number, and the map is the part you do not need. With nothing to point at in the world you are in, nothing is drawn. A compass with Mob Sight or Block Magnet draws a radar here instead; see [Enchantments](enchantments.md).

**A radar and a map share the corner.** A Mob Sight or Block Magnet radar is not hidden by a map: it moves out of the map's way, stacked past it along the screen edge (under a map at the top of the screen, over one at the bottom) or beside it, as the player chooses. The map is the overview; the radar is what is close, and how far above or below.

**The fishing minigame gets the screen.** While [Minedew Fishing](https://github.com/fatlard1993/minedew-fishing)'s minigame is up, the minimap, the needle and the radar all stand aside, and come back once it is over.

## Settings

Every minimap setting is the player's own, on the Map++ page of Pandorical's mod menu: which corner it sits in (top right by default), its size (50 to 200 pixels, default 100) and its padding in from the screen edge (0 to 20 pixels, default 5), its zoom (5 to 40 tenths, default 10, which shows the whole map; more shows less of it, closer), whether the facing-and-coordinates line shows under it, and whether hostile and other mobs are drawn on it. Those last three are on until turned off. The needle and the radar sit in the same corner with the same padding, and the two mob switches apply to the radar too. With a map there as well, the radar goes stacked past the map (the default) or side by side with it; side by side keeps a large minimap and its radar on a short screen. Sounds on the radar can be turned off; they are on until then. Each player's choices are kept by Pandorical on the server, so they follow the player and never touch anyone else's map.
