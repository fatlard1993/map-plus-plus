# Maps under a roof, and the cartography table

## Maps under a roof

Vanilla draws a map in the Nether, or any other dimension with a ceiling, as brown noise: looking down from the top meets only the roof. Here such a map is drawn as a slice at the height of whoever holds it. Open floor below head height is drawn as the ground it is, shaded for its slopes, lava as lava; rock at head height is drawn as the walls around it. Walk a tunnel and the map shows the tunnel. Climb above the roof and the roof is drawn instead.

The slice is taken where the holder stands, so one map filled in at two heights shows each part as it was seen. Each pixel's slice height is kept, which is what lets a framed Nether map stand up; see [Maps on the floor](maps-on-the-floor.md).

## The cartography table

The table already copies a map onto a blank map and widens one with paper. It now does the same two things for compasses.

**A lodestone compass copies.** Put it in the map slot and a plain compass in the other, and two come out pointing at the same lodestone. The plain one is the blank, the way an empty map is for a map copy.

**A compass marks a map.** Put the map in the map slot and any compass in the other, and the map comes out with an X where the compass points: its lodestone, your last death for a recovery compass, world spawn for a plain one. The place has to be on the map (same dimension, inside its edges), or the table offers nothing, the way it offers nothing for a map that cannot be widened any further. The compass is not spent; the map has learned where it points, and it still points there. Mark the same map again with another compass and the X's add up, so one map can carry every lodestone you own.

The mark is the same one an explorer map carries for its target, stored on the item the same way, so it survives copying, framing and every vanilla client.
