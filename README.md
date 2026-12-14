# Kings SMP

A Paper plugin with six mythic weapons. Only one of each can exist on the server, and the only way to get one is to start a ritual and survive it.

Download it on Modrinth: https://modrinth.com/plugin/kings-smp-flompy

## How it works

- Every crafting table has a floating book above it. Right-click it to open the ritual menu and see what each weapon costs.
- Starting a ritual takes 30 minutes, and the whole server is told where you are, one coordinate at a time.
- Survive until the timer ends and the weapon is yours. Once a weapon is claimed, nobody else can make it.
- Admins decide when each weapon is released.

## Weapons

| Weapon | Starts with | Unlocks |
|---|---|---|
| Afterburner | Spitfire | Locator Bar, Sword Throw |
| Primal Spear | Throw | Agility, Vines |
| Void Hammer | Hammer Toss | Afloat, Peekaboo |
| Lifestealer | Bloodthirsty | Venom, Lifesteal |
| Shockwave | Surge | Blitz, Shockwave |
| Warden Battleaxe | Sensor | Warden Whisperer, Sonic Boom |

## Requirements

- Paper 26.3 (built against `paper-api 26.3.build.146-beta`, tested on Paper 26.3)
- Java 21
- The resource pack in `resourcepack/`, sent to players through `server.properties`

## Building

```
mvn clean package
```

The jar ends up in `target/KingsSSN3-1.0.2.jar`.

To build the resource pack, zip the contents of `resourcepack/` so that `pack.mcmeta` sits at the top of the zip.

## License

GPL-3.0. See [LICENSE](LICENSE).
