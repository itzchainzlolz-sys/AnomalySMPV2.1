# AnomalySMP

Paper 1.21.11 · Java 21 · `gradle build` → `build/libs/AnomalySMP-0.1.0.jar`

## Install
1. Build the jar and drop it in `plugins/`. Start the server once, then edit `plugins/AnomalySMP/config.yml`.
2. **Resource pack (optional but recommended)**: host `AnomalySMP-ResourcePack.zip`, put its URL + SHA-1 in
   `server.properties` (`resource-pack`, `resource-pack-sha1`, `require-resource-pack=true`), then set
   `resource-pack.enabled: true` in the plugin config and `/anomalyadmin reload`.
   Without it the plugin still works: vanilla item model, enchanting-table Forge, plain-text HUD.
3. Admin: `/anomalyadmin forge give <you>` → place it at spawn. Only admins can place or remove Forges.

## What's implemented
- 10 anomalies × regular/exclusive, 20 actives (each its own particle/display animation), 20 passives (2 each).
- `/ability 1|2` with independent per-ability cooldowns; no anomaly-wide cooldown.
- Anomaly Forge: Barrier block + display entity + Interaction entity. Right-click opens a crafting-table-style window
  that only crafts anomalies (3×3 grid, one item per slot, exact-layout validation, all 9 recipes as specified).
  `forge.gui: chest` switches to the 54-slot layout with recipe icons built in.
- 5-minute ritual: server-wide announcement (name, anomaly, X/Y/Z, countdown), boss bar + floating countdown,
  per-anomaly particles/sounds, anomaly spawns hovering above the Forge. Not auto-given. Survives restarts.
- Exclusive anomalies via configurable trials (`advancements:` in config); first completer wins; announced.
- HUD: `Ability 1 | anomaly icon | Ability 2`, READY / live countdown, hidden with no anomaly.
- Ownership: one active anomaly, consume/withdraw (blocked in combat), PvP-death drop, theft.
- Only 3 server-wide announcements (ritual started, ritual complete, exclusive claimed).
- All admin and player commands from the spec, with tab completion.

## Changes in this revision
- **Tempest – passives:** Double Jump is now a **lunge forward** (not a hop up; `double-jump-forward` / `double-jump-lift`),
  and Tempest takes **no fall damage** (`fall-damage-reduction: 1.0`).
- **Tempest – Cyclone:** victims are now thrown ~30 blocks up (`throw-up`, default 2.6) so the landing hurts even
  with Feather Falling IV (about 7 hearts after FF IV).
- **Glacier – Frost Nova:** frozen players cannot change position at all (can still look; pearls/chorus blocked);
  mobs lose their AI. Temporal Rewind cleanses it.
- **Nova – Supernova:** also drops a fireball from the sky on the nearest enemy (or your crosshair): 3 hearts,
  no block damage, can never hurt you or your teammates.
- **Tidal – Riptide Surge:** no longer a dash. A water lance that damages the first enemy hit, **drags them to you**,
  soaks them (slow) and **disables their shield**.
- **Chrono – Temporal Rewind:** also rewinds armor durability, and armor that broke in that window comes back.
  (Only repaired in place or restored when the slot is empty after a real break: no duplication.)
- **Phantasm – Wraith Veil:** true invisibility: armor and both hands are hidden from everyone else. Only a *sprinting*
  wraith leaves a faint trail (`sprint-trail: 0` removes it). Nametags are still shown (vanilla invisibility).
- **Terra – ability 1 is now Bedrock Fist:** a giant hand of blocks smashes the enemy you aim at. (Bedrock Aegis removed.)
- **Cooldowns:** every anomaly / ability / variant has its own value (Nova exclusive = 15s / 30s). All in `cooldowns:`.
- **Mace cooldown:** a mace that hits a *player* goes on cooldown (hotbar overlay), mace hits are blocked meanwhile,
  and only the owner gets a chat message when it ends. `/macecooldown on|off|status` (admin, saved in `mace.yml`;
  length in `mace-cooldown.seconds`). This is a server-wide switch, not per-player.
- **Recipes:** `/anomaly recipe [anomaly]` opens the recipe list / layout.
- **Info:** `/anomaly info [anomaly]` now explains what each ability does, with cooldowns and passives.
- **Texture ids:** every anomaly item carries an `item_model` id (`anomalysmp:<anomaly>[_exclusive]`) AND a Custom
  Model Data number (1001-1009 regular, 2001-2009 exclusive; configurable). `/anomalyadmin textures` lists them;
  the pack ships a `TEXTURES.md` guide and a Custom-Model-Data mapping on the Firework Star.

## Changes in revision 3
- **Exclusive anomalies are unique:** only ONE valid exclusive of each anomaly can exist. The server keeps a registry of
  the real serial; `/anomalyadmin give|set ... exclusive` is refused while one exists, and
  `/anomalyadmin advancement reset <anomaly>` revokes the old item for good (it is deleted if it is being held).
- **Tempest ability 1 is now Stormchain:** a lightning bolt on the enemy you aim at that chains to up to 3 more
  enemies; shocked players are slowed, have a drawn bow/raised item interrupted and can't use ender pearls or chorus
  fruit for 4s. (Gale Force removed.)
