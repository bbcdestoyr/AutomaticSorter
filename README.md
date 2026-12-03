# Automatic Sorter (Paper 1.21.11)

Unofficial Paper port of [Automatic Sorter](https://modrinth.com/mod/automaticsorter) by Luke Smith
([source](https://github.com/EpicSniper/minecraft-automatic-sorter-mod), 1.21.11 branch).
Sorting logic, recipes, models and textures come from the mod. Licensed GPL-2.0-only.

## Install
1. Push this folder to a GitHub repo. The Actions tab builds AutomaticSorter.jar.
2. Put the jar in plugins/ and restart.
3. Upload AutomaticSorter-resourcepack.zip somewhere with a direct download link, then set
   resource-pack-url and resource-pack-sha1 in plugins/AutomaticSorter/config.yml and restart.
   SHA-1 of this zip: 481c23b709c77151ead21c5bc1569388f316b81d

## Use
- Sneak-click the bottom of the input chest with the Sorter Controller.
- Run Pipes from the controller to your Filters.
- Sneak-click a storage chest with each Filter, then connect a pipe to the filter's back.
- Right-click a filter or controller to open it. Break with a stone or better pickaxe (one hit).

## Differences from the mod
- Blocks are barriers with a model on top: full-block collision, one-hit breaking, blast proof.
- Menus are chest screens.
- Admin commands need op. as_exportModBlocks (a debug tool) is not included.
- Modded storage support is not included.
- Shulker boxes are never sorted into shulker boxes.
