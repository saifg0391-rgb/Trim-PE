# Trim PE

A Minecraft Bedrock Edition world trimmer for Android, developed by WindX.

Trim PE removes the parts of a world outside the area you choose, which can reduce its size.

## Features
- Open `.mcworld` files
- Trim the Overworld, Nether and End separately
- Removes outside chunks, their entities and portal records
- Cleans up lost entity data
- Saves a new `.mcworld` file and leaves your original file unchanged
- Open the result with Minecraft

## How to Use
1. In Minecraft, export your world as a `.mcworld` file.
2. In Trim PE, tap **Open World** and select the file.
3. Tick each dimension you want to trim.
4. Enter the two corners of the area you want to **keep**: X1, Z1 and X2, Z2 (block coordinates).
5. Tap **Trim**, confirm, and allow storage access if asked.
6. Tap **Open with Minecraft**, or open the file from the `Trim PE` folder.
7. Load the world and check that everything is correct.

**Example:** X1 = -500, Z1 = -500, X2 = 500, Z2 = 500 keeps the area around the world origin.

## What Is Removed
In each ticked dimension, everything outside your area is removed, including placed blocks,
containers and their items, and mobs. The game generates new terrain there when you return.
Your inventory, Ender Chest and unticked dimensions are kept.

Trimming works on whole chunks (16 x 16 blocks) at all heights. Leave a margin around your builds.

## Important: Back Up Your World
Always keep a copy of your original world before trimming.

## Disclaimer
Use Trim PE at your own risk. It is provided without any warranty. **The developer is not responsible
for any damage, corruption or loss of your worlds or data**, or any other problem caused by using it.

Trim PE is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft.

## Build
Open the `app` project in AIDE and tap **Run**.

## Credits
- Android app: WindX (Discord: windx.io)
- Based on MCBE Prune Tool by FoxyNoTail

## License
GNU General Public License v3. See `LICENSE`, `NOTICE`, `TRADEMARKS.md` and `ASSETS.md`.
