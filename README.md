# Cosmic Wizard

A Forge mod for **Minecraft 26.2** (Forge **65.1.10**, Java 25). It adds a boss with two phases, the mansion he lives in, and the **Star Portal Core** he drops.

## The fight
The Wizard waits in the big hall of his mansion. The fight starts when you come within 14 blocks (and he can see you) or when you hit him. If nobody fights him for 5 minutes, he heals and starts over.

### Phase 1: The Wizard (120 health, cosmic staff)
He has the full protection of diamond armor, but you can't see it on him.

| Attack | What happens | What you can do |
|---|---|---|
| **Golden shield** | A round shield, 3 blocks wide, that always floats between him and you. It blocks everything, also arrows and hits from behind: it jumps in front of you in the same tick. | Every hit makes **cracks**. It takes **at least 4 hits** to break it, no matter how strong your weapon is. Then he is stunned for **1 second** and your hits do **double damage**: hit him! After that the shield is back. If you leave it alone for 4 seconds it repairs itself. |
| **Ice prison + fireball** | A ring of snow follows you, turns bright and **stops**. Then everything inside freezes and he shoots a big fireball (15 damage) at you. | Run out of the ring when it stops. Caught? Hold up a shield to block the fireball. A friend can break the ice with 3 hits. |
| **Lightning** | 5 strikes (7 when he is below half health). Rings of sparks show where they hit (9 damage each). | Keep moving, don't stand in the rings. |
| **Cosmic block slam** | 6 blocks rise out of the ground around you, glowing with cosmic energy, and slam into the ring on the ground (14 damage). | The purple ring follows you, then turns white and stops: get out between the blocks. |
| **Staff burst** | If you stand right next to him for 2 seconds, a golden ring grows and pushes everyone away. | Step back when you see the ring. |

### The fake death
At 0 health he falls over, the boss bar disappears and everything goes quiet. Then his **staff breaks**, cosmic dust swirls around him, he rises, his hidden diamond armor bursts... and he is back with a new name, a new boss bar and full health. This takes 8 seconds and nobody can hurt him during it.

### Phase 2: The Cosmic Wizard (250 health, no shield)
He **flies very fast**: he hovers for a moment and then shoots to another side of you.

| Attack | What happens | What you can do |
|---|---|---|
| **Portal punch** | His fist glows and a blue dotted line shows where he will go. He dashes at you (10 damage) and a **3x3 blue star portal** opens right behind you and pulls you in. You land **400 to 900 blocks away**, in the Nether or in the End. | Dodge sideways, or **block with a shield**: then no portal opens. |
| **He follows you** | The portal closes behind you, and about a second later another star opens near you: he comes out and the fight goes on there. If the fight is in another dimension, his next punch always sends you back. | Be ready when the second star opens. |
| **Telekinetic wall slam** | A purple and blue beam reaches for you. If it gets you, he lifts you up and slams you into the nearest wall: **50 damage**. Without a wall he uses the ground. | While the beam charges: hide behind something or get 14 blocks away. Already in the air? **Hit him** (arrows work, 6 damage is enough) and he drops you. |
| **Lunge** | A purple dotted line, then he rams you (8 damage) and knocks you about 20 blocks away. | Dodge sideways. A shield stops the damage and most of the push. |
| **Lunge + block throw** | Half of the time he throws **4 blocks** at you right after the lunge (7 damage each). | Keep moving sideways after the lunge. |
| **Cosmic block slam** | Same as in phase 1. | Same as in phase 1. |
| **Star barrage** | 7 small star portals around him shoot stars. **Each star does 10 damage.** | Run sideways. |
| **Lightning** | 7 strikes. | Same as in phase 1. |
| **Portal step** | He walks through a pair of linked star portals. | You can use them too. |

**You can't get stuck:** when he dies far away from his mansion, or goes home because nobody fights him anymore, he leaves a star that leads back to the mansion. It stays for 10 minutes.

He drops the **Star Portal Core**, 4-8 diamonds, 4-8 ender pearls, 8-16 amethyst shards and a lot of experience.

## Star Portal Core
Right-click opens a menu:
- type **X, Y and Z** (wrong text turns red and the button stays grey, nothing can crash),
- pick the **dimension** with the arrows: Overworld, Nether, End and every dimension from other mods,
- **My position** fills in where you are right now,
- **Way back: ON** also opens a star on the other side that leads back,
- **Create Portal** opens a 3x3 blue star portal in front of you.

The portal stays open for 30 seconds. Everybody can use it: you, your friends, animals, items and arrows. If your spot is inside blocks, you come out at the first free place above it.
The core has a 10 second cooldown and 100 uses. Repair it with **Echo Shards** in an anvil.

## The mansion
The mansion spawns in new chunks in plains, sunflower plains, meadows, forests (normal, flower, birch, old birch, dark), cherry groves, savannas, snowy plains and taigas. It has the great hall, a library, a bedroom, a laboratory, a star room, an observatory tower and a small turret, with **6 loot chests**.