- **Nova ability 2 is now Meteor Shower:** fiery meteors rain from the sky over an area for ~5s (2.5 hearts each,
  half of them aimed at enemies, telegraphed, never hurts you/allies, no block damage). (Supernova removed.)
- **Glacier:** hitting a frozen player/mob no longer knocks them back at all.
- **New anomaly: Seraph (healing).** Radiant Renewal (heal self + allies, Regeneration, cleanse poison/wither/fire) and
  Blossom Sanctuary (flower sanctuary: allies heal + Resistance, enemies weakened/slowed). Passives: slightly faster
  natural regeneration; 20% more healing from food/potions/regeneration. Recipe: Ghast Tear/Totem/Ghast Tear,
  Golden Apple/Nether Star/Golden Apple, Glistering Melon/Enchanted Golden Apple/Glistering Melon. Has its own
  exclusive trial, texture, HUD icon and cooldowns.
- **/trust:** `/trust <player>`, `/trust remove <player>`, `/untrust <player>`, `/trust list`. Trusted players are
  never hurt by your abilities and receive your ally-effects (Chrono speed, Seraph healing, ...). One-way, saved in
  `trust.yml`, max in `trust.max`.
- **Spear cooldown:** same system as the mace for 1.21.11 spears (a spear hit on a player puts that spear on cooldown;
  Lunge spears use `lunge-seconds`). `/spearcooldown on|off|status`. `/macecooldown` unchanged.
- **Custom kill sound:** plays to the killer on a player kill. With the pack it is `anomalysmp:kill` (a synthesized
  `kill.ogg` you can replace); without it a vanilla fallback plays. Configure under `kill-sound:`.
- **Voidfall** (custom mace, no weapon cooldown): ability *Starlift* (right-click: launch skyward, then crash down in
  a shockwave; 12s own cooldown), passive *Gravity Anchor* (no fall damage while held). `/anomalyadmin voidfall give <player>`.
- **/keybind:** `/keybind on` then Shift+Left-click = ability 1, Shift+Right-click = ability 2. Rebind with
  `/keybind set <1|2> <shift-left|shift-right|shift-drop|none>` (shift-drop = Shift+Q). Opt-in per player. Never fires
  with a shield/totem in hand, on food, bows/pearls etc., Voidfall, or when clicking the Forge. F is never touched.
- **Forge:** right-click is now de-duplicated and handled from both click events. `/anomalyadmin forge open` opens the
  window without clicking (handy for testing).
- Texture ids: Seraph (1010/2010) and Voidfall (3001) added; see `/anomalyadmin textures` and the pack's TEXTURES.md.

## Additions beyond the spec (all optional / additive)
- `/anomaly challenges` shows the exclusive trials and your progress. `/anomalyadmin textures` lists texture ids.
- `/anomalyadmin ritual cancel [forgeId]` – the id is optional; the exact ingredients are dropped at the Forge.
- Signed items (HMAC) + per-anomaly serials: forged or duplicated items are rejected. Cooldowns are tied to the
  serial, so death / withdraw / relog / handing an anomaly to a friend never resets a cooldown.
- Lost anomaly items (void) are silently restored above the nearest Forge.
- Counterplay: crowd-control immunity window, Supernova can be interrupted by damage, Contagion is cleansed by
  water or milk, Wraith Veil leaves a visible trail, shields/armour apply to ability damage.
- `performance.particle-multiplier` scales every particle count.

## Needs your attention / known limits
- **This code has not been compiled against the Paper API** (the build sandbox couldn't reach Paper's repo). It was
  checked for syntax, imports and cross-class consistency only. Expect to fix a few API-name errors on first build.
- Visuals (particles, displays, HUD alignment, Forge model) have never been seen in-game; tune in the config /
  `make_pack.py`. HUD `pack_format` is 75; adjust `pack.mcmeta` if your client complains.
- Exclusive trials are tracked by the plugin (not vanilla advancement-screen entries).
- Double Jump uses flight toggling; some anti-cheats flag that. Crash edge-case: a Tempest holder could keep
  `allowFlight` until they rejoin as another anomaly/none and the plugin re-syncs.
- Ancient Debris objective counts placed-and-rebroken debris (no placed-block tracking).

## Test checklist
1. `/anomalyadmin forge give` → place; right-click opens GUI; recipe icons open recipe views; back works.
2. Fill a recipe (one item per slot) → preview shows anomaly → Begin Ritual → announcement, boss bar, effects.
3. Restart mid-ritual → it resumes with remaining time; completes and spawns the item hovering above the Forge.
4. Close the GUI with items in the grid → items returned. Shift-click, drag, number keys, double-click: nothing leaks.
5. Consume the anomaly → HUD appears; `/ability 1`, `/ability 2` → cooldowns independent; HUD updates.
6. Each of the 18 abilities and 18 passives (see `/anomaly info`).
7. Kill a holder → anomaly drops (no broadcast); killer can consume it. Mob/fall death → kept.
8. Void an anomaly item → restored at the Forge. Consume a creative-cloned item → removed as duplicate.
9. `/anomalyadmin advancement status|reset`, complete a trial objective, exclusive claim announcement.
