## Fixed: kept XP Tomes lost stored XP on every death

The XP Tome stores its XP in its durability bar. `DURABILITY_LOSS_ON_KEPT_ITEMS` saw a damageable item and "wore it down", which drained 10% of a full tome (140 XP) on every death, and topped an empty one up by 1.

Kept items listed in the new **`DURABILITY_LOSS_EXEMPT_ITEMS`** setting are no longer worn down. It holds the XP Tome (`xpbook:xp_book`) by default, so tomes come back holding exactly what they had. Add any other item whose durability bar is really storage, one registry name per line.

The new setting appears in your config automatically, already filled in.

## Install

Download `RLCraftDeathOverhaul-1.3.4.jar` below and drop it in your `mods` folder. **Delete the older jar first.** Two versions in the same folder will fail to load.

Existing configs and worlds carry over.