## Commands for testing
| Command | What it does |
|---|---|
| `/summon cosmicwizard:cosmic_wizard` | summon the boss |
| `/summon cosmicwizard:cosmic_wizard ~ ~ ~ {Phase:2}` | summon him right in phase 2 |
| `/locate structure cosmicwizard:wizard_mansion` | find the nearest mansion |
| `/place structure cosmicwizard:wizard_mansion` | build a mansion where you stand (with the boss inside) |
| `/give @s cosmicwizard:star_portal_core` | get the Star Portal Core |

He ignores players in Creative mode, so use `/gamemode survival` to fight him.

## Tuning
Start the game once with the mod, then open **`config/cosmicwizard-common.toml`**. Every setting has a comment. 20 ticks = 1 second.

| What | Section | Settings (default) |
|---|---|---|
| Health | `[boss]` | `phase1Health` (120), `phase2Health` (250) |
| When the fight starts, how far he goes, reset | `[boss]` | `startDistance` (14), `fightRadius` (40), `resetAfterSeconds` (300) |
| Look and sound | `[boss]` | `showDiamondArmor` (false), `phase1BarColor` (YELLOW), `phase2BarColor` (BLUE), `soundVolume` (1.0) |
| Shield | `[shield]` | `strength` (40 = how much damage it takes), `minimumHits` (4), `comeBackSeconds` (1), `stunnedDamageFactor` (2) |
| Ice and fireball | `[ice_and_fire]` | `iceWarningTicks` (26), `iceSeconds` (3), `fireballDamage` (15), `fireballBurnSeconds` (3) |
| Lightning | `[lightning]` | `strikes` (5), `warningTicks` (18), `damage` (9) |
| Block slam and block throw | `[cosmic_blocks]` | `blocksPerSlam` (6), `slamDamage` (14), `slamWarningTicks` (28), `blocksPerThrow` (4), `throwDamage` (7) |
| Flying | `[cosmic_wizard]` | `flySpeed` (0.9 blocks per tick) |
| Portal punch | `[cosmic_wizard]` | `punchDamage` (10), `punchCooldownSeconds` (16), `followsYou` (true) |
| **Portal destinations** | `[cosmic_wizard]` | `punchDestinations` (`"same", "same", "minecraft:the_nether", "minecraft:the_end"`), `minimumDistance` (400), `maximumDistance` (900) |
| Way back to the mansion | `[cosmic_wizard]` | `wayHomeSeconds` (600, 0 = stays until you use it) |
| Wall slam | `[cosmic_wizard]` | `wallSlamDamage` (50), `wallSlamCooldownSeconds` (18), `wallSlamWarningTicks` (26), `wallSlamEscapeDamage` (6) |
| Lunge | `[cosmic_wizard]` | `lungeDamage` (8), `lungeKnockback` (2.4), `lungeComboChance` (0.5) |
| Star barrage | `[cosmic_wizard]` | `barrageStars` (7), `damagePerStar` (10) |
| Star Portal Core | `[star_portal_core]` | `cooldownSeconds` (10), `durabilityPerPortal` (1, 0 = never wears out), `portalSeconds` (30), `blockedDimensions` (empty) |

Wall slam and stars do exactly this damage on every difficulty. The other attacks do less on Easy and more on Hard, like normal mobs. Armor helps against all of them.

**Sounds:** every sound of the fight has its own name (`shield.break`, `portal.open`, `grab.slam`...). A resource pack can replace each one in `assets/cosmicwizard/sounds.json`.
**How often mansions spawn:** `data/cosmicwizard/worldgen/structure_set/wizard_mansions.json` (`spacing`, `separation`). **Biomes:** `data/cosmicwizard/tags/worldgen/biome/has_structure/wizard_mansion.json`. **Loot:** `data/cosmicwizard/loot_table/`.

## Where is what in the code (`src/main/java/com/cosmicwizard`)
| File | What is in it |
|---|---|
| `CosmicWizardMod` | registers entities, items, sounds, config and events |
| `Config` | every number you can change |
| `ModDamage` | the damage types of wall slam, stars and blocks, with their own death messages |
| `entity/CosmicWizard` | the boss: AI, attacks, fake death, phases, boss bar |
| `entity/StarPortal`, `portal/PortalTravel` | the star portals, safe landing, destinations |
| `entity/IcePrison`, `CosmicFireball`, `CosmicBlock`, `StarBolt` | what he conjures |
| `item/StarPortalCoreItem` | the item and all the checks on the server |
| `network/` | the two packets (`SimpleChannel`) between the menu and the server |
| `client/` | models, renderers, the golden shield and the menu |

## Changes
**1.1.0**
- His diamond armor is invisible now (it still protects him). He wears a hood and a long robe instead.
- The shield needs at least 4 hits to break, shows cracks, and is back after 1 second. While it is broken your hits do double damage.
- Star portals are 3x3 blocks big, with smaller stars nested inside that open and close one after the other.
- The portal punch sends you 400 to 900 blocks away (or to another dimension), the portal closes, and he comes after you.
- New attacks: telekinetic wall slam (50 damage), cosmic block slam, lunge, lunge + block throw. He flies much faster.
- Every star does 10 damage.

**1.0.0**
- First version.

## Building
You need nothing on your computer: GitHub Actions builds the jar (`.github/workflows/build.yml`). Open the **Actions** tab, then the newest run, and download **cosmicwizard-jar**.
To build it yourself: Java 25 and Gradle 9.5.0, then `gradle build`. The jar is in `build/libs`.
