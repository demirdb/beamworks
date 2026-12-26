# Beamworks

Build your own laser weapons for Minecraft 1.21.1 (NeoForge). There are no tiers: a better gun is a better design.

Needs **Create 6.0.6 or newer** for 1.21.1. This is source code: build the jar first and put only that in `mods`.

## Get it and build it

You need [Git](https://git-scm.com) and a **Java 21** JDK (for example Temurin 21 from https://adoptium.net). Newer versions such as Java 27 do not work with this build.

First time:

```
git clone https://github.com/demirdb/beamworks.git
cd beamworks
gradlew.bat build
```

After that, to update:

```
git pull
gradlew.bat build
```

The jar appears in `build/libs`. On Mac or Linux use `./gradlew build`. `gradlew.bat runClient` starts a test game with the mod and Create loaded.

If `java -version` is not 21, set it for the current window first:

```
for /d %i in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do set "JAVA_HOME=%i"
```

GitHub also builds every version by itself: open the Actions tab, pick the latest run and download `beamworks-jar`.

If something fails, the useful parts are the first error lines, or the newest file in `crash-reports`.

## First gun

1. In Creative, place a **Test Power Cell**. It gives every part within 8 blocks 1,000 FE/t without cables. Place more for more power.
2. Place a **Crystal Emitter**. It fires the way you were looking.
3. Give the emitter a redstone signal.

In Survival, connect FE cables from any power mod to emitters, amplifiers and capacitors. Any side works.

## Controls

| Action | Result |
|---|---|
| Engineer's Goggles | Heat, FE, tank, setting and beam of the part you look at |
| Create wrench | Turns the part. Sneak to pick it up |
| Beam Tuner | Changes the part's setting |
| Dye on an emitter | Changes the beam colour |
| Bucket on a tank part | Fills it by hand |

## How power works

- FE goes **into** a part from cables and is used only there. Parts do not pass FE to each other, so run a cable to each one that needs it.
- An emitter has **no input limit**. It burns whatever you feed it, so a bigger power plant means a stronger steady beam. Above its normal rate (1,000 FE/t, or 2,000 for electric) it wastes more as heat, so cooling is the real limit. The tuner can cap how much it takes.
- A **capacitor** stores 100,000 FE for one big shot and charges as fast as you can feed it. Point its copper end into an emitter and give the emitter a redstone signal.
- Capacitors pointing into other capacitors form a **bank** that fires together, up to 64 per emitter side. The one touching the emitter holds the settings.
- The tuner sets how many ticks the shot takes (1, 5 or 20), and whether it waits until full or fires at any charge.
- One emitter melts if too much goes through it at once. For a bigger cannon, split the bank over several emitters and merge the beams in a combiner.

## First-contact blasts

The front of a beam explodes when it lands on something it was not touching a moment ago. A steady beam does that once. A chopped beam does it on every pulse.

- **Longer gaps** make bigger blasts, up to about one second.
- **Wide beams** blast more. **Tightly focused beams** do not explode at all and drill instead.
- Two beams joining in a combiner on the same tick get a blast bonus, and different types get a larger one.

## Parts

| Part | Use |
|---|---|
| Crystal Emitter | Precise, 64 blocks per leg |
| Electric Emitter | Lightning, 14 blocks per leg, chains to nearby mobs and through metal |
| Capacitor | Point it into an emitter. Stores 100,000 FE for one big shot |
| Amplifier | Adds up to 50% power using its own FE |
| Focusing Lens | Sharpest at its set distance, weaker elsewhere |
| Wide Lens | Spreads the beam. Placed before a focusing lens, it gives a sharper point |
| Mirror | Turns the beam 90 degrees |
| Splitter Prism | Half goes straight on, half goes out of the red side |
| Shutter Wheel | Needs a shaft from the side (top or bottom for a flat beam). RPM sets how fast it chops, the tuner sets how long it stays open |
| Cooling Fins | Pull heat from touching parts. Much stronger next to water |
| Cooling Fan | Shaft in the back. Blows through five parts in a line, best over fins |
| Water Jacket | Pipe water in. Boils it to hold touching parts near 100 degrees |
| Plasma Emitter | FE plus 1 mB of fuel per 200 FE. Plasma gas gives explosions, lava gives a short hot cutting beam |
| Sonic Emitter | No FE, power comes from RPM. Pushes mobs and breaks glass |
| Beam Combiner | Merges every beam that enters it and sends it out of the amber side |
| Gate Mirror | A mirror that lets the beam straight through while it has a redstone signal |

Plasma gas: mix redstone, an amethyst shard and 250 mB of water in a heated Create basin.

## Builds to try

- **Sniper:** capacitor, crystal emitter (set to capacitors only), focusing lens set to 32.
- **Cutter:** crystal emitter, focusing lens set to 4, target four blocks from the lens.
- **Factory gun:** emitter, then amplifiers with fins on their sides, then a prism to share the load between two lenses.
- **Bomb:** capacitors around an emitter, no fins, signal left on.
- **Resonator:** build a square loop where a combiner feeds amplifiers, then mirrors lead the beam back into the combiner. Make one corner a gate mirror and feed the combiner from a crystal emitter outside the loop. Power grows every lap. Give the gate a signal to release it all at once. Wait too long and the mirrors melt.

## Not in this version

- Create Aeronautics (Sable) vehicles. Test on the ground for now.
- Ponder scenes, steam as a resource, fuses and missiles.
- Normal Create contraptions are not supported.

## Changing the balance

- `core/PartKind.java`: heat, cooling and storage of every part
- `core/BeamType.java`: range, power and colour of every beam
- `core/Optics.java`: what each part does to a beam

World settings (block melting, explosions, largest blast size, damage) are in `beamworks-server.toml`.
